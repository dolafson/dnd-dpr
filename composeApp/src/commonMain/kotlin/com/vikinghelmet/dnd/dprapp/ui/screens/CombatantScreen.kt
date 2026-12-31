package com.vikinghelmet.dnd.dprapp.ui.screens

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.vikinghelmet.dnd.dpr.action.CombatantMenuItem
import com.vikinghelmet.dnd.dpr.editable.EditableFields
import com.vikinghelmet.dnd.dpr.editable.EditablePlayerCharacter
import com.vikinghelmet.dnd.dpr.monsters.Monster
import com.vikinghelmet.dnd.dpr.util.Globals
import com.vikinghelmet.dnd.dpr.util.Party
import com.vikinghelmet.dnd.dprapp.DprViewModel
import com.vikinghelmet.dnd.dprapp.ViewType
import com.vikinghelmet.dnd.dprapp.data.Loader
import com.vikinghelmet.dnd.dprapp.data.Loader.addEditableCharacter
import com.vikinghelmet.dnd.dprapp.data.Loader.getRemoteJson
import com.vikinghelmet.dnd.dprapp.ui.widgets.CombatantMenu
import dev.shivathapaa.logger.api.LogLevel
import dev.shivathapaa.logger.api.LoggerFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi

fun isUrlOrID(str: String): Boolean {
    return str.startsWith("http://") || str.startsWith("https://") || str.toIntOrNull() != null
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalUuidApi::class)
@Composable
//@Preview
fun CombatantScreen(viewModel: DprViewModel, navHostController: NavHostController, onTeamA: Boolean)
{
    val logger = LoggerFactory.get("com.vikinghelmet.dnd.dprapp.ui.screens.CombatantScreen")

    // set when Plan is pressed; saveable, so it survives while PlanningScreen is on top of this screen
    var returningFromPlan by rememberSaveable { mutableStateOf(false) }

    // character to show: coming back from PlanningScreen -> the character last viewed here (the one sent to Plan);
    // otherwise (app start for team A, or CombatStartScreen's View for team B) -> that team's selected combatant
    fun initialCombatant() =
        (if (returningFromPlan) viewModel.getCurrentCharacter() else null) ?: viewModel.getCombatant(onTeamA)

    var combatant by remember { mutableStateOf(initialCombatant()) }
    val textFieldState = rememberTextFieldState(combatant?.toString() ?: "")

    var currentProgress by remember { mutableFloatStateOf(5f) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val options = remember { mutableListOf<CombatantMenuItem>() }

    LaunchedEffect(Unit) {
        options.clear()
        options.addAll(getCombatants()) //dprFiles.getEditableCharacterNameList())

        returningFromPlan = false
        textFieldState.setTextAndPlaceCursorAtEnd(combatant?.toString() ?: "")
    }

    // team A's screen is the app's first screen, shown before ScreenNavigator has loaded the saved settings
    // (and the character files): when the team's combatant arrives, show it if nothing is shown yet
    val uiState by viewModel.uiState.collectAsState()
    val teamCombatant = if (onTeamA) uiState.combatantA else uiState.combatantB
    LaunchedEffect(teamCombatant) {
        if (combatant == null && teamCombatant != null) {
            combatant = teamCombatant
            textFieldState.setTextAndPlaceCursorAtEnd(teamCombatant.toString())
        }
        options.clear()
        options.addAll(getCombatants())
    }

    // back (double tap), unless this is the first screen (nothing to go back to)
    fun goBack() {
        if (navHostController.previousBackStackEntry != null) navHostController.popBackStack()
    }

    // no OK button: choosing a character (or monster/party) makes it this team's selection right away
    fun select(selected: CombatantMenuItem?) {
        combatant = selected
        if (selected != null) {
            viewModel.setCombatant(selected, onTeamA)
            saveSettings(viewModel)
        }
    }

    fun reset() {
        combatant = null
        textFieldState.setTextAndPlaceCursorAtEnd("")
    }

    suspend fun addPartyBackground(party: Party) {
        currentProgress = 5f
        delay(1)
        loading = true

        println("fetching party ...")
        delay(1)
        var count = 1
        val size = party.remoteList.size
        party.remoteList.forEach { url ->
            val json = getRemoteJson(url)
            val added = addEditableCharacter(url, json!!)
            if (added != null) {
                party.add(added)
                options.add(added)
            }
            currentProgress = (count++ * 1f) / (size * 1f)
            delay(1)
        }
        options.add(party)
        dprFiles.saveParty(party)
        loading = false
    }

    fun addCharacter(addText: String) {
        if (addText == "debug") {
            println("attempting to set debug logging")
            Globals.initLogger(LogLevel.DEBUG)
            logger.info { "debug logging enabled" }
            textFieldState.setTextAndPlaceCursorAtEnd("")
            return
        }
        else if (addText == "kaboom") {
            dprFiles.deleteAll()
            reset()
            options.clear()
            return
        }

        val oldCharacter = combatant as? EditablePlayerCharacter
        var newCharacter: EditablePlayerCharacter? = oldCharacter
        val currentText = textFieldState.text.toString()

        if (options.isNotEmpty() && !isUrlOrID(currentText) && !currentText.contains("/")) {
            val editableFields = EditableFields(currentText, oldCharacter!!, viewModel.getCharacterLevel())
            dprFiles.saveEditableCharacter(editableFields)
            newCharacter = EditablePlayerCharacter(oldCharacter, editableFields)
            viewModel.setCombatant(newCharacter, onTeamA)
            options.add(newCharacter)
        }
        else {
            logger.info { "loading, input text: $currentText" }
            val json = Loader.getRemoteJson(currentText)
            if (json.isNullOrBlank()) {
                logger.error { "addCharacter($currentText), json is null or blank" }
            }
            else if (json.contains("\"partyName\"")) {
                logger.info { "loading party: $json" }
                scope.launch { addPartyBackground(Json.decodeFromString(json)) }
                reset()
            }
            else {
                logger.info { "loading editable character: ${json.substring(0, 30) + "..."}" }
                val addResult = Loader.addEditableCharacter(currentText, json)
                if (addResult != null) {
                    options.add(addResult)
                    newCharacter = addResult
                    textFieldState.setTextAndPlaceCursorAtEnd(addResult.toString())
                }
            }
        }

        select(newCharacter)
        //println("after adding new character(s), options = $options, combatant = ${combatant?.getName()}")
    }

    Column(
        modifier = Modifier
            .padding(20.dp)
            .safeContentPadding()
            .fillMaxSize()
            .combinedClickable(onClick = {}, onDoubleClick =  { goBack() })
    ) {
        // Enter / Done: text that looks like a URL, ID or file path loads it (character or party);
        // anything else keeps the default behaviour (select the partial / exact match)
        CombatantMenu(textFieldState, false, getCombatants(), onEnter = { text ->
            val load = isUrlOrID(text) || text.contains("/")   // same test addCharacter uses for loading
            if (load) addCharacter(text)
            load
        }) { selected ->
            select(selected)
            textFieldState.setTextAndPlaceCursorAtEnd(selected?.toString() ?: "")
        }

        // buttons only for a player character (not for a monster, a party, or nothing selected)
        if (combatant is EditablePlayerCharacter) {
            // top row: Del, Plan, $  (adding is done from the menu: Enter on a URL, ID or file path)
            Row(modifier = Modifier.padding(start = 20.dp, top = 10.dp)) {

                Button(
                    onClick = {
                        val name = textFieldState.text.toString()
                        if (combatant == viewModel.getCombatant(onTeamA)) {
                            viewModel.setCombatant(null, onTeamA)
                        }
                        dprFiles.deleteEditableCharacter(name)
                        options.remove(combatant!!)
                        combatant = null
                        textFieldState.setTextAndPlaceCursorAtEnd("")
                    }
                ) { Text("Del") }

                Button(
                    modifier = Modifier.padding(start = 20.dp),
                    onClick = {
                        viewModel.setCurrentCharacter(combatant as EditablePlayerCharacter?)
                        returningFromPlan = true
                        navHostController.navigate(ViewType.plan.name)
                    }
                ) { Text("Plan") }

                Button(
                    modifier = Modifier.padding(start = 20.dp),
                    onClick = { navHostController.navigate(ViewType.money.name) }
                ) { Text("$") }
            }

            // second row: Party, Combat (indented 20dp more than the top row)
            Row(modifier = Modifier.padding(start = 40.dp, top = 10.dp)) {
                Button(
                    onClick = { println("Party: not implemented yet") }   // TODO: placeholder
                ) { Text("Party") }

                Button(
                    modifier = Modifier.padding(start = 20.dp),
                    onClick = {
                        // for now, Combat = CombatStartScreen: go back to it if it is already on the back stack, else open it
                        if (!navHostController.popBackStack(ViewType.combatStart.name, inclusive = false)) {
                            navHostController.navigate(ViewType.combatStart.name)
                        }
                    }
                ) { Text("Combat") }
            }
        }

        if (loading) {
            Spacer(Modifier.height(20.dp))
            LinearProgressIndicator(progress = { currentProgress }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(20.dp))
        }

        if (combatant == null) {
            // do nothing
        }
        else if (combatant is EditablePlayerCharacter) {
            // keyed by character: switching characters starts CharacterView fresh (spell list, ranges, popup)
            key(combatant) {
                CharacterView(viewModel, combatant as EditablePlayerCharacter)
            }
        }
        else if (combatant is Monster) {
            MonsterView(combatant as Monster?)
        }
        else {
            logger.warn { "TODO: display party members" }
        }

    }
}
