package com.vikinghelmet.dnd.dprapp.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.vikinghelmet.dnd.dpr.monsters.Monster
import com.vikinghelmet.dnd.dpr.scenario.combat.Combat
import com.vikinghelmet.dnd.dpr.scenario.combat.CombatantWithStatus
import com.vikinghelmet.dnd.dpr.scenario.combat.TargetSelectionStrategy
import com.vikinghelmet.dnd.dpr.scenario.combat.results.CombatActionResult
import com.vikinghelmet.dnd.dpr.scenario.combat.results.CombatActionResultField
import com.vikinghelmet.dnd.dpr.util.Globals
import com.vikinghelmet.dnd.dprapp.DprViewModel
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * A table row: two columns, plus the results shown in the popup when the row is tapped (empty = not tappable).
 * An action that affects several targets (e.g. Shatter, Grease) is one row with one result per target.
 */
private data class CombatRow(
    val name: String, val value: String, val results: List<CombatActionResult>,
    val noDamage: Boolean = false,
    val dead: Boolean = false, // placeholder for a combatant whose turn was skipped because they are dead
) {
    val result: CombatActionResult? get() = results.firstOrNull()
}

/** An attack that did no damage (miss, or save with no effect). Death saves and "no attacks available" are not attacks. */
private fun isNoDamageAttack(result: CombatActionResult): Boolean =
    result.damageResultList.none { it.amount > 0 } &&
        !result.actionTaken.startsWith("deathSave") &&
        !result.actionTaken.startsWith("no attacks available")

/**
 * Monsters with a long, multi-word name (> 10 chars, e.g. "Adult Green Dragon") are shown by their last word ("Dragon").
 * The combat name has whitespace removed plus an optional letter suffix ("AdultGreenDragon A"), so the rule is applied
 * to the monster's original name and the suffix is kept ("Dragon A").
 */
private fun displayName(c: CombatantWithStatus): String {
    val monster = c.combatant as? Monster ?: return c.getName()
    val original = monster.getName().trim()
    val words = original.split(Regex("\\s+"))
    if (original.length <= 10 || words.size < 2) return c.getName()
    val suffix = c.getName().substringAfterLast(' ', "")
    return if (suffix.isEmpty()) words.last() else "${words.last()} $suffix"
}

/** Shorter action labels for the table (the popup shows the full text). */
private fun tableActionLabel(actionTaken: String): String = when {
    actionTaken.startsWith("saving throw action, result =") -> "saving throw"
    else -> actionTaken
}

/**
 * Rows for one battle and turn, in the same order as the CSV export (without initiative rows or END OF TURN footers).
 * Every combatant appears at least once: one who took no action gets a placeholder row at their place in the
 * initiative order, "dead" if they were dead (their turn is skipped), otherwise "battle over" (it ended before their turn).
 */
private fun combatRows(combat: Combat, turnId: Int): List<CombatRow> {
    // consecutive results of the same action (same attacker, action id and label) are one multi-target action
    val groups = mutableListOf<MutableList<CombatActionResult>>()
    for (r in combat.actionResultList.filter { it.turnId == turnId }) {
        val first = groups.lastOrNull()?.first()
        if (first != null && first.attacker == r.attacker && first.actionId == r.actionId && first.actionTaken == r.actionTaken) {
            groups.last().add(r)
        } else {
            groups.add(mutableListOf(r))
        }
    }
    val rows = groups.map { g ->
        val action = tableActionLabel(g[0].actionTaken)
        val label = if (g.size > 1) "$action (${g.size} targets)" else action
        CombatRow(displayName(g[0].attacker), label, g, g.all { isNoDamageAttack(it) })
    }.toMutableList()

    val order = combat.initiativeList.withIndex().associate { (i, c) -> c to i }
    val acted = rows.mapNotNull { it.result?.attacker }.toSet()

    for (c in combat.initiativeList) {
        if (c in acted) continue
        val label = if (c.isDead()) "dead" else "battle over"
        // insert before the first row whose attacker comes later in the initiative order
        val myOrder = order.getValue(c)
        val at = rows.indexOfFirst { r -> r.result?.let { (order[it.attacker] ?: -1) > myOrder } == true }
        rows.add(if (at < 0) rows.size else at, CombatRow(displayName(c), label, emptyList(), dead = c.isDead()))
    }
    return rows
}

/** Final results: one row per combatant, health taken from the last result that targeted it (as in the CSV footer). */
private fun finalRows(combat: Combat): List<CombatRow> =
    (combat.teamA + combat.teamB).map { c ->
        val last = combat.actionResultList.lastOrNull { it.target == c } ?: combat.initialState[c]
        //CombatRow(displayName(c), last?.getHealth() ?: "", last)
        CombatRow(c.getName(), c.getHealth(), listOfNotNull(last))
    }

