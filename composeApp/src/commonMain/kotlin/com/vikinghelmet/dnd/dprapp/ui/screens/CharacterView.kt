package com.vikinghelmet.dnd.dprapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vikinghelmet.dnd.dpr.action.Action
import com.vikinghelmet.dnd.dpr.action.Attack
import com.vikinghelmet.dnd.dpr.action.Damage
import com.vikinghelmet.dnd.dpr.action.Turn
import com.vikinghelmet.dnd.dpr.action.Weapon
import com.vikinghelmet.dnd.dpr.action.enums.WeaponProperty
import com.vikinghelmet.dnd.dpr.character.actions.ActionModifier
import com.vikinghelmet.dnd.dpr.scenario.onesided.Scenario
import com.vikinghelmet.dnd.dpr.scenario.onesided.ScenarioCalculator
import com.vikinghelmet.dnd.dpr.spells.Spell
import com.vikinghelmet.dnd.dpr.util.Constants
import com.vikinghelmet.dnd.dpr.util.Globals
import com.vikinghelmet.dnd.dpr.util.Party
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vikinghelmet.dnd.dpr.action.Combatant
import com.vikinghelmet.dnd.dpr.character.stats.AbilityType
import com.vikinghelmet.dnd.dpr.editable.EditablePlayerCharacter
import com.vikinghelmet.dnd.dpr.util.NumericRange
import com.vikinghelmet.dnd.dprapp.DprViewModel
import com.vikinghelmet.dnd.dprapp.ui.widgets.BasicTextMenu
import com.vikinghelmet.dnd.dprapp.ui.widgets.NumericMenu
import kotlin.uuid.ExperimentalUuidApi

fun highlightIncrease(val1: Int, val2: Int): Color = if (val1 == val2) Color.Black else Color.Blue


