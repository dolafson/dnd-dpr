package com.vikinghelmet.dnd.dprapp.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vikinghelmet.dnd.dpr.util.DprFiles
import com.vikinghelmet.dnd.dpr.util.Globals
import com.vikinghelmet.dnd.dprapp.DprViewModel
import com.vikinghelmet.dnd.dprapp.Secrets
import com.vikinghelmet.dnd.dprapp.ViewType
import com.vikinghelmet.dnd.dprapp.data.Loader
import com.vikinghelmet.dnd.dprapp.getDocumentsDirPath
import dev.shivathapaa.logger.api.LogLevel
import dpr.composeapp.generated.resources.Res

val dprFiles = DprFiles(getDocumentsDirPath())

fun saveSettings(viewModel: DprViewModel) {
    DprFiles(getDocumentsDirPath()).saveSettings(viewModel.uiState.value.getSettings())
}

@Composable
fun ScreenNavigator(viewModel: DprViewModel = viewModel { DprViewModel() },
                    navController: NavHostController = rememberNavController())
{
    Globals.initLogger(LogLevel.WARN)

    LaunchedEffect(Unit) {
        println("ScreenNavigator: launchedEffect")

        for (filename in mutableListOf("files/spells.json", "files/extra.spells.json")) {
            Globals.addSpells(Res.readBytes(filename).decodeToString())
        }
        Globals.addSubclassSpellsPrepared(Res.readBytes("files/subclass.spellprep.json").decodeToString())

        Globals.addMonsters(Res.readBytes("files/monsters.json").decodeToString())
        Globals.addClassTemplates(Res.readBytes("files/classes.json").decodeToString())
        Globals.addWeaponTemplates(Res.readBytes("files/weapons.json").decodeToString())
        Globals.addArmorTemplates(Res.readBytes("files/armor.json").decodeToString())

        try { // it's ok if this file is missing ...
            Secrets.setProperties(Res.readBytes("files/secret.properties").decodeToString())
        } catch (e: Exception) {}

        dprFiles.init()
        try {
            val settings = dprFiles.getSettings()
            viewModel.setProximity (settings.proximity)

            fun getCombatant(name: String) = Loader.getParty(name) ?:
                Globals.getMonsterOrNull(name) ?: Loader.getEditableCharacter(name)
            viewModel.setCombatant (getCombatant(settings.combatantA), true)
            viewModel.setCombatant (getCombatant(settings.combatantB), false)
        }
        catch (e: Exception) {
            println("unable to load settings: $e")
        }
    }

    Scaffold(){
        innerPadding ->
            val uiState by viewModel.uiState.collectAsState()
            val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route

            // CombatResultScreen needs a bounded height (full-screen gestures, inset popup), so it is not wrapped in a vertical scroll
            val scrollModifier = if (currentRoute == ViewType.combatResult.name) Modifier else Modifier.verticalScroll(rememberScrollState())

        NavHost(
            navController = navController,
            startDestination = ViewType.teamA.name,   // the app opens on team A's CombatantScreen
            modifier = Modifier.fillMaxSize().then(scrollModifier).padding(innerPadding)
        ) {
            composable(route = ViewType.combatStart.name) {
                CombatStartScreen(viewModel, navController)
            }
            composable(route = ViewType.teamA.name) {
                // CharacterScreen(viewModel, navController)
                CombatantScreen(viewModel, navController, true)
            }
            composable(route = ViewType.teamB.name) {
                CombatantScreen(viewModel, navController, false)
            }
            composable(route = ViewType.money.name) {
                MoneyScreen(navController)
            }
            composable(route = ViewType.newCharacter.name) {
                NewCharacterScreen(viewModel, navController)
            }
            composable(route = ViewType.party.name) {
                PartyScreen(viewModel, navController)
            }
            composable(route = ViewType.plan.name) {
                PlanningScreen(viewModel, navController)
            }
            composable(route = ViewType.combatResult.name) {
                CombatResultScreen(viewModel, navController)
            }
        }
    }
}