/**
 * Top bar color from team A's state at the end of the battle:
 * green = all positive, red = nobody positive (dead, dying or stable), yellow = some positive and some not.
 */
private fun outcomeColor(combat: Combat?): Color {
    val teamA = combat?.teamA ?: return Color.LightGray
    return when {
        teamA.all { it.isPositive() } -> Color(0xFF81C784) // green
        teamA.none { it.isPositive() } -> Color(0xFFE57373) // red
        else                          -> Color(0xFFFFF176) // yellow
    }
}

/**
 * Team A death percentages over all battles (same figures as CombatCollection.getTeamADeathPercentages()):
 * one row per number of team A deaths, 0 .. N-1, then "TPK" for all N dead.
 */
private fun deathPercentageRows(combats: List<Combat>): List<CombatRow> {
    if (combats.isEmpty()) return emptyList()
    val teamSize = combats.first().teamA.size
    return (0..teamSize).map { deaths ->
        val count = combats.count { c -> c.teamA.count { it.isDead() } == deaths }
        val pct = 100f * count / combats.size
        CombatRow(if (deaths == teamSize) "TPK" else "$deaths", "${Globals.getPercent(pct)}%", emptyList())
    }
}

private fun maxTurn(combat: Combat?) = combat?.actionResultList?.maxOfOrNull { it.turnId } ?: 0

/** Turn index of the final results page, shown after the last turn. */
private fun finalTurn(combat: Combat?) = maxTurn(combat) + 1

/** CSV columns not shown in the popup (battle and turn are already in the top bar). */
private val hiddenPopupFields = setOf(
    CombatActionResultField.battle, CombatActionResultField.turn,
    CombatActionResultField.action, CombatActionResultField.effect,
)

/** Popup labels that differ from the CSV column name. */
private val popupLabels = mapOf(
    CombatActionResultField.attackerName     to "attacker",
    CombatActionResultField.attackerLocation to "Location",
    CombatActionResultField.actionTaken      to "action",
    CombatActionResultField.damageList       to "damage",
    CombatActionResultField.targetName       to "target",
    CombatActionResultField.endCondition     to "condition",
)

/** Popup fields about the attacker and action (CSV columns before damageList). */
private val attackerPopupFields = CombatActionResultField.entries
    .filter { it !in hiddenPopupFields && it.ordinal < CombatActionResultField.damageList.ordinal }

/** Popup fields about the target (CSV columns after damageList). */
private val targetPopupFields = CombatActionResultField.entries
    .filter { it !in hiddenPopupFields && it.ordinal > CombatActionResultField.damageList.ordinal }

/**
 * Popup sections, shown with an empty row between them.
 * One target:      [attacker fields + damage], [target fields]
 * Several targets: [attacker fields], then per target [target, Location, damage, other target fields]
 */
private fun popupSections(results: List<CombatActionResult>): List<List<Pair<String, String>>> {
    val first = results.first()
    val attacker = attackerPopupFields.flatMap { fieldPairs(first, it) }
    if (results.size == 1) {
        return listOf(attacker + fieldPairs(first, CombatActionResultField.damageList),
                      targetPopupFields.flatMap { fieldPairs(first, it) })
    }
    return listOf(attacker) + results.map { r ->
        targetPopupFields.flatMap { field ->
            val pairs = fieldPairs(r, field)
            if (field == CombatActionResultField.targetName) pairs + fieldPairs(r, CombatActionResultField.damageList) else pairs
        }
    }
}

/** The (label, value) pairs for one CSV column; attacks also show the target strategy under attacker. */
private fun fieldPairs(result: CombatActionResult, field: CombatActionResultField): List<Pair<String, String>> =
    run {
        var value = "${result.getValue(field)}".removeSurrounding("\"")
        if (field == CombatActionResultField.damageList) value = value.removeSurrounding("[", "]") // "[(4, piercing)]" -> "(4, piercing)"
        // location before and after any movement this turn, e.g. "(3, 2) → (9, 2)"; a single value if they didn't move
        val start = result.attackerStartLocation
        if (field == CombatActionResultField.attackerLocation && start != null && start != result.attackerNewLocation) {
            value = "$start → $value"
        }
        // target HP before and after this action's damage/healing, e.g. "7 → 0"; a single value if unchanged
        val hpBefore = result.targetHPBefore
        if (field == CombatActionResultField.targetHP && hpBefore != null && hpBefore != result.targetHP) {
            value = "$hpBefore → $value"
        }
        val pair = (popupLabels[field] ?: field.name) to value
        val strategy = result.targetStrategy
        if (field == CombatActionResultField.attackerName && strategy != null) {
            // e.g. "kept current target → biggestTarget"
            val narrowing = result.targetNarrowing.joinToString(", ")
            val label = when {
                strategy == TargetSelectionStrategy.onlyTarget -> strategy.name // nothing else to choose from
                narrowing.startsWith("kept current target") -> "currentTarget" // the selector only had the one target
                narrowing.isEmpty() -> strategy.name
                else -> "$narrowing → ${strategy.name}"
            }
            listOf(pair, "strategy" to label)
        }
        else if (field == CombatActionResultField.targetName) listOf(pair, "Location" to "${result.targetLocation}")
        else listOf(pair)
    }

