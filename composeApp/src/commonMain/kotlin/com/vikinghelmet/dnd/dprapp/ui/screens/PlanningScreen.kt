package com.vikinghelmet.dnd.dprapp.ui.screens

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.vikinghelmet.dnd.dpr.editable.EditablePlayerCharacter
import com.vikinghelmet.dnd.dprapp.DprViewModel
import com.vikinghelmet.dnd.dprapp.data.PlanViewModel
import com.vikinghelmet.dnd.dprapp.ui.widgets.BasicTextMenu
import com.vikinghelmet.dnd.dprapp.ui.widgets.FeatMenu
import kotlin.uuid.ExperimentalUuidApi


@OptIn(ExperimentalMaterial3Api::class, ExperimentalUuidApi::class)
@Composable
fun PlanningScreen(viewModel: DprViewModel,
                   navHostController: NavHostController)
{
    var character: EditablePlayerCharacter = viewModel.getCurrentCharacter()!!
    var planViewModel = remember { PlanViewModel(character) }

    // every change goes into the character right away: on returning, CombatantScreen's CharacterView is composed
    // before this screen is disposed, so it must already see the new plan (spells, feats, subclass)
    fun commit() {
        character.editableFields.plan = planViewModel.toPersistentFormat()
    }

    // no OK button: the plan is saved to file when leaving this screen (back / double tap)
    DisposableEffect(Unit) {
        onDispose {
            println("saving plan to local file")
            commit()
            dprFiles.saveEditableCharacter(character.editableFields)
        }
    }

    Column(
        modifier = Modifier
            .padding(20.dp)
            .safeContentPadding()
            .fillMaxSize()
            .combinedClickable(onClick = {}, onDoubleClick =  { navHostController.popBackStack() })
    ) {
        for (p in planViewModel.plan)
        {
            if (!p.addFeat && !p.addFS && p.spellsToAdd.isEmpty() && !p.addSubclass) continue

            if (p.level > 1) {
                HorizontalDivider(modifier = Modifier.padding(top = 20.dp), thickness = 2.dp)
            }

            Row(modifier = Modifier.padding(top = 10.dp)) {
                Text("Level ${p.level}", fontWeight = FontWeight.Bold)
            }

            if (p.addSubclass) {
                Row(modifier = Modifier.padding(start = 20.dp, top = 10.dp)) {
                    Column {
                        Text("Subclass", modifier = Modifier.padding(end = 10.dp))
                    }
                    Column (modifier = Modifier.padding(start = 20.dp)) {
                        BasicTextMenu(p.subclass ?: "", planViewModel.getSubclassOptions(), 200.dp, 200.dp) {
                            p.subclass = it
                            commit()
                        }
                    }
                }
            }

            if (p.addFeat) {
                FeatMenu(p, character, false, { feat, asi1, asi2 -> run { p.feat = feat; p.asi1 = asi1; p.asi2 = asi2; commit() }})
            }

            if (p.addFS) {
                FeatMenu(p, character, true) { feat, asi1, asi2 -> run { p.feat = feat; p.asi1 = asi1; p.asi2 = asi2; commit() } }
            }

            for (s in p.spellsToAdd) {
                Row(modifier = Modifier.padding(start = 20.dp, top = 10.dp)) {
                    Column {
                        Text(if (s.spellLevel == 0) "Cantrip" else "L${s.spellLevel} Spell", modifier = Modifier.padding(end = 10.dp))
                    }
                    Column (modifier = Modifier.padding(start = 20.dp)) {
                        BasicTextMenu(s.selectedSpell, s.options, 200.dp, 200.dp) {
                            s.selectedSpell = it
                            commit()
                        }
                    }
                }
            }
        }


    }
}