@OptIn(ExperimentalMaterial3Api::class, ExperimentalUuidApi::class)
@Composable
//@Preview
fun CharacterView(viewModel: DprViewModel, combatant: Combatant?)
{
    var modifyCounter: Int by remember { mutableStateOf(0) }

    // spells planned up to this character's level (the Level menu below changes it and bumps modifyCounter)
    val spellSelections = remember(combatant, modifyCounter) {
        (combatant as? EditablePlayerCharacter)?.let { it.getSpellSelectionsBySpellLevel(it.getLevel()) } ?: emptyMap()
    }

    val character = combatant as EditablePlayerCharacter
    val subclass = character.getSubclassName()

    // no OK button: save the character's editable fields (e.g. level) when this view goes away -
    // navigating back or to PlanningScreen, or switching to another character
    DisposableEffect(character) {
        onDispose {
            // only if its file still exists: Del removes the file and then this view, and must not re-create it
            if (dprFiles.getEditableFields(character.editableFields.name) != null) {
                println("saving character to local file: ${character.editableFields.name}")
                dprFiles.saveEditableCharacter(character.editableFields)
            }
        }
    }

    // same Proximity menu as CombatStartScreen (shared via the view model); ranges come from this character's actions
    var proximity by remember { mutableStateOf(viewModel.getProximity()) }
    val rangeOptions = remember(character, modifyCounter) {
        character.getActionsAvailable().getRanges().sorted().map { Pair("$it", Color.Black) }
    }

    // spells and weapons usable as the main action at the current proximity, by the simulator's own rules
    // (ActionsAvailable.getPrimaryAction); bonus-action-only spells are not highlighted (they appear in the popup's BA menu)
    val inRange: Map<String, Action> = remember(character, modifyCounter, proximity) {
        character.getActionsAvailable().getPrimaryAction(proximity).associateBy { it.getActionName() }
    }
    fun rangeColor(name: String) = if (name in inRange) Color.Blue else Color.Unspecified

    // tapping a blue (in range) action shows its average damage in a popup
    var popupAction by remember { mutableStateOf<Action?>(null) }
    fun actionClick(name: String): Modifier =
        inRange[name]?.let { action -> Modifier.clickable {
            // no team B yet: make it a Goblin (the popup's target), so CombatStartScreen starts with it too
            if (viewModel.getCombatant(false) == null) {
                viewModel.setCombatant(Globals.getMonster("Goblin"), false)
                saveSettings(viewModel)
            }
            popupAction = action
        } } ?: Modifier

    popupAction?.let { action ->
        ActionDamagePopup(viewModel, character, action, proximity) { popupAction = null }
    }

    // Level, then Proximity to its right
    Row(modifier = Modifier.padding(start = 20.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Level")
        Column(modifier = Modifier.padding(start = 20.dp)) {
            // NumericMenu(viewModel.getCharacterLevel(), { newLevel ->
            NumericMenu(NumericRange(character.from.getLevel(), 20, character.getLevel()), { newLevel ->
                character.editableFields.level = newLevel
                modifyCounter++
            })
        }

        Text(text = "Range", modifier = Modifier.padding(start = 20.dp, end = 10.dp))

        BasicTextMenu("$proximity", rangeOptions, 40.dp, 90.dp) { newValue ->
            println("new proximity: $newValue")
            proximity = newValue.toInt()
            viewModel.setProximity(proximity)
        }
    }

    HorizontalDivider(modifier = Modifier.padding(top = 20.dp), thickness = 2.dp)

    Row(modifier = Modifier.padding(start = 20.dp, top = 10.dp)) {
        Column {
            Text("Class")
            if (subclass != null) Text("Subclass")
            Text("Prof Bonus")
            if (character.getSpellAbilityType() != null) Text("Spell DC")
        }
        Column(modifier = Modifier.padding(start = 20.dp)) {
            Text(character.getClassName())
            if (subclass != null) Text(subclass)
//                    Text(character.getProficiencyBonus().toString())
//                    if (character.getSpellAbilityType() != null) Text(character.getSpellSaveDC().toString())

            var current = character.getProficiencyBonus()
            Text(
                text = current.toString(),
                color = highlightIncrease(character.from.getProficiencyBonus(), current)
            )

            if (character.getSpellAbilityType() != null) {
                current = character.getSpellSaveDC()
                Text(current.toString(), color = highlightIncrease(character.from.getSpellSaveDC(), current))
            }
        }
    }

    Spacer(modifier = Modifier.padding(top = 20.dp))

    // NOTE: resist the urge to refactor this stat block into common code shared with CharacterScreen
    // that refactoring only leads to misery and woe (mismanaged composable state)
    Row(modifier = Modifier.padding(start = 20.dp, top = 10.dp)) {
        Column(modifier = Modifier.padding(start = 0.dp)) {
            Text(AbilityType.Strength.toShortName())
            Text(AbilityType.Dexterity.toShortName())
            Text(AbilityType.Constitution.toShortName())
        }
        Column(modifier = Modifier.padding(start = 20.dp)) {
            listOf(AbilityType.Strength, AbilityType.Dexterity, AbilityType.Constitution).forEach {
                val baselineScore = character.from.getAbilityScore(it)
                val currentScore = character.getAbilityScore(it)
                Text(text = (currentScore).toString(), color = highlightIncrease(baselineScore, currentScore))
            }
        }
        Column(modifier = Modifier.padding(start = 60.dp)) {
            Text(AbilityType.Intelligence.toShortName())
            Text(AbilityType.Wisdom.toShortName())
            Text(AbilityType.Charisma.toShortName())
        }
        Column(modifier = Modifier.padding(start = 20.dp)) {
            listOf(AbilityType.Intelligence, AbilityType.Wisdom, AbilityType.Charisma).forEach {
                val baselineScore = character.from.getAbilityScore(it)
                val currentScore = character.getAbilityScore(it)
                Text(text = (currentScore).toString(), color = highlightIncrease(baselineScore, currentScore))
            }
        }
    }

    if (character.getFeatList().isNotEmpty()) {
        HorizontalDivider(modifier = Modifier.padding(top = 20.dp), thickness = 2.dp)
        Row(modifier = Modifier.padding(start = 20.dp, top = 10.dp)) {
            Column {
                Text("Feat", fontWeight = FontWeight.Bold)
                character.getFeatList().forEach { feat -> Text(feat.toString()) }
            }
        }
    }

    for (selection in spellSelections) {
        if (selection.value.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(top = 20.dp), thickness = 2.dp)
            Row(modifier = Modifier.padding(start = 20.dp, top = 10.dp)) {
                Column {
                    val label = if (selection.key == 0) "Cantrips" else "Level ${selection.key} Spells"
                    Text(label, fontWeight = FontWeight.Bold)
                    for (spell in selection.value) {
                        Text(spell.name, color = rangeColor(spell.name), modifier = actionClick(spell.name))
                    }
                }
            }
        }
    }

    if (character.getWeaponList().isNotEmpty()) {
        HorizontalDivider(modifier = Modifier.padding(top = 20.dp), thickness = 2.dp)
        Row(modifier = Modifier.padding(start = 20.dp, top = 10.dp)) {
            Column {
                Text("Weapon", fontWeight = FontWeight.Bold)
                character.getWeaponList().distinct()
                    .forEach { weapon -> Text(weapon.name.replace(",.*".toRegex(), ""), color = rangeColor(weapon.getActionName()), modifier = actionClick(weapon.getActionName())) }
            }
            Column(modifier = Modifier.padding(start = 20.dp)) {
                Text("Hit", fontWeight = FontWeight.Bold)
                character.getWeaponList().distinct()
                    .forEach { weapon -> Text("+" + character.getAttackBonus(weapon).toString(), color = rangeColor(weapon.getActionName()), modifier = actionClick(weapon.getActionName())) }
            }
            Column(modifier = Modifier.padding(start = 20.dp)) {
                Text("Damage", fontWeight = FontWeight.Bold)
                character.getWeaponList().distinct().forEach { weapon ->
                    Text(damageText(weapon.getDamageList()), color = rangeColor(weapon.getActionName()), modifier = actionClick(weapon.getActionName()))
                }
            }
        }
    }
}


