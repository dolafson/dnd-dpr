package com.vikinghelmet.dnd.dpr.scenario.combat

import com.vikinghelmet.dnd.dpr.action.Combatant
import com.vikinghelmet.dnd.dpr.monsters.Monster
import com.vikinghelmet.dnd.dpr.scenario.combat.results.CombatActionResult
import dev.shivathapaa.logger.api.LoggerFactory
import kotlinx.serialization.Transient
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndIncrement

@OptIn(ExperimentalAtomicApi::class)
class Combat(val battleId: Int) {
    @Transient
    private val logger = LoggerFactory.get(Combat::class.simpleName ?: "")
    val teamA = mutableListOf<CombatantWithStatus>()
    val teamB = mutableListOf<CombatantWithStatus>()
    var initiativeList = listOf<CombatantWithStatus>()
    val actionResultList = mutableListOf<CombatActionResult>()
    var turnId = 0

    val initialState = mutableMapOf<CombatantWithStatus, CombatActionResult>() // used for debugging

    fun pad2(input: Int) = input.toString().padStart(2, '0')
    fun getAttrString() = mapOf("battleId" to pad2(battleId), "turnId" to pad2(turnId)).toString()
    fun logError(msg: () -> String) = logger.error { getAttrString() +": "+ msg() }
    fun logWarn(msg: () -> String)  = logger.warn  { getAttrString() +": "+ msg() }
    fun logInfo(msg: () -> String)  = logger.info  { getAttrString() +": "+ msg() }
    fun logDebug(msg: () -> String) = logger.debug { getAttrString() +": "+ msg() }

    fun getOpponents(combatant: CombatantWithStatus) = if (combatant.onTeamA) teamB else teamA
    fun getMyTeam(combatant: CombatantWithStatus) = if (combatant.onTeamA) teamA else teamB
    fun teamSummary(team: List<CombatantWithStatus>): String {
        return "${ team.sortedByDescending { it.initiative }.map { it.combatSummary() }.toList() }"
    }
    fun isRunning() =
        (teamA.any { it.isPositive() } && !teamB.all { it.isDead() }) ||
        (teamB.any { it.isPositive() } && !teamA.all { it.isDead() })

    constructor(battleId: Int, teamA: List<CombatantWithStatus>, teamB: List<CombatantWithStatus>)
        : this(battleId)
    {
        require(teamA.all { it.onTeamA } && teamB.none { it.onTeamA }) { "onTeamA does not match team assignment" }
        this.teamA.addAll(teamA)
        this.teamB.addAll(teamB)

        // when computing initiative order, a DM will often use a single roll for an entire group of monsters
        // we won't do that here - unique rolls are more realistic, and easier to implement
        initiativeList = (this.teamA + this.teamB).sortedByDescending { it.initiative }.toList()

        for (c in (this.teamA + this.teamB)) {
            initialState[c] = CombatActionResult(c)
        }
    }

    companion object {
        // convenience factory for callers that start from plain Combatants
        fun of(battleId: Int, teamA: List<Combatant>, teamB: List<Combatant>, flightSupported: Boolean = false) =
            Combat(battleId, toTeam(teamA, true, flightSupported), toTeam(teamB, false, flightSupported))

        fun toTeam(combatants: List<Combatant>, onTeamA: Boolean, flightSupported: Boolean = false): List<CombatantWithStatus> {
            val counter = getCounter(combatants)
            return combatants.map {
                CombatantWithStatus (it, getNewName(it, counter), onTeamA, flightSupported = flightSupported)
            }
        }

        private fun getCounter(team: List<Combatant>): AtomicInt? {
            return if (team.size > 1 && team.all { it == team.firstOrNull() }) AtomicInt(0) else null
        }

        private fun getNewName(combatant: Combatant, teamCounter: AtomicInt?): String {
            val tmp = if (combatant is Monster) {
                combatant.getName().replace(" ".toRegex(), "") // just eliminate whitespace
            }
            else {
                combatant.getName().replace(" .*".toRegex(), "") // PC: eliminate everything after+including first whitespace
            }
            // for a team of equals, append a letter suffix
            return if (teamCounter == null) tmp else "$tmp ${'A' + teamCounter.fetchAndIncrement()}"
        }
    }

