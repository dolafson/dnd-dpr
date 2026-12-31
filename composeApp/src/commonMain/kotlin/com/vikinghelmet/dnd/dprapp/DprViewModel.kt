/*
 * Copyright (C) 2023 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.vikinghelmet.dnd.dprapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vikinghelmet.dnd.dpr.action.Combatant
import com.vikinghelmet.dnd.dpr.action.CombatantMenuItem
import com.vikinghelmet.dnd.dpr.editable.EditablePlayerCharacter
import com.vikinghelmet.dnd.dpr.scenario.combat.Combat
import com.vikinghelmet.dnd.dpr.scenario.combat.CombatCollection
import com.vikinghelmet.dnd.dpr.scenario.onesided.ScenarioResult
import com.vikinghelmet.dnd.dpr.util.NumericRange
import com.vikinghelmet.dnd.dprapp.data.DprUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

class DprViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(DprUiState())
    val uiState: StateFlow<DprUiState> = _uiState.asStateFlow()

    // hand-offs between CombatantScreen and PartyScreen (read once by the screen being opened / returned to)
    var partyToShow: String? = null                       // CombatantScreen -> PartyScreen: party to select
    var combatantToShow: CombatantMenuItem? = null        // PartyScreen -> CombatantScreen: character to select

    fun getProximity(): Int = _uiState.value.proximity
    fun getNumberOfTurns(): NumericRange = _uiState.value.numberOfTurns

    fun getCurrentCharacter(): EditablePlayerCharacter? = _uiState.value.currentCharacter
    fun getCharacterLevel(): NumericRange = _uiState.value.characterLevel
    fun getScenarioResultList(): List<ScenarioResult>? = _uiState.value.scenarioResultList

    fun getCombatant(onTeamA: Boolean): CombatantMenuItem? {
        return if (onTeamA) _uiState.value.combatantA else _uiState.value.combatantB
    }

    fun getCombatList() = _uiState.value.combatList

    // ------------------------------------------
    fun isReadyForAttack(): Boolean {
        return _uiState.value.combatantA != null && _uiState.value.combatantB != null
    }
    fun isReadyForScenarioBuilder(): Boolean {
        return _uiState.value.combatantA != null && _uiState.value.combatantB != null &&
                _uiState.value.combatantA is Combatant && _uiState.value.combatantB is Combatant
    }

    fun isReadyForExport(): Boolean {
        return (getScenarioResultList() != null && getScenarioResultList()!!.isNotEmpty()) ||
                (getCombatList() != null && getCombatList()!!.isNotEmpty())
    }

    fun setCurrentCharacter(currentCharacter: EditablePlayerCharacter?) {
        _uiState.update { currentState ->
            currentState.copy(currentCharacter = currentCharacter)
        }
    }

    fun setCombatant(combatant: CombatantMenuItem?, onTeamA: Boolean) {
        _uiState.update { currentState ->
            if (onTeamA) {
                currentState.copy(combatantA = combatant)
            }
            else {
                currentState.copy(combatantB = combatant)
            }
        }
    }

    fun setScenarioResultList(scenarioResultList: List<ScenarioResult>) {
        _uiState.update { currentState ->
            currentState.copy(scenarioResultList = scenarioResultList)
        }
    }

    fun setCombatList(combatList: List<Combat>) {
        _uiState.update { currentState ->
            // clearing the list (e.g. for a scenario run) also clears the previous combat summary
            if (combatList.isEmpty()) currentState.copy(combatList = combatList, combatSummary = "")
            else currentState.copy(combatList = combatList)
        }
    }

    fun isCombatRunning() = _uiState.value.combatRunning

    /**
     * Run the combat simulations in the view model's scope, so they keep running after navigating to CombatResultScreen.
     * combatList grows (in completion order) as each battle finishes; onFirstBattle is called after the first one.
     */
    fun runCombatLoop(loop: CombatCollection, numSimulations: Int, onFirstBattle: () -> Unit) {
        if (isCombatRunning()) return
        _uiState.update {
            it.copy(combatList = emptyList(), combatRunning = true, combatProgress = 0f,
                    combatTotal = numSimulations, combatSummary = "")
        }

        viewModelScope.launch {
            val channel = Channel<Combat>(capacity = numSimulations)

            // diagnostics: log start/end of each battle with elapsed time and thread name
            val loopStart = TimeSource.Monotonic.markNow()
            fun stamp() = "t=+${loopStart.elapsedNow().inWholeMilliseconds}ms thread=${currentThreadName()}"

            // cap concurrent battles at (cores - 1), leaving a core for the UI; without a cap, Kotlin/Native (iOS)
            // runs all battles at once on separate threads, so none finishes until near the end
            val parallelism = (availableCores() - 1).coerceAtLeast(1)
            println("combat loop: cores=${availableCores()}, concurrent battles=$parallelism")

            // run the simulations on the Default dispatcher, at most `parallelism` at a time
            launch(Dispatchers.Default.limitedParallelism(parallelism)) {
                repeat(numSimulations) { sim ->
                    launch {
                        println("combat sim $sim start: ${stamp()}")
                        val combat = loop.runOnce()
                        println("combat sim $sim end:   ${stamp()} battleId=${combat.battleId} turns=${combat.actionResultList.maxOfOrNull { it.turnId } ?: 0}")
                        channel.send(combat)
                    }
                }
            }

            // receive results one at a time (on the main thread), publishing each as it completes
            val combatList = mutableListOf<Combat>()
            repeat(numSimulations) {
                combatList.add(channel.receive())
                _uiState.update {
                    it.copy(combatList = combatList.toList(),
                            combatProgress = combatList.size.toFloat() / numSimulations.toFloat())
                }
                if (combatList.size == 1) onFirstBattle()
            }
            channel.close()

            val summary = loop.getTeamADeathPercentages() +
                    "\n\nDuration = ${loopStart.elapsedNow().inWholeSeconds} secs"
            _uiState.update { it.copy(combatRunning = false, combatSummary = summary) }
        }
    }

    /**
     * Set the proximity and TODO: move scenario calculation here?
     */
    fun setProximity(proximity: Int) {
        _uiState.update { currentState ->
            currentState.copy(
                proximity = proximity,
                // price = calculatePrice(quantity = numberCupcakes)
            )
        }
    }

    fun reset() {
        _uiState.value = DprUiState()
    }
}
