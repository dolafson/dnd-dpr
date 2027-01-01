package com.vikinghelmet.dnd.dprapp.ui.widgets

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.vikinghelmet.dnd.dpr.character.inventory.WeaponTemplate
import com.vikinghelmet.dnd.dpr.util.Globals

/**
 * Cascading weapon picker, styled like BasicTextMenu: the first menu lists the 4 weapon types
 * (Simple / Martial x Melee / Ranged); choosing one opens a second menu beside it with that type's weapons,
 * each shown with its damage die and type (e.g. "Longsword   1d8 Slashing").
 * The box always shows [label]; a picked weapon is passed to [onWeaponSelected].
 */
@Composable
fun WeaponMenu(label: String = "", width: androidx.compose.ui.unit.Dp = 170.dp, onWeaponSelected: (WeaponTemplate) -> Unit) {
    val types = remember {
        listOf("Simple" to 1, "Simple" to 2, "Martial" to 1, "Martial" to 2).map { (category, attackType) ->
            val name = "$category " + (if (attackType == 1) "Melee" else "Ranged")
            name to Globals.weaponTemplates.filter { it.category == category && it.attackType == attackType }
        }
    }

    Box(modifier = Modifier.padding(horizontal = 0.dp).border(2.dp, MaterialTheme.colorScheme.primary)) {
        var expanded by remember { mutableStateOf(false) }
        var openType by remember { mutableStateOf<String?>(null) }

        Text(label, modifier = Modifier.clickable { expanded = !expanded; openType = null }.padding(horizontal = 5.dp).width(width))

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false; openType = null }) {
            for ((typeName, weapons) in types) {
                // each type item anchors its own sub-menu, opened to the right of it
                Box {
                    DropdownMenuItem(
                        text = { Text("$typeName  ›") },
                        onClick = { openType = if (openType == typeName) null else typeName },
                        modifier = Modifier.width(170.dp)
                    )
                    DropdownMenu(
                        expanded = openType == typeName,
                        onDismissRequest = { openType = null },
                        offset = DpOffset(170.dp, (-48).dp)
                    ) {
                        for (w in weapons) {
                            DropdownMenuItem(
                                text = {
                                    Row {
                                        Text(w.name, modifier = Modifier.width(130.dp))
                                        Text("${w.damage} ${w.damageType}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                onClick = {
                                    onWeaponSelected(w)
                                    openType = null
                                    expanded = false
                                },
                                modifier = Modifier.width(260.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
