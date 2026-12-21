package com.vikinghelmet.dnd.dpr.action

import com.vikinghelmet.dnd.dpr.action.enums.DamageType
import com.vikinghelmet.dnd.dpr.character.actions.ActionAdded
import com.vikinghelmet.dnd.dpr.character.actions.ActionModifier
import com.vikinghelmet.dnd.dpr.character.feats.Feat
import com.vikinghelmet.dnd.dpr.character.race.RacialTrait
import com.vikinghelmet.dnd.dpr.character.spells.PreparedSpell
import com.vikinghelmet.dnd.dpr.character.stats.AbilityType
import com.vikinghelmet.dnd.dpr.scenario.ActionsAvailable
import com.vikinghelmet.dnd.dpr.util.Condition
import com.vikinghelmet.dnd.dpr.util.Movement

interface Combatant : CombatantMenuItem {
    fun is2014(): Boolean
    fun getAC(): Int
    fun getHP(): Int
    fun getInitiativeBonus(): Int
    fun isFeatEnabled(requested : Feat): Boolean
    fun isRacialTraitEnabled(requested : RacialTrait): Boolean
    fun isEvasive(): Boolean
    fun getSpeed(movement: Movement): Int

    fun getDamageImmunities(): List<DamageType>
    fun getDamageResistances(): List<DamageType>
    fun getDamageVulnerabilities(): List<DamageType>

    fun getConditionImmunities(): List<Condition>

    fun getAbilityScore(abilityType: AbilityType): Int
    fun getAbilityModifier(abilityType: AbilityType): Int

    fun getWeaponList(): List<Weapon>

    fun getSpellBonusToHit(): Int
    fun getSpellSaveDC(): Int

    fun getPreparedBonusActionSpells(targetProximity: Int): List<PreparedSpell>
    fun getSpellSlots(): List<Int>

    fun getActionsAvailable(): ActionsAvailable

    fun getActionModifiersAvailable(): List<ActionModifier>

    fun getAbilityScoreMap(): Map<AbilityType,Int>

    fun getActionList(): List<ActionAdded>
}