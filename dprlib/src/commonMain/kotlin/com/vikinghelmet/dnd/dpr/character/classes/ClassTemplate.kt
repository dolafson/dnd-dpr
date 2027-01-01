@file:OptIn(ExperimentalSerializationApi::class)

package com.vikinghelmet.dnd.dpr.character.classes

import com.vikinghelmet.dnd.dpr.character.CharacterData
import com.vikinghelmet.dnd.dpr.character.PlayerCharacter
import com.vikinghelmet.dnd.dpr.character.actions.Actions
import com.vikinghelmet.dnd.dpr.character.inventory.PCInventoryItem
import com.vikinghelmet.dnd.dpr.character.modifiers.Modifiers
import com.vikinghelmet.dnd.dpr.character.race.Race
import com.vikinghelmet.dnd.dpr.character.spells.SpellGroup
import com.vikinghelmet.dnd.dpr.character.stats.AbilityType
import com.vikinghelmet.dnd.dpr.character.stats.Stat
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

/**
 * Minimal class data for creating a new character without D&D Beyond (shared/resources/classes.json,
 * built by bin/class-templates.py): the parts of a class definition that PlayerCharacter uses, plus the hit die.
 * Subclasses are not included yet.
 */
@JsonIgnoreUnknownKeys
@Serializable
data class ClassTemplate(
    val id: Int,
    val name: String,
    val rules: String,                      // "2024" or "2014": which D&D Beyond class definition it came from
    val hitDice: Int,
    val spellCastingAbilityId: Int? = null,
    val spellRules: SpellRules? = null,
    val classFeatures: List<ClassFeatureDetails> = emptyList(),
) {
    fun toDefinition() = ClassTopDefinition(id, name, spellCastingAbilityId, spellRules, classFeatures.toMutableList())

    /** base HP without CON, as D&D Beyond computes it: max hit die at level 1, then the fixed average per level */
    fun baseHitPoints(level: Int) = hitDice + (level - 1) * (hitDice / 2 + 1)

    /**
     * A new level-[level] character of this class: no subclass, species traits, feats, equipment or spells.
     * @param abilityScores score per ability (Strength..Charisma); missing ones default to 10
     * @param equipment inventory (weapons, armor), e.g. from WeaponTemplate / ArmorTemplate.toInventoryItem
     */
    fun newCharacter(id: Int, name: String, level: Int, species: String,
                     abilityScores: Map<AbilityType, Int>, equipment: List<PCInventoryItem> = emptyList()): PlayerCharacter {
        val stats = AbilityType.entries.filter { it != AbilityType.ALL }
            .map { Stat(id = it.ordinal, value = abilityScores[it] ?: 10) }

        val data = CharacterData(
            username = "",
            id = id,
            baseHitPoints = baseHitPoints(level),
            name = name,
            classes = listOf(CharacterClass(definition = toDefinition(), level = level)),
            inventory = ArrayList(equipment),
            modifiers = Modifiers(race = emptyList(), feat = emptyList(), classMod = emptyList()),
            actions = Actions(race = emptyList(), feat = emptyList(), classActions = emptyList()),
            stats = stats,
            feats = arrayListOf(),
            race = Race(baseRaceName = species, fullName = species, racialTraits = emptyList()),
            spells = SpellGroup(classSpells = emptyList(), raceSpells = emptyList(), featSpells = emptyList()),
        )
        return PlayerCharacter(data, id)
    }
}