@Composable
fun CombatResultScreen(viewModel: DprViewModel, navHostController: NavHostController)
{
    // battles are added as they finish (the loop may still be running); completion order keeps indices stable
    val uiState by viewModel.uiState.collectAsState()
    val combats = uiState.combatList ?: emptyList()
    val currentCombats by rememberUpdatedState(combats)

    var battleIndex by remember { mutableStateOf(0) }
    var turnId by remember { mutableStateOf(0) }
    var selected by remember { mutableStateOf<List<CombatActionResult>?>(null) }

    // pages: one per finished battle, plus (once all battles are done) a team A death percentages page;
    // swiping past either end wraps around
    val showSummary = !uiState.combatRunning && combats.isNotEmpty()
    val pageCount = combats.size + (if (showSummary) 1 else 0)
    val currentPageCount by rememberUpdatedState(pageCount)
    val isSummary = showSummary && battleIndex == combats.size

    val combat = if (isSummary) null else combats.getOrNull(battleIndex)
    val isFinal = combat != null && turnId == finalTurn(combat)
    val rows = remember(combat, turnId, isSummary) {
        when {
            isSummary -> deathPercentageRows(combats)
            combat == null -> emptyList()
            turnId == finalTurn(combat) -> finalRows(combat)
            else -> combatRows(combat, turnId)
        }
    }

    // a tap that closes the popup must not also be handled by the screen underneath (e.g. as a double tap = go back)
    var popupClosedAt by remember { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    fun closePopup() { selected = null; popupClosedAt = TimeSource.Monotonic.markNow() }
    fun justClosedPopup() = popupClosedAt?.let { it.elapsedNow() < 600.milliseconds } ?: false

    // the table scrolls when its rows don't fit; scrolling is driven by the screen-wide drag handler below
    // (built-in scroll gestures are disabled so they don't compete with the turn swipes)
    val tableScroll = rememberScrollState()
    LaunchedEffect(battleIndex, turnId) { tableScroll.scrollTo(0) }

    // row hit-testing is done at the root, so taps, double taps and swipes all work anywhere on the screen
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var tableCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val rowCoords = remember { mutableMapOf<Int, LayoutCoordinates>() }

    // the pointerInput handlers are created once, so they must read the rows for the current battle/turn via State
    val currentRows by rememberUpdatedState(rows)

    fun rowAt(offset: Offset): List<CombatActionResult>? {
        val root = rootCoords ?: return null
        // ignore rows scrolled out of the visible part of the table
        val table = tableCoords ?: return null
        if (!root.localBoundingBoxOf(table).contains(offset)) return null
        val shown = currentRows
        val index = rowCoords.entries.firstOrNull { (i, c) ->
            i < shown.size && c.isAttached && root.localBoundingBoxOf(c).contains(offset)
        }?.key ?: return null
        return shown[index].results.ifEmpty { null }
    }

    // shared by swipe gestures and arrow keys
    fun changeBattle(delta: Int) {
        val list = currentCombats
        val count = currentPageCount
        if (selected != null || count == 0) return
        battleIndex = (battleIndex + delta).mod(count)   // circular
        list.getOrNull(battleIndex)?.let { turnId = turnId.coerceAtMost(finalTurn(it)) }
    }

    fun changeTurn(delta: Int) {
        val battle = currentCombats.getOrNull(battleIndex)   // null on the death percentages page: no turns
        if (selected != null || battle == null) return
        turnId = (turnId + delta).coerceIn(0, finalTurn(battle))
    }

    // desktop: arrow keys act like swipes in the same direction
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val swipeThreshold = with(LocalDensity.current) { 50.dp.toPx() }
    val popupInset = with(LocalDensity.current) { 100.toDp() } // 100 pixels

    Box(modifier = Modifier
        .fillMaxSize()
        .onGloballyPositioned { rootCoords = it }
        .focusRequester(focusRequester)
        .focusable()
        .onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
            when (event.key) {
                Key.DirectionLeft  -> changeBattle(-1)
                Key.DirectionRight -> changeBattle(1)
                Key.DirectionUp    -> changeTurn(-1)
                Key.DirectionDown  -> changeTurn(1)
                else -> return@onKeyEvent false
            }
            true
        }
        .pointerInput(Unit) {
            detectTapGestures(
                // while the popup is shown, any tap outside it (in the inset margin) closes it
                onDoubleTap = {
                    if (selected != null) closePopup()
                    else if (!justClosedPopup()) navHostController.popBackStack()
                },
                onTap = { offset ->
                    if (selected != null) closePopup()
                    else if (!justClosedPopup()) rowAt(offset)?.let { selected = it }
                },
            )
        }
        .pointerInput(Unit) {
            var total = Offset.Zero
            var atTop = true      // table could not scroll back when the swipe started
            var atBottom = true   // table could not scroll forward when the swipe started
            detectDragGestures(
                onDragStart = {
                    total = Offset.Zero
                    atTop = !tableScroll.canScrollBackward
                    atBottom = !tableScroll.canScrollForward
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    total += dragAmount
                    // vertical drags scroll the table first (no-op when all rows fit)
                    if (selected == null && abs(total.y) > abs(total.x)) tableScroll.dispatchRawDelta(-dragAmount.y)
                },
                onDragEnd = {
                    if (abs(total.x) > abs(total.y)) {
                        // finger moves left: next battle; finger moves right: previous battle
                        if (abs(total.x) >= swipeThreshold) changeBattle(if (total.x < 0) 1 else -1)
                    } else if (abs(total.y) >= swipeThreshold) {
                        // finger moves up: next turn; finger moves down: previous turn (like turning pages) -- but only
                        // if the swipe started with the table already at that edge, otherwise the swipe was used to scroll
                        if (total.y < 0 && atBottom) changeTurn(1)
                        if (total.y > 0 && atTop) changeTurn(-1)
                    }
                },
            )
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // thin status bar
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(outcomeColor(combat))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (isSummary) {
                    Text("team A death percentages", style = MaterialTheme.typography.labelLarge, color = Color.Black)
                } else {
                    // "Battle 3 (12/30 done)": page-style battle number, then battles finished so far out of the total
                    val total = if (uiState.combatTotal > 0) uiState.combatTotal else combats.size
                    val battleLabel = if (combat == null) "-" else "${battleIndex + 1} (${combats.size}/$total done)"
                    Text("Battle $battleLabel", style = MaterialTheme.typography.labelLarge, color = Color.Black)
                    val turnLabel = if (isFinal) "Final results" else "Turn $turnId of ${maxTurn(combat)}"
                    Text(turnLabel, style = MaterialTheme.typography.labelLarge, color = Color.Black)
                }
            }

            if (combats.isEmpty()) {
                Text("No combat results. Run a combat simulation (C) first.", modifier = Modifier.padding(16.dp))
            }

            Column(modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { tableCoords = it }
                // desktop: mouse wheel / trackpad scrolls the table
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Scroll && selected == null) {
                                tableScroll.dispatchRawDelta(event.changes.first().scrollDelta.y * 40.dp.toPx())
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                .verticalScroll(tableScroll, enabled = false)
            ) {
                rows.forEachIndexed { index, row ->
                    // unsuccessful attacks: light grey background (with dark text, so it stays readable in dark theme)
                    // attacker started their turn with a condition: red text
                    val startedWithCondition = !isFinal && row.result?.attackerStartCondition?.isNotEmpty() == true
                    val textColor = when {
                        startedWithCondition || row.dead -> Color(0xFFC62828) // red
                        row.noDamage -> Color.Black
                        else -> Color.Unspecified
                    }
                    Row(modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { rowCoords[index] = it }
                        .background(if (row.noDamage) Color(0xFFE0E0E0) else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(row.name, modifier = Modifier.weight(0.35f), fontWeight = FontWeight.Bold, color = textColor)
                        Text(row.value, modifier = Modifier.weight(0.65f), color = textColor)
                    }
                    HorizontalDivider()
                }
            }
        }

        // detail popup: single or double tap to dismiss
        val detail = selected
        if (detail != null && combat != null) {
            Box(modifier = Modifier
                .matchParentSize()
                .padding(popupInset)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline)
                .pointerInput(detail) { detectTapGestures(onTap = { closePopup() }, onDoubleTap = { closePopup() }) }
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
            ) {
                Column {
                    popupSections(detail).forEachIndexed { i, section ->
                        // empty row between the attacker section and each target section
                        if (i > 0) Spacer(Modifier.height(24.dp))
                        section.forEach { (field, value) ->
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(field, modifier = Modifier.weight(0.4f), fontWeight = FontWeight.Bold)
                                Text(value, modifier = Modifier.weight(0.6f))
                            }
                        }
                    }
                }
            }
        }
    }
}