/** weapon damage as "1d8 + 3" (weapon and ability bonuses combined, no damage type); several entries joined by ", " */
private fun damageText(damageList: List<Damage>): String =
    damageList.joinToString(", ") { d ->
        val n = d.bonus + d.abilityBonus
        when {
            n > 0 -> "${d.dice} + $n"
            n < 0 -> "${d.dice} - ${-n}"
            else  -> "${d.dice}"
        }
    }

/**
 * Popup (inset 100dp top/bottom, 50dp left/right) with an action's damage for one use, from ScenarioCalculator, optionally combined with a bonus
 * action available at the current proximity (BA spells; for a Light weapon, an off-hand Light weapon attack).
 * Target: team B from CombatStartScreen (first member of a party); team B is set to a Goblin on click if empty.
 * Tapping outside the popup closes it.
 */
@Composable
private fun ActionDamagePopup(
    viewModel: DprViewModel, character: EditablePlayerCharacter, action: Action, proximity: Int, onDismiss: () -> Unit)
{
    val target: Combatant = when (val b = viewModel.getCombatant(false)) {
        is Party -> b.characterList.firstOrNull()
        is Combatant -> b
        else -> null
    } ?: Globals.getMonster("Goblin")

    val actionIsBonusAction = action is Spell && action.isBonusAction()

    // bonus actions that can go with this action (same rules as TurnBuilder): BA spells in range, minus the
    // "immediately after hitting" ones (smites etc.) unless the action is a weapon attack; off-hand Light weapons
    val bonusActions: Map<String, Action> = remember(action, proximity) {
        if (actionIsBonusAction) return@remember emptyMap()
        val spells = character.getPreparedBonusActionSpells(proximity)
            .filter { action is Weapon || !it.takeImmediatelyAfterHitting() }
        val lightWeapons = if (action is Weapon && action.hasWeaponProperty(WeaponProperty.Light))
            character.getActionsAvailable().getLightWeaponsForBA(proximity, action) else emptyList()
        (spells + lightWeapons).associateBy { it.getActionName() }
    }
    val none = "none"
    var bonusName by remember(action) { mutableStateOf(none) }

    // action modifiers that change damage in ScenarioCalculator: weapon attacks only, and only those that add
    // damage dice on a hit (e.g. Dreadful Strike, Colossus Slayer, Polar Strikes); applied once, to this attack
    val modifiers: Map<String, ActionModifier> = remember(action) {
        if (action !is Weapon) emptyMap()
        else character.getActionModifiersAvailable().filter { it.getDamage().dice.isNotEmpty() }.associateBy { it.toString() }
    }
    var modifierName by remember(action) { mutableStateOf(none) }

    val damage = remember(action, target, bonusName, modifierName) {
        fun dpr(attacks: List<Attack>) = ScenarioCalculator(
            Scenario(character, listOf(Turn(attacks)), 1, Constants.DEFAULT_TARGET_SPACING)
        ).calculateDPRForAllTurns().totalDamage

        val main = Attack(target, action, listOfNotNull(modifiers[modifierName]).toMutableList(), isBonusAction = actionIsBonusAction)
        val bonus = bonusActions[bonusName]?.let { Attack(target, it, isBonusAction = true) }
        when {
            bonus == null -> dpr(listOf(main))
            // like TurnBuilder: try the BA after and (unless it must follow a hit) before the action; keep the better
            bonus.action is Spell && (bonus.action as Spell).takeImmediatelyAfterHitting() -> dpr(listOf(main, bonus))
            else -> maxOf(dpr(listOf(main, bonus)), dpr(listOf(bonus, main)))
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // inset 100dp top/bottom, 50dp left/right
        Box(modifier = Modifier.fillMaxSize().clickable(onClick = onDismiss).padding(horizontal = 50.dp, vertical = 100.dp)) {
            Column(modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline)
                .pointerInput(Unit) { detectTapGestures { } }  // consume taps inside the popup, so they don't close it
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
            ) {
                @Composable
                fun line(label: String, content: @Composable () -> Unit) {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(label, modifier = Modifier.weight(0.4f), fontWeight = FontWeight.Bold)
                        Box(modifier = Modifier.weight(0.6f)) { content() }
                    }
                }

                line("action") { Text(action.getActionName() + (if (actionIsBonusAction) " (BA)" else "")) }

                if (bonusActions.isNotEmpty()) {
                    line("BA") {
                        val options = (listOf(none) + bonusActions.keys).map { Pair(it, Color.Black) }
                        BasicTextMenu(bonusName, options, 140.dp, 180.dp) { bonusName = it }
                    }
                }

                if (modifiers.isNotEmpty()) {
                    line("modifier") {
                        val options = (listOf(none) + modifiers.keys).map { Pair(it, Color.Black) }
                        BasicTextMenu(modifierName, options, 140.dp, 180.dp) { modifierName = it }
                    }
                }

                line("damage") { Text(Globals.getPercent(damage)) }
            }
        }
    }
}
