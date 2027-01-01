package com.vikinghelmet.dnd.dpr

import com.vikinghelmet.dnd.dpr.character.PlayerCharacter
import com.vikinghelmet.dnd.dpr.character.classes.ClassName
import com.vikinghelmet.dnd.dpr.character.stats.AbilityType
import com.vikinghelmet.dnd.dpr.util.Globals
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ClassTemplateTest {
    init { TestUtil.dependency() }

    private fun scoresOf(pc: PlayerCharacter) =
        AbilityType.entries.filter { it != AbilityType.ALL }.associateWith { pc.getAbilityScore(it) }

    @Test
    fun allClassesHaveTemplates() {
        assertEquals(ClassName.entries.map { it.name }, Globals.classTemplates.map { it.name })
    }

    /** a character built from a template matches the D&D Beyond character it came from, at the same level and scores */
    @Test
    fun matchesSourceCharacters() {
        // (cleric: party2, since party3/kael.json kept its level 2 base HP after levelling to 3)
        for (file in listOf("party3/oleg.json", "party2/kael.json", "party3/rhogar.json",
                            "party3/leif.json", "party3/lars.json", "party3/eldir.json")) {
            val source = TestUtil.getCharacter(file)
            val template = assertNotNull(Globals.getClassTemplate(source.getClassName()))
            val built = template.newCharacter(-1, "new", source.getLevel(), "Human", scoresOf(source))

            val label = "$file (${source.getClassName()} L${source.getLevel()})"
            assertEquals(source.getHP(), built.getHP(), "HP: $label")
            assertEquals(source.getProficiencyBonus(), built.getProficiencyBonus(), "PB: $label")
            assertEquals(source.getSpellAbilityType(), built.getSpellAbilityType(), "spell ability: $label")
            // classes without a spellcasting ability have no spell slots in the templates (D&D Beyond gives them
            // the one-third-caster table, for Eldritch Knight / Arcane Trickster); casters must match the source
            if (source.getSpellAbilityType() != null)
                assertEquals(source.getSpellSlots(), built.getSpellSlots(), "spell slots: $label")
            else
                assertEquals(0, built.getSpellSlots().sum(), "spell slots: $label")
            // a source with a subclass lists the subclass's features too, so the template's must be a subset
            val missing = built.getClassFeatureNames().toSet() - source.getClassFeatureNames().toSet()
            assertTrue(missing.isEmpty(), "features not in source: $missing, $label")
            assertEquals(source.getLevelsForAbilityIncrease().sorted(), built.getLevelsForAbilityIncrease().sorted(), "ASI levels: $label")
            assertEquals(source.getExtraAttacks(), built.getExtraAttacks(), "extra attacks: $label")
        }
    }

    /** every class can be built at every level without errors, with sensible derived values */
    @Test
    fun buildsEveryClassAndLevel() {
        for (template in Globals.classTemplates) for (level in 1..20) {
            val pc = template.newCharacter(-1, "new", level, "Human", mapOf(AbilityType.Constitution to 14))
            val label = "${template.name} L$level"
            assertEquals(level, pc.getLevel(), label)
            assertEquals(template.baseHitPoints(level) + 2 * level, pc.getHP(), "HP: $label")
            assertEquals(2 + (level - 1) / 4, pc.getProficiencyBonus(), "PB: $label")
            val casters = listOf("Bard", "Cleric", "Druid", "Paladin", "Ranger", "Sorcerer", "Warlock", "Wizard")
            assertEquals(template.name in casters, pc.getSpellAbilityType() != null, "caster: $label")
            if (template.name in listOf("Bard", "Cleric", "Druid", "Sorcerer", "Wizard", "Warlock"))
                assertTrue(pc.getSpellSlots().sum() > 0, "spell slots: $label")
            if (template.name in listOf("Barbarian", "Fighter", "Monk", "Rogue"))
                assertEquals(0, pc.getSpellSlots().sum(), "no spell slots: $label")
        }
    }

    /** a new character survives the app's save/load path: baseline JSON + EditableFields -> EditablePlayerCharacter */
    @Test
    fun saveAndReload() {
        val scores = mapOf(AbilityType.Strength to 8, AbilityType.Dexterity to 16, AbilityType.Constitution to 14,
                           AbilityType.Intelligence to 10, AbilityType.Wisdom to 12, AbilityType.Charisma to 17)
        for (template in Globals.classTemplates) {
            val pc = template.newCharacter(-12345, "New ${template.name}", 5, "Elf", scores)
            val reloaded: PlayerCharacter = kotlinx.serialization.json.Json.decodeFromString(kotlinx.serialization.json.Json.encodeToString(pc))
            val editable = com.vikinghelmet.dnd.dpr.editable.EditablePlayerCharacter(
                reloaded, com.vikinghelmet.dnd.dpr.editable.EditableFields(reloaded))
            val label = template.name
            assertEquals("New ${template.name}", editable.getName(), label)
            assertEquals(5, editable.getLevel(), label)
            assertEquals(pc.getHP(), editable.getHP(), label)
            assertEquals(pc.getSpellSlots(), editable.getSpellSlots(), label)
            assertEquals(17, editable.getAbilityScore(AbilityType.Charisma), label)
            assertEquals("-12345", editable.editableFields.remoteId, label)
            editable.getActionsAvailable()   // what CharacterView and combat use; must not throw
        }
    }

    @Test
    fun cantrips() {
        fun pc(cls: String) = Globals.getClassTemplate(cls)!!.newCharacter(-1, "new", 1, "Human", emptyMap())
        assertEquals(3, pc("Wizard").getCantripsGainedAtCharacterLevel(1))
        assertEquals(0, pc("Wizard").getCantripsGainedAtCharacterLevel(2))
        assertEquals(1, pc("Wizard").getCantripsGainedAtCharacterLevel(4))
        assertEquals(4, pc("Sorcerer").getCantripsGainedAtCharacterLevel(1))
        assertEquals(0, pc("Fighter").getCantripsGainedAtCharacterLevel(1))
        assertEquals(0, pc("Paladin").getCantripsGainedAtCharacterLevel(1))

        // planned cantrips become prepared spells, and show in the cantrip (level 0) group of spell selections
        val wizard = com.vikinghelmet.dnd.dpr.editable.EditablePlayerCharacter(pc("Wizard"),
            com.vikinghelmet.dnd.dpr.editable.EditableFields(pc("Wizard")))
        assertEquals(listOf("", "", ""), wizard.editableFields.plan["1"]!!.spells.take(3))   // 3 blank cantrip slots
        wizard.editableFields.plan["1"]!!.spells = listOf("Fire Bolt", "Light", "")
        assertTrue(wizard.getPreparedSpells().any { it.name == "Fire Bolt" })
        assertEquals(listOf("Fire Bolt", "Light"), wizard.getSpellSelectionsBySpellLevel(1)[0]!!.map { it.name })
    }

    /** a D&D Beyond character's existing cantrips fill its planned cantrip slots */
    @Test
    fun cantripsFromSourceCharacter() {
        val source = TestUtil.getCharacter("party3/eldir.json")
        val fields = com.vikinghelmet.dnd.dpr.editable.EditableFields(source)
        val sheetCantrips = source.getPreparedSpells().filter { it.properties.Level == 0 && !it.alwaysPrepared }.map { it.name }
        val plannedCantrips = (1..source.getLevel()).flatMap { fields.plan["$it"]!!.spells }
            .filter { it.isNotEmpty() && Globals.getSpell(it, source.is2014()).properties.Level == 0 }
        println("eldir (${source.getClassName()} L${source.getLevel()}): sheet=$sheetCantrips planned=$plannedCantrips")
        assertTrue(plannedCantrips.isNotEmpty())
        assertTrue(sheetCantrips.containsAll(plannedCantrips))
    }

    @Test
    fun extraAttacks() {
        fun attacks(cls: String, level: Int) =
            Globals.getClassTemplate(cls)!!.newCharacter(-1, "new", level, "Human", emptyMap()).getExtraAttacks()
        assertEquals(0, attacks("Fighter", 4))
        assertEquals(1, attacks("Fighter", 5))
        assertEquals(1, attacks("Ranger", 5))
        assertEquals(1, attacks("Monk", 5))
        assertEquals(0, attacks("Wizard", 20))
    }
}
