package com.vikinghelmet.dnd.dprapp.data

import kotlin.random.Random
import com.vikinghelmet.dnd.dpr.util.Globals
import com.vikinghelmet.dnd.dpr.character.stats.AbilityType
import com.vikinghelmet.dnd.dpr.character.PlayerCharacter
import com.vikinghelmet.dnd.dpr.editable.EditableFields
import com.vikinghelmet.dnd.dpr.editable.EditablePlayerCharacter
import com.vikinghelmet.dnd.dpr.util.CharacterAPI
import com.vikinghelmet.dnd.dpr.util.CharacterAPI.logger
import com.vikinghelmet.dnd.dpr.util.Party
import com.vikinghelmet.dnd.dprapp.ui.screens.dprFiles
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

object Loader {

    fun getParty(name: String): Party? {
        return dprFiles.getParty(name)
    }

    fun getEditableCharacter(name: String): EditablePlayerCharacter? {
        return dprFiles.getEditableCharacter(name)
    }

    fun getRemoteJson(urlOrId: String): String? {
        if (urlOrId.startsWith("/")) {   // read from file; this option is only feasible with jvmMain ...
            return dprFiles.read(urlOrId, false)
        }

        val url = CharacterAPI.getCharacterApiURL(urlOrId) ?: return null
        logger.info { "getRemoteJson, url: $url" }
        var json: String? = null
        runBlocking {
            json = CharacterAPI.getRequest(url)
        }
        return json
    }

    /**
     * Create and save a new character from a class template (no D&D Beyond data): the baseline character is saved
     * under a new negative id (D&D Beyond ids are positive), plus its editable fields, like a downloaded character.
     */
    fun createCharacter(name: String, className: String, level: Int, species: String,
                        abilityScores: Map<AbilityType, Int>,
                        weapons: List<String> = emptyList(), armor: List<String> = emptyList()): EditablePlayerCharacter? {
        val template = Globals.getClassTemplate(className) ?: return null
        var id: Int
        do { id = -Random.nextInt(1, Int.MAX_VALUE) } while (dprFiles.getCharacter(id.toString()) != null)

        // equipment (all equipped), from weapons.json / armor.json; item ids just need to be unique in the character
        val equipment = weapons.mapNotNull { Globals.getWeaponTemplate(it) }.mapIndexed { i, w -> w.toInventoryItem(i + 1) } +
                        armor.mapNotNull { Globals.getArmorTemplate(it) }.mapIndexed { i, a -> a.toInventoryItem(weapons.size + i + 1) }

        val baseline = template.newCharacter(id, name, level, species, abilityScores, equipment)
        val result = EditablePlayerCharacter(baseline, EditableFields(baseline))
        dprFiles.saveCharacter(Json.Default.encodeToString(baseline), id.toString())
        dprFiles.saveEditableCharacter(result.editableFields)
        logger.info { "created character $name ($className $level, $species), id=$id" }
        return result
    }

    fun addEditableCharacter(origin: String, json: String): EditablePlayerCharacter?
    {
        val baseline: PlayerCharacter
        try {
            baseline = Json.Default.decodeFromString(json) ?: return null
        }
        catch (e: Exception) {
            logger.error(e) { "Error parsing JSON, origin $origin" }
            return null
        }
        val result = EditablePlayerCharacter(baseline, EditableFields(baseline))

        // save raw json (large), so we have local access to ALL remote data, even if we don't know what to do with it yet
        dprFiles.saveCharacter(json, baseline.characterData.id.toString())

        // also save the (smaller) editable version, this drives the menu display
        dprFiles.saveEditableCharacter(result.editableFields)
        return result
    }
}