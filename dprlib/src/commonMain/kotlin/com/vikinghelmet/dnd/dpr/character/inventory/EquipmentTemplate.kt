@file:OptIn(ExperimentalSerializationApi::class)

package com.vikinghelmet.dnd.dpr.character.inventory

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

/**
 * 2024 weapons (shared/resources/weapons.json, from https://dnd2024.wikidot.com/equipment:weapon), for new characters.
 * toInventoryItem() builds the same inventory entry D&D Beyond uses, so PlayerCharacter.getWeaponList() reads it
 * like a downloaded weapon (the mastery goes in the property list, as D&D Beyond does).
 */
@JsonIgnoreUnknownKeys
@Serializable
data class WeaponTemplate(
    val name: String,
    val category: String,                 // Simple / Martial
    val attackType: Int,                  // 1 = melee (incl. thrown), 2 = ranged
    val damage: String,                   // dice, e.g. "1d8"
    val damageType: String,               // Slashing, Piercing, Bludgeoning
    val versatileDamage: String? = null,  // two-handed damage for Versatile weapons (not used in combat yet)
    val properties: List<String> = emptyList(),
    val mastery: String? = null,
    val range: Int = 5,                   // feet; thrown / ammunition: normal range
    val longRange: Int = 5,
) {
    fun toInventoryItem(id: Int, equipped: Boolean = true) = PCInventoryItem(
        definition = Definition(
            name = name, type = name, filterType = "Weapon", magic = false,
            attackType = attackType,
            damage = PCInventoryItemDamage(damage),
            damageType = damageType,
            properties = (properties + listOfNotNull(mastery)).map { Property(it) },
            range = range, longRange = longRange,
        ),
        equipped = equipped, id = id)
}

/** 2024 armor and shield (shared/resources/armor.json, from https://dnd2024.wikidot.com/equipment:armor) */
@JsonIgnoreUnknownKeys
@Serializable
data class ArmorTemplate(
    val name: String,
    val category: String,                 // Light / Medium / Heavy / Shield
    val armorTypeId: Int,                 // ArmorType ordinal: 1 light, 2 medium, 3 heavy, 4 shield
    val armorClass: Int,                  // base AC (shield: the bonus)
    val strength: Int? = null,            // minimum Strength (heavy armor; not used yet)
    val stealthDisadvantage: Boolean = false,
) {
    fun isShield() = armorTypeId == ArmorType.Shield.ordinal

    fun toInventoryItem(id: Int, equipped: Boolean = true) = PCInventoryItem(
        definition = Definition(
            name = name, type = name, filterType = "Armor", magic = false,
            armorClass = armorClass, armorTypeId = armorTypeId,
        ),
        equipped = equipped, id = id)
}
