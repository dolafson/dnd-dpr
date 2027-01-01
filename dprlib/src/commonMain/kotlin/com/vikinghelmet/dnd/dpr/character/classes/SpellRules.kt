package com.vikinghelmet.dnd.dpr.character.classes

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

@JsonIgnoreUnknownKeys
@Serializable
class SpellRules {
    val levelPreparedSpellMaxes: ArrayList<Int?> = ArrayList()
    val levelSpellKnownMaxes: ArrayList<Int> = ArrayList()
    val levelCantripsKnownMaxes: ArrayList<Int> = ArrayList()   // cantrips known, by character level
    val levelSpellSlots: ArrayList<ArrayList<Int>> = ArrayList()
}