    fun run(): Boolean {
        logInfo { "initiativeList = ${ initiativeList.associateBy { it.initiative }}" }

        while (isRunning()) {
            logInfo { "teamA: ${ teamSummary(teamA) }, teamB: ${ teamSummary(teamB) }" }

            for (combatant in initiativeList) {
                if (!isRunning()) {  break }
                fullTurn(combatant)
            }

            turnId++

            // check for any live opponents at the same location, and make small adjustments as needed
            val notDeadA = teamA.filter { it.isPositive() }
            val notDeadB = teamB.filter { it.isPositive() }

            while (notDeadA.any { it -> notDeadB.any { it2 -> it2.location == it.location }}) {
                notDeadA.filter { it -> notDeadB.any { it2 -> it2.location == it.location }}.forEach {
                    logError { "combatant in same space as opponents; jitter: $it" }
                    it.location.jitter()
                }
            }

            // don't let combat run forever
            val runningTooLong = turnId > 100
            if (runningTooLong) {
                logWarn {"running too long, teamA = ${ teamSummary(teamA)}" }
                logWarn {"running too long, teamB = ${ teamSummary(teamB)}" }
                return false
            }
        }

        val winningTeam = if (!teamB.any { it.isPositive() }) teamA else teamB
        logWarn { "winningTeam = $winningTeam" }
        return winningTeam == teamA
    }

    fun fullTurn(combatant: CombatantWithStatus)
    {
        // remember the attacker's conditions as they start the turn (before start-of-turn saves), for display
        val startCondition = combatant.getConditionString()
        val startLocation = combatant.location.copy()
        val firstIndex = actionResultList.size

        // everyone's HP as the turn starts; each result's targetHP is the target's HP after that result, so walking
        // the turn's results in order gives the HP before each one (HP only changes via results within a turn)
        val everyone = teamA + teamB
        val hp = everyone.map { it.currentHP }.toMutableList()

        takeFullTurn(combatant)

        for (i in firstIndex until actionResultList.size) {
            val result = actionResultList[i]
            if (result.attacker == combatant) {
                result.attackerStartCondition = startCondition
                result.attackerStartLocation = startLocation
            }
            val index = everyone.indexOfFirst { it === result.target }
            if (index >= 0) {
                result.targetHPBefore = hp[index]
                hp[index] = result.targetHP
            }
        }
    }

    private fun takeFullTurn(combatant: CombatantWithStatus)
    {
        if (combatant.isDead()) {
            logDebug { "combatant=$combatant, is dead" }
            return
        }

        if (combatant.isDying()) {
            actionResultList.add(combatant.deathSave(turnId))
            logInfo { "combatant=$combatant, after death saving throw, save list: ${combatant.deathSavingThrows}, currentHP: ${combatant.currentHP}" }
            return
        }

        combatant.checkForSaveAtStartOfTurn(turnId)

        if (!combatant.canTakeAction()) {
            val reason = if (combatant.currentHP == 0) "zeroHP" else
                combatant.toList().filter { it.unableToAct }.toList().toString()
            actionResultList.add(CombatActionResult(combatant, combatant, turnId, 0, 0, "unable to act: reason=$reason"))
        }
        else  {
            val savingThrow = combatant.checkForSaveByTakingAction()
            if (savingThrow.first) {
                actionResultList.add (CombatActionResult(combatant, combatant, turnId, 0, 0, "saving throw action, result = ${savingThrow.second}"))
            }
            else {
                actionResultList.addAll (when (combatant.getActionGoal(this)) {
                    ActionGoal.Heal   -> HealingAction (this, combatant).takeAction()
                    ActionGoal.Attack -> AttackAction (this, combatant).takeAction()
                } )
            }
        }

        combatant.checkForSaveAtEndOfTurn()
    }
}
