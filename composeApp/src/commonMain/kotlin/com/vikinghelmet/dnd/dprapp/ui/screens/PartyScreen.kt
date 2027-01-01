package com.vikinghelmet.dnd.dprapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.vikinghelmet.dnd.dpr.editable.EditablePlayerCharacter
import com.vikinghelmet.dnd.dpr.util.Party
import com.vikinghelmet.dnd.dprapp.DprViewModel
import com.vikinghelmet.dnd.dprapp.ViewType
import com.vikinghelmet.dnd.dprapp.ui.widgets.CombatantMenu

/**
 * Create or edit a party:
 * - party name menu: pick an existing party, or type a new name and press Enter/Done to create it
 * - member menu: pick a player character, then + / - adds it to / removes it from the party; $ opens MoneyScreen
 * - table of the party's members
 * Every change is saved with DprFiles.saveParty. Double tap goes back.
 * Tapping a member's row goes back to CombatantScreen with that character selected.
 */
@Composable
fun PartyScreen(viewModel: DprViewModel, navHostController: NavHostController)
{
    // party chosen on CombatantScreen (if any): select it on arrival
    val initialParty = remember {
        viewModel.partyToShow?.let { dprFiles.getParty(it) }.also { viewModel.partyToShow = null }
    }
    val partyNameState = rememberTextFieldState(initialParty?.partyName ?: "")
    val memberState = rememberTextFieldState()

    var changeCounter by remember { mutableStateOf(0) }   // bumped on every change, to refresh the table and menus

    val parties = remember(changeCounter) { dprFiles.getPartyList() }
    val characters = remember { dprFiles.getEditableCharacterList() }

    // both fields work from their text, whether it was typed or picked from the menu (no Enter needed):
    // - party: the saved party with the typed name, if any (a new name is saved on the first +)
    // - member: the player character with the typed name, if any
    val typedPartyName = partyNameState.text.toString().trim()
    val typedMemberName = memberState.text.toString().trim()
    val party: Party? = parties.firstOrNull { it.partyName.equals(typedPartyName, ignoreCase = true) }
    val member: EditablePlayerCharacter? = characters.firstOrNull { it.getName().equals(typedMemberName, ignoreCase = true) }

    // last saved party shown on this screen: typing "delete" replaces the name, so remember which party it was
    var shownPartyName by remember { mutableStateOf(initialParty?.partyName) }
    LaunchedEffect(party?.partyName) { party?.let { shownPartyName = it.partyName } }

    // "delete" + Enter/Done in the party name field: delete the shown party (file, and as team A/B selection)
    fun deleteShownParty() {
        val name = shownPartyName ?: return
        println("deleting party: $name")
        dprFiles.deleteParty(name)
        for (onTeamA in listOf(true, false)) {
            val team = viewModel.getCombatant(onTeamA)
            if (team is Party && team.partyName == name) viewModel.setCombatant(null, onTeamA)
        }
        saveSettings(viewModel)
        shownPartyName = null
        partyNameState.setTextAndPlaceCursorAtEnd("")
        changeCounter++
    }

    fun save(p: Party) {
        println("saving party: ${p.partyName} = ${p.localList}")
        dprFiles.saveParty(p)
        changeCounter++
    }

    Column(
        modifier = Modifier
            .padding(20.dp)
            .safeContentPadding()
            .fillMaxSize()
            .combinedClickable(onClick = {}, onDoubleClick = { navHostController.popBackStack() })
    ) {
        // party name: existing party (menu / partial match), or Enter/Done on a new name creates an empty party
        CombatantMenu(partyNameState, false, parties, label = "Party Name", onEnter = { text ->
            val name = text.trim()
            if (name.equals("delete", ignoreCase = true)) {
                if (shownPartyName != null && parties.any { it.partyName == shownPartyName }) deleteShownParty()
                else partyNameState.setTextAndPlaceCursorAtEnd("")   // no saved party shown: nothing to delete
                return@CombatantMenu true
            }
            val isNew = name.isNotEmpty() && parties.none { it.partyName.equals(name, ignoreCase = true) }
            if (isNew) {
                save(Party(name, emptyList()))
                partyNameState.setTextAndPlaceCursorAtEnd(name)
            }
            isNew
        }) { selected ->
            if (selected is Party) {
                partyNameState.setTextAndPlaceCursorAtEnd(selected.partyName)
            }
        }

        // party member: any player character
        Box(modifier = Modifier.padding(top = 20.dp)) {
            CombatantMenu(memberState, false, characters, label = "Party Member") { selected ->
                if (selected is EditablePlayerCharacter) {
                    memberState.setTextAndPlaceCursorAtEnd(selected.getName())
                }
            }
        }

        val p = party
        val m = member
        Row(modifier = Modifier.padding(top = 10.dp)) {
            Button(
                modifier = Modifier.widthIn(min = 80.dp),
                enabled = typedPartyName.isNotEmpty() && m != null && p?.contains(m.getName()) != true,
                onClick = {
                    val target = p ?: Party(typedPartyName, emptyList())   // new name: create the party now
                    target.add(m!!)
                    save(target)
                }
            ) { Text("+", maxLines = 1, softWrap = false) }

            Button(
                modifier = Modifier.padding(start = 20.dp).widthIn(min = 80.dp),
                enabled = p != null && m != null && p.contains(m.getName()),
                onClick = { p!!.remove(m!!.getName()); save(p) }
            ) { Text("-", maxLines = 1, softWrap = false) }

            Button(
                modifier = Modifier.padding(start = 20.dp),
                onClick = { navHostController.navigate(ViewType.money.name) }
            ) { Text("$", maxLines = 1, softWrap = false) }

            // Combat: make this party team A, then go to CombatStartScreen
            Button(
                modifier = Modifier.padding(start = 20.dp).widthIn(min = 80.dp),
                enabled = p != null && p.characterList.isNotEmpty(),
                onClick = {
                    viewModel.setCombatant(p, true)
                    saveSettings(viewModel)
                    if (!navHostController.popBackStack(ViewType.combatStart.name, inclusive = false)) {
                        navHostController.navigate(ViewType.combatStart.name)
                    }
                }
            ) { Text("Combat", maxLines = 1, softWrap = false) }
        }

        // members table
        if (p != null) {
            key(changeCounter) {
                HorizontalDivider(modifier = Modifier.padding(top = 20.dp), thickness = 2.dp)
                Text("${p.partyName} (${p.localList.size})", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))

                Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp).background(Color.LightGray)) {
                    Text("Name",  modifier = Modifier.weight(0.5f).padding(4.dp), fontWeight = FontWeight.Bold)
                    Text("Class", modifier = Modifier.weight(0.35f).padding(4.dp), fontWeight = FontWeight.Bold)
                    Text("Level", modifier = Modifier.weight(0.15f).padding(4.dp), fontWeight = FontWeight.Bold)
                }
                for (name in p.localList) {
                    val c = p.characterList.firstOrNull { it.getName() == name }
                    Row(modifier = Modifier.fillMaxWidth().clickable(enabled = c != null) {
                        viewModel.combatantToShow = c
                        navHostController.popBackStack()
                    }) {
                        Text(name,                           modifier = Modifier.weight(0.5f).padding(4.dp))
                        Text(c?.getClassName() ?: "missing", modifier = Modifier.weight(0.35f).padding(4.dp))
                        Text(c?.getLevel()?.toString() ?: "", modifier = Modifier.weight(0.15f).padding(4.dp))
                    }
                }
            }
        }
    }
}
