package com.vikinghelmet.dnd.dpr.util

import com.vikinghelmet.dnd.dpr.character.PlayerCharacter
import com.vikinghelmet.dnd.dpr.editable.EditableFields
import com.vikinghelmet.dnd.dpr.editable.EditablePlayerCharacter
import com.vikinghelmet.dnd.dpr.scenario.combat.location.logger
import kotlinx.io.*
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.serialization.json.Json

const val settingsPath = ".dpr/settings.json"

const val partyDir = ".dpr/party"
const val characterBaselineDir = ".dpr/character/baseline"
const val characterEditableDir = ".dpr/character/editable"
const val exportDir = ".dpr/export"


class DprFiles(val appDataDir: String)
{
    fun init() {
        SystemFileSystem.createDirectories(Path(appDataDir + "/" + characterBaselineDir))
        SystemFileSystem.createDirectories(Path(appDataDir + "/" + characterEditableDir))
        SystemFileSystem.createDirectories(Path(appDataDir + "/" + exportDir))
        SystemFileSystem.createDirectories(Path(appDataDir + "/" + partyDir))
    }

    fun deleteAll() {
        for (file in list(characterBaselineDir) + list(characterEditableDir)) {
            SystemFileSystem.delete(Path(file))
        }
        saveSettings(DprSettings())
    }

    fun getSettings(): DprSettings {
        val settings: DprSettings = Json.Default.decodeFromString(read(settingsPath) ?: "{}")
        println("settings: $settings")
        return settings
    }

    fun saveSettings(settings: DprSettings) {
        val settingsString = Json.Default.encodeToString(settings)
        write(settingsString, settingsPath)
    }

    fun saveParty(party: Party) {
        write(Json.Default.encodeToString(party), partyDir +"/"+party.toString())
    }

    fun saveCharacter(json: String, characterId: String) {
        write(json, characterBaselineDir +"/"+characterId)
    }

    fun saveEditableCharacter(editableFields: EditableFields) {
        write(Json.Default.encodeToString(editableFields), characterEditableDir +"/"+editableFields.name)
    }

    fun saveAttackCSV(csv: String) {
        write(csv, exportDir +"/attack.csv")
    }

    fun readAttackCSV(): String? {
        return read(exportDir +"/attack.csv")
    }

    fun getAttackCSVLocalUrl(): String {
        return "file://$appDataDir/${exportDir}/attack.csv"
    }
    fun deleteParty(name: String) {
        delete(partyDir +"/"+name)
    }

    fun deleteEditableCharacter(name: String) {
        delete(characterEditableDir +"/"+name)
    }

    fun getEditableFields(name: String): EditableFields? {
        if (name.isEmpty()) return null
        val json = read(characterEditableDir +"/" + name) ?: return null
        return Json.Default.decodeFromString(json)
    }

    fun getEditableCharacter(name: String): EditablePlayerCharacter? {
        //println("getEditableCharacter, settings name = $name")
        val editableFields = getEditableFields(name) ?: return null
        //println("getEditableCharacter, editableFields = $editableFields")
        if (editableFields.remoteId.isEmpty()) {
            println("getEditableCharacter, remoteId=0")
            return null
        }
        val baseline = getCharacter(editableFields.remoteId) ?: return null
        //println("getEditableCharacter, baseline = $baseline")

        val result = EditablePlayerCharacter(baseline, editableFields)
        if (baseline.getAlwaysPreparedSpells().isEmpty() && result.getAlwaysPreparedSpells().isNotEmpty()) {
            baseline.alwaysPrepared = result.getAlwaysPreparedSpells()
        }

        //println("on file load, always prepared: baseline = ${ baseline.getAlwaysPreparedSpells() }, editable = ${ result.getAlwaysPreparedSpells() }")
        return result
    }

    fun getCharacter(characterId: String): PlayerCharacter? {
        val json = read(characterBaselineDir +"/" + characterId)
        return if (json !=null) Json.Default.decodeFromString(json) else null
    }

    fun getParty(name: String): Party? {
        val json = read(partyDir +"/" + name) ?: return null
        val party: Party? = Json.Default.decodeFromString(json)
        if (party != null) {
            for (local in party.localList) {
                val character = getEditableCharacter(local)
                if (character == null) {
                    logger.error { "Party member not found: $local" }
                }
                else {
                    party.characterList.add(character)
                }
            }
        }
        return party
    }

    fun getPartyList(): List<Party> {
        return list(partyDir).map { p -> p.substringAfterLast('/') }.mapNotNull { getParty(it) }.toList()
    }

    fun getEditableCharacterNameList(): List<String> {
        return list(characterEditableDir).map { p -> p.substringAfterLast('/') }
    }

    fun getEditableCharacterList(): List<EditablePlayerCharacter> {
        return getEditableCharacterNameList().mapNotNull { getEditableCharacter(it) }.toList()
    }

    fun list(subdir: String): List<String> {
        val pathList = SystemFileSystem.list(Path(appDataDir + "/" + subdir))
        return pathList.map { p -> p.toString() }
    }

    fun write(data: String, filename: String) {
        try {
            SystemFileSystem.sink(Path(appDataDir + "/" + filename)).buffered().use { sink: Sink ->
                sink.writeString(data)
                sink.flush()
            }
            println("Data written to $filename")
        } catch (e: Exception) {
            println("Error writing file: $e")
        }
    }

    fun read(filename: String, prependAppDataDir: Boolean = true): String? {
        try {
            val path = if (prependAppDataDir) Path(appDataDir + "/" + filename) else Path(filename)

            SystemFileSystem.source(path).buffered().use { source: Source ->
                val content = source.readString()
                return content
            }
        } catch (e: Exception) {
            e.printStackTrace()
            println("Error reading file: $e")
            return null
            //return "{}" // TODO: better default ?
        }
    }

    fun delete(filename: String) {
        try {
            SystemFileSystem.delete(Path(appDataDir + "/" + filename))
        } catch (e: Exception) {
            e.printStackTrace()
            println("Error deleting file: $e")
        }
    }

}