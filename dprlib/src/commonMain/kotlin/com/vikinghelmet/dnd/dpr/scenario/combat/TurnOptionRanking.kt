package com.vikinghelmet.dnd.dpr.scenario.combat

import com.vikinghelmet.dnd.dpr.action.Turn
import com.vikinghelmet.dnd.dpr.action.Weapon
import com.vikinghelmet.dnd.dpr.scenario.TargetEffect
import com.vikinghelmet.dnd.dpr.spells.Spell
import com.vikinghelmet.dnd.dpr.util.AttackAdvantage

enum class TurnOptionRanking {
    // lowest to highest

    DoNothing,

    Cantrip,

    WeaponSimple,

    WeaponWithBonusActionSpell,
    WeaponWithBonusActionSpellAOE,            // Hail of Thorns, Ice Knife
    WeaponWithBonusActionSpellRecurring,      // Hunters Mark

    WeaponWithBonusActionHide,      // Rogue, Goblin

    SpellSimple,

    // context matters ...
    // Spells with High Damage are preferred over Recurring damage, if we are fighting one big bad versus a horde of minions
    SpellWithDamage,                //

    SpellThatGivesAdvantage,        // Bless, Bane

    SpellWithRecurringDamage,       //
    SpellWithIncapcitate,           // Hold Person

    // context matters ...
    // AOE spells are preferred over non-AOE, if number of targets is greater than one
    SpellWithRecurringDamageAOE,    // Conjure Animals
    SpellWithDamageAOE,             // Fireball
    SpellWithIncapcitateAOE,        // Sleep

    SpellWithDeathPrevention,       // Spare the Dying - if team member has negative HP, stabilizes to 0 HP
    SpellWithRestoreHP,             // Cure Wounds - if team member has low HP, increases it; may also prevent death
    SpellWithRestoreHPAOE,          //
    ;

    fun isWeapon(): Boolean {
        return when (this) {
            WeaponSimple,
            WeaponWithBonusActionSpell,
            WeaponWithBonusActionSpellAOE,            // Hail of Thorns, Ice Knife
            WeaponWithBonusActionSpellRecurring,      // Hunters Mark

            WeaponWithBonusActionHide ->  true

            else -> false
        }
    }

    fun isSpell(): Boolean = (this != DoNothing) && !isWeapon()

    /**
     * Primary sort key when choosing an attack. Cantrips and basic weapon turns (with or without a
     * single-target bonus action spell) share one group, so they are compared by expected damage,
     * e.g. Eldritch Blast vs a pair of thrown daggers. All other rankings keep their relative order.
     */
    fun attackSortGroup(): Int = when (this) {
        Cantrip, WeaponSimple -> WeaponWithBonusActionSpell.ordinal
        else -> ordinal
    }


    companion object {

        private fun fromTurnWithWeapon(turn: Turn): TurnOptionRanking {
            return fromBonusActionSpell(turn) ?: WeaponSimple   // TODO: WeaponWithBonusActionHide,      // Rogue, Goblin
        }

        // weapon or cantrip turn with a bonus action spell: ranked by the kind of bonus action spell
        private fun fromBonusActionSpell(turn: Turn): TurnOptionRanking? {
            val bonusActionSpell = turn.attacks.firstOrNull { it.action is Spell && it.isBonusAction == true }
            if (bonusActionSpell != null) {
                val spell = bonusActionSpell.action as Spell
                if (spell.isRecurring()) {
                    return WeaponWithBonusActionSpellRecurring
                } else if (spell.isAOE()) {
                    return WeaponWithBonusActionSpellAOE
                } else {
                    return WeaponWithBonusActionSpell
                }
            }

            return null
        }

        private fun fromTurnWithSpell(turn: Turn): TurnOptionRanking {
            // rank by the main action's spell; a cantrip with a bonus action spell (Hex + Eldritch Blast) is ranked
            // like a weapon attack with that bonus action spell (Hex + Dagger), so the two are compared by damage
            val mainSpell = turn.attacks.firstOrNull { it.action is Spell && it.isBonusAction != true }?.action as Spell?
            if (mainSpell != null && mainSpell.isCantrip()) {
                fromBonusActionSpell(turn)?.let { return it }
            }
            val spell = mainSpell ?: turn.getSpell()!!

            // special case spell
            if (spell.name.equals("Spare the Dying")) {
                return SpellWithDeathPrevention
            }

            // worst spell
            if (spell.isCantrip()) {
                return Cantrip
            }

            if (spell.isHealing()) {
                return if (spell.isAOE()) SpellWithRestoreHPAOE else SpellWithRestoreHP
            }

            val targetEffect = TargetEffect(0, spell)
            if (targetEffect.attacksAgainstMe == AttackAdvantage.advantage ||
                targetEffect.attackPenalty.isNotEmpty() || targetEffect.attackBonus.isNotEmpty()) // not really advantage, but close enough
            {
                return SpellThatGivesAdvantage
            }

            if (targetEffect.unableToAct) {
                return if (spell.isAOE()) SpellWithIncapcitateAOE else SpellWithIncapcitate
            }

            if (! spell.incursDamage()) {
                return SpellSimple
            }

            if (spell.isRecurring()) {
                return if (spell.isAOE()) SpellWithRecurringDamageAOE else SpellWithRecurringDamage
            }

            return if (spell.isAOE()) SpellWithDamageAOE else SpellWithDamage
        }

        fun fromTurn(turn: Turn): TurnOptionRanking {
            if (turn.attacks.isEmpty()) {
                return DoNothing
            }

            if (turn.attacks.any { it.action is Weapon }) {
                return fromTurnWithWeapon(turn)
            }

            return fromTurnWithSpell(turn)
        }
    }
}