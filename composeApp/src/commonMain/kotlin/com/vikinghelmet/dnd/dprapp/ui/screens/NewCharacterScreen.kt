package com.vikinghelmet.dnd.dprapp.ui.screens

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.vikinghelmet.dnd.dpr.character.stats.AbilityType
import com.vikinghelmet.dnd.dpr.util.Globals
import com.vikinghelmet.dnd.dprapp.DprViewModel
import com.vikinghelmet.dnd.dprapp.data.Loader
import com.vikinghelmet.dnd.dprapp.ui.widgets.BasicTextMenu
import com.vikinghelmet.dnd.dprapp.ui.widgets.WeaponMenu

/** species offered for new characters (2024 Player's Handbook); only the name is stored for now */
private val SPECIES = listOf("Aasimar", "Dragonborn", "Dwarf", "Elf", "Gnome", "Goliath", "Halfling", "Human", "Orc", "Tiefling")

private const val NO_ARMOR = "None"
private const val SHIELD = "Shield"

private val ABILITIES = AbilityType.entries.filter { it != AbilityType.ALL }

/**
 * Create a character without D&D Beyond: name, species, class, level and the six ability scores, all blank to start;
 * optional equipment (armor, shield, weapons; weapons.json / armor.json).
 * Built from the class template (shared/resources/classes.json); no subclass, equipment or spells yet.
 * Saved when leaving the screen (double tap, or back) once every field is filled in; otherwise nothing is saved.
 * After saving by double tap, CombatantScreen shows the new character (after the system back button, it is in the menu).
 */
@Composable
fun NewCharacterScreen(viewModel: DprViewModel, navHostController: NavHostController)
{
    var name by remember { mutableStateOf("") }
    var species by remember { mutableStateOf("") }
    var className by remember { mutableStateOf("") }
    var level by remember { mutableStateOf<Int?>(null) }
    val scoreText = remember { mutableStateMapOf<AbilityType, String>() }   // what was typed, digits only
    // valid scores only (1-20)
    val scores: Map<AbilityType, Int> = ABILITIES.mapNotNull { a ->
        scoreText[a]?.toIntOrNull()?.takeIf { it in 1..20 }?.let { a to it }
    }.toMap()

    // equipment (optional): body armor, shield, any number of weapons
    var armor by remember { mutableStateOf(NO_ARMOR) }
    var shield by remember { mutableStateOf(false) }
    val weapons = remember { mutableStateListOf<String>() }

    val existingNames = remember { dprFiles.getEditableCharacterNameList().toSet() }
    val nameTaken = name.trim() in existingNames

    val missing = buildList {
        if (name.isBlank()) add("name")
        if (species.isEmpty()) add("species")
        if (className.isEmpty()) add("class")
        if (level == null) add("level")
        ABILITIES.filter { it !in scores }.forEach { add(it.toShortName()) }
    }
    val complete = missing.isEmpty() && !nameTaken

    // save at most once (double tap saves and goes back; the dispose fallback covers the system back button)
    var saved by remember { mutableStateOf(false) }
    // showOnReturn: hand the new character to CombatantScreen (only when saving before navigating back; after the
    // system back button, CombatantScreen is already showing, so the hand-off would linger for a later screen)
    fun saveIfComplete(showOnReturn: Boolean) {
        if (saved || !complete) return
        saved = true
        val armorList = listOfNotNull(armor.takeIf { it != NO_ARMOR }, SHIELD.takeIf { shield })
        val created = Loader.createCharacter(name.trim(), className, level!!, species, scores, weapons.toList(), armorList)
        if (showOnReturn) viewModel.combatantToShow = created
    }
    val currentSave by rememberUpdatedState(::saveIfComplete)
    DisposableEffect(Unit) { onDispose { currentSave(false) } }

    fun leave() {
        saveIfComplete(true)
        navHostController.popBackStack()
    }

    Column(
        modifier = Modifier
            .padding(20.dp)
            .safeContentPadding()
            .fillMaxSize()
            .combinedClickable(onClick = {}, onDoubleClick = { leave() })
    ) {
        Text("New Character", fontWeight = FontWeight.Bold)

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            singleLine = true,
            isError = nameTaken,
            supportingText = { if (nameTaken) Text("a character with this name already exists") },
            modifier = Modifier.padding(top = 10.dp)
        )

        @Composable
        fun labeled(label: String, content: @Composable () -> Unit) {
            Row(modifier = Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, modifier = Modifier.width(70.dp))
                content()
            }
        }

        labeled("Species") {
            BasicTextMenu(species, SPECIES.map { Pair(it, Color.Black) }, 110.dp, 140.dp) { species = it }
        }
        labeled("Class") {
            val classes = Globals.classTemplates.map { Pair(it.name, Color.Black) }
            BasicTextMenu(className, classes, 110.dp, 140.dp) { className = it }
        }
        labeled("Level") {
            BasicTextMenu(level?.toString() ?: "", (1..20).map { Pair("$it", Color.Black) }, 40.dp, 70.dp) {
                level = it.toInt()
            }
        }

        // ability scores, in two columns: STR DEX CON | INT WIS CHA
        HorizontalDivider(modifier = Modifier.padding(top = 20.dp), thickness = 2.dp)
        Row(modifier = Modifier.padding(top = 10.dp)) {
            for (column in ABILITIES.chunked(3)) {
                Column(modifier = Modifier.padding(end = 40.dp)) {
                    for (ability in column) {
                        Row(modifier = Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(ability.toShortName(), modifier = Modifier.width(45.dp))
                            // numbers only, at most 2 digits; red border if not 1-20.
                            // compact, styled like the menus (BasicTextMenu): 2dp border, 5dp side padding
                            val text = scoreText[ability] ?: ""
                            val invalid = text.isNotEmpty() && ability !in scores
                            BasicTextField(
                                value = text,
                                onValueChange = { new -> scoreText[ability] = new.filter { it.isDigit() }.take(2) },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .border(2.dp, if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = 5.dp)
                                    .width(30.dp)
                            )
                        }
                    }
                }
            }
        }

        // equipment: armor, shield, weapons (all equipped); optional
        HorizontalDivider(modifier = Modifier.padding(top = 20.dp), thickness = 2.dp)
        Text("Equipment", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))

        labeled("Armor") {
            val options = listOf(NO_ARMOR) + Globals.armorTemplates.filter { !it.isShield() }.map { it.name }
            BasicTextMenu(armor, options.map { Pair(it, Color.Black) }, 170.dp, 200.dp) { armor = it }
        }
        labeled("Shield") {
            Checkbox(checked = shield, onCheckedChange = { shield = it })
        }

        // chosen weapons, each with "-" to remove it
        for ((i, weapon) in weapons.withIndex()) {
            Row(modifier = Modifier.padding(start = 70.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(weapon, modifier = Modifier.width(140.dp))
                Button(onClick = { weapons.removeAt(i) }) { Text("-", maxLines = 1, softWrap = false) }
            }
        }
        labeled("Weapon") {
            // cascading menu (type, then weapon); picking a weapon adds it to the list above
            WeaponMenu { weapons.add(it.name) }
        }
    }
}
