package com.vikinghelmet.dnd.dprapp.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.vikinghelmet.dnd.dpr.util.NumericRange
import com.vikinghelmet.dnd.dprapp.data.CoinType
import com.vikinghelmet.dnd.dprapp.ui.widgets.NumericMenu
import dpr.composeapp.generated.resources.Res
import dpr.composeapp.generated.resources.money_background
import org.jetbrains.compose.resources.painterResource
import kotlin.uuid.ExperimentalUuidApi

@OptIn(ExperimentalMaterial3Api::class, ExperimentalUuidApi::class)
@Composable
fun MoneyScreen(navHostController: NavHostController)
{
    val playerCount by remember { mutableStateOf(NumericRange(0,10,0)) }

    val topLabelModifier = Modifier.padding(bottom=10.dp).height(40.dp)
    val labelModifier    = Modifier.padding(bottom=20.dp).height(40.dp)

    val outerPCModifier = Modifier.padding(bottom=10.dp)

    val outerBoxModifier = Modifier.padding(top=10.dp, bottom=10.dp)
    val innerBoxModifier = Modifier.background(Color.White).border(2.dp, MaterialTheme.colorScheme.primary)
    val inputModifier    = Modifier.width(75.dp).height(40.dp).padding(start=10.dp, top = 10.dp)

    //val readOnlyModifier = Modifier.width(50.dp).height(30.dp).padding(top = 5.dp, bottom = 5.dp)

    val readOnlyRowModifier = Modifier.padding(bottom=30.dp)
    val readOnlyModifier = Modifier.padding(start=10.dp, bottom = 5.dp)
    val remainderModifier = Modifier.padding(start=20.dp, bottom = 5.dp)

    val coinInputMap  = mutableMapOf<CoinType, TextFieldState>()
    CoinType.entries.forEach { it -> coinInputMap[it] = rememberTextFieldState(initialText = "0") }
//    val goldInput   = rememberTextFieldState(initialText = "0")
//    val silverInput = rememberTextFieldState(initialText = "0")
//    val copperInput = rememberTextFieldState(initialText = "0")

    LaunchedEffect(Unit) {
    }

    // iOS doesn't dismiss the keyboard when tapping outside a text field, so do it explicitly
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // tap on the background: dismiss keyboard; double tap: go back
    Box(modifier = Modifier.fillMaxSize()
                .combinedClickable(
                    onClick = { focusManager.clearFocus(); keyboardController?.hide() },
                    onDoubleClick = { navHostController.popBackStack() })
    ) {
    Image(
        painter = painterResource(Res.drawable.money_background),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize()
    )
    // translucent scrim so the inputs and text stay readable over the image
    Box(modifier = Modifier.matchParentSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.5f)))

    // bold text for the whole screen
    val boldTextStyle = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold)

    CompositionLocalProvider(LocalTextStyle provides boldTextStyle) {
    Column(modifier = Modifier.padding(20.dp).safeContentPadding().fillMaxSize())
    {
        Row(modifier = Modifier.padding(start = 20.dp, top = 10.dp))
        {
            Column {
                Text("Players", modifier = topLabelModifier)
                CoinType.entries.forEach { Text(text = it.name, modifier = labelModifier) }
            }

            Column(modifier = Modifier.padding(start = 20.dp)) {
                Box(modifier = outerPCModifier) {
                    // white background, so keep the text black regardless of theme
                    Box(modifier = Modifier.background(Color.White)) {
                        CompositionLocalProvider(LocalContentColor provides Color.Black) {
                            NumericMenu(playerCount, {})
                        }
                    }
                }

                CoinType.entries.forEach { coinType ->
                    Box(modifier = outerBoxModifier) {
                        Box(modifier = innerBoxModifier) {
                            BasicTextField(state = coinInputMap.get(coinType)!!, readOnly = false, modifier = inputModifier,
                                textStyle = boldTextStyle.copy(color = Color.Black)) // BasicTextField ignores LocalTextStyle
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(start = 20.dp)) {
                Text(" ", modifier = topLabelModifier)

                var remainder = 0
                var remainderEP = 0

                CoinType.entries.forEach { coinType ->
                    val inputText = coinInputMap[coinType]!!.text.toString()
                    println("coinType = ${coinType.name}, inputText = $inputText, playerCount = ${playerCount.current}")

                    Row(modifier = readOnlyRowModifier) {
                        if (playerCount.current <= 0) {
                            Text("0", modifier = readOnlyModifier)
                        }
                        else {
                            val input = inputText.toIntOrNull() ?: 0
                            var output = 0
                            if (coinType == CoinType.Electrum) {
                                output = input / playerCount.current
                                remainderEP = input % playerCount.current
                            }
                            else {
                                val subtotal = remainder * 10 + remainderEP * 5 + input
                                output = subtotal / playerCount.current
                                remainder = subtotal % playerCount.current
                                remainderEP = 0
                            }

                            println("coinType = ${coinType.name}, inputText = $inputText, output = $output, remainder = $remainder")

                            Text("$output", modifier = readOnlyModifier)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Button( onClick = { navHostController.popBackStack() }) { Text("OK") }
        }
    }
    }
}
}
