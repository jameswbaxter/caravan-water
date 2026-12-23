package caravan.water.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import caravan.water.R
import caravan.water.meter.Busy
import caravan.water.meter.MeterState
import java.text.DateFormat

object Palette {
    val Ground = Color(0xFFF3F6F7)
    val Card = Color.White
    val Ink = Color(0xFF0E2A33)
    val Muted = Color(0xFF4A626B)
    val Accent = Color(0xFF155E7E)
    val Fill = Color(0xFF2B8FBF)
    val TankBg = Color(0xFFE6EFF2)
    val TankEdge = Color(0xFFD3E1E6)
    val OkBg = Color(0xFFDDF0E6)
    val OkInk = Color(0xFF1C5B3A)
    val OkDot = Color(0xFF2E8B57)
    val LowBg = Color(0xFFFDEBDD)
    val LowInk = Color(0xFF8A3410)
    val LowFill = Color(0xFFE07A3F)
    val LowNumber = Color(0xFFA8400F)
    val Line = Color(0xFFB9CBD1)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Palette.Accent,
            onPrimary = Color.White,
            background = Palette.Ground,
            surface = Palette.Card,
            onSurface = Palette.Ink,
        ),
        content = content,
    )
}

fun timeOf(ms: Long): String =
    DateUtils.formatSameDayTime(ms, System.currentTimeMillis(), DateFormat.SHORT, DateFormat.SHORT).toString()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    state: MeterState,
    onRefresh: () -> Unit,
    onReset: () -> Unit,
    onChangeMeter: () -> Unit,
) {
    val r = state.reading
    val low = r?.isLow == true
    var sheetOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Ground)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Caravan water", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
                Text("Fresh tank · ${state.address}", fontSize = 13.sp, color = Palette.Muted)
            }
            IconButton(
                onClick = onRefresh,
                enabled = state.busy == Busy.NONE,
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color(0xFFE2EBEE)),
                modifier = Modifier.size(48.dp),
            ) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh reading", tint = Palette.Ink) }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More options", tint = Palette.Ink)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Change meter") }, onClick = { menuOpen = false; onChangeMeter() })
                }
            }
        }

        StatusChip(state, Modifier.padding(horizontal = 24.dp))
        if (state.stale && state.error != null) {
            Text(
                state.error, fontSize = 13.sp, color = Palette.LowInk,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
            )
        }

        Row(
            Modifier
                .padding(start = 16.dp, end = 16.dp, top = 20.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Palette.Card)
                .padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Tank(fraction = (r?.percent ?: 0) / 100f, low = low)
            Column(Modifier.height(232.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(
                        if (r?.consumptionOnly == true) "Water used" else "Water left",
                        fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Palette.Muted,
                    )
                    Text(
                        buildAnnotatedString {
                            append(
                                when {
                                    r == null -> "–"
                                    r.consumptionOnly -> r.used.toString()
                                    else -> r.remaining.toString()
                                },
                            )
                            withStyle(SpanStyle(fontSize = 28.sp, letterSpacing = 0.sp)) { append(" ${r?.unit ?: "L"}") }
                        },
                        fontSize = 64.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp, lineHeight = 66.sp,
                        color = if (low) Palette.LowNumber else Palette.Ink,
                    )
                    if (r != null && !r.consumptionOnly) {
                        Text("of ${r.capacity} ${r.unit} · ${r.percent}%", fontSize = 15.sp, color = Palette.Muted)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("Used since refill", if (r == null) "–" else "${r.used} ${r.unit}")
                    Stat("Meter battery", r?.battery ?: "–")
                }
            }
        }

        if (low) {
            Text(
                "25% or less left. Time to find water.",
                fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Palette.LowInk,
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Palette.LowBg)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }

        Spacer(Modifier.weight(1f))

        val capacity = r?.capacity?.takeIf { !r.consumptionOnly }
        Text(
            if (capacity != null) "Filled the tank? Reset sets water left back to $capacity ${r.unit}."
            else "Filled the tank? Reset sets the used counter back to 0.",
            fontSize = 13.sp, color = Palette.Muted,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Button(
            onClick = { sheetOpen = true },
            enabled = state.busy == Busy.NONE && r != null,
            shape = RoundedCornerShape(30.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent),
            modifier = Modifier.padding(16.dp).fillMaxWidth().height(60.dp),
        ) {
            Icon(painterResource(R.drawable.ic_drop), contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text("Tank refilled", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (sheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { sheetOpen = false }, sheetState = sheetState, containerColor = Palette.Card) {
            ResetConfirmContent(
                state = state,
                onCancel = { sheetOpen = false },
                onConfirm = { sheetOpen = false; onReset() },
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
            )
        }
    }
}

@Composable
fun ResetConfirmContent(state: MeterState, onCancel: () -> Unit, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val r = state.reading
    val target = if (r != null && !r.consumptionOnly) "${r.capacity} ${r.unit}" else "full"
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Reset to $target?", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
        Text(
            "Only do this once the tank is full. The meter forgets the ${r?.used ?: 0} ${r?.unit ?: "L"} used so far " +
                "and counts down from $target again.",
            fontSize = 15.sp, lineHeight = 22.sp, color = Color(0xFF3B535C),
        )
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onCancel, shape = RoundedCornerShape(28.dp),
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text("Cancel", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink) }
            Button(
                onClick = onConfirm, shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent),
                modifier = Modifier.weight(1f).height(56.dp),
            ) { Text("Reset", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun StatusChip(state: MeterState, modifier: Modifier = Modifier) {
    val (text, bg, ink) = when {
        state.busy == Busy.REFRESHING -> Triple("Updating…", Color(0xFFE2EBEE), Palette.Ink)
        state.busy == Busy.RESETTING -> Triple("Resetting…", Color(0xFFE2EBEE), Palette.Ink)
        state.stale && state.readAt > 0 -> Triple("Not reachable · last read ${timeOf(state.readAt)}", Palette.LowBg, Palette.LowInk)
        state.stale -> Triple("Not reachable", Palette.LowBg, Palette.LowInk)
        state.readAt > 0 -> Triple("Updated ${timeOf(state.readAt)}", Palette.OkBg, Palette.OkInk)
        else -> Triple("No reading yet", Color(0xFFE2EBEE), Palette.Ink)
    }
    Row(
        modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.busy != Busy.NONE) {
            CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp, color = ink)
        } else {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (state.stale) Palette.LowFill else Palette.OkDot))
        }
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = ink)
    }
}

@Composable
private fun Tank(fraction: Float, low: Boolean) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .size(width = 96.dp, height = 232.dp)
            .clip(shape)
            .background(Palette.TankBg)
            .border(2.dp, Palette.TankEdge, shape),
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(fraction.coerceIn(0f, 1f))
                .background(if (low) Palette.LowFill else Palette.Fill),
        )
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, fontSize = 12.sp, color = Color(0xFF5A7079))
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
    }
}

@Composable
fun SetupScreen(
    message: String?,
    onPair: () -> Unit,
    onManual: (String) -> Unit,
) {
    var manual by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    val valid = Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(address.trim())
    Column(
        Modifier
            .fillMaxSize()
            .background(Palette.Ground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(32.dp))
        Text("Caravan water", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = Palette.Ink)
        Text(
            "Pair your eFlow water meter. Close the old eFlow app first: the meter only talks to one phone at a time.",
            fontSize = 16.sp, lineHeight = 23.sp, color = Palette.Muted,
        )
        if (message != null) Text(message, fontSize = 14.sp, color = Palette.LowInk)
        Spacer(Modifier.weight(1f))
        if (manual) {
            OutlinedTextField(
                value = address, onValueChange = { address = it },
                label = { Text("Meter address") }, placeholder = { Text("AA:BB:CC:DD:EE:FF") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "A typed-in address works, but the app won't hear when you come back in range. Pairing is better.",
                fontSize = 13.sp, color = Palette.Muted,
            )
            Button(
                onClick = { onManual(address.trim().uppercase()) }, enabled = valid,
                shape = RoundedCornerShape(30.dp), modifier = Modifier.fillMaxWidth().height(56.dp),
            ) { Text("Use this address", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        } else {
            Button(
                onClick = onPair, shape = RoundedCornerShape(30.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent),
                modifier = Modifier.fillMaxWidth().height(60.dp),
            ) { Text("Find my meter", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
            TextButton(onClick = { manual = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Enter its address instead", color = Palette.Accent)
            }
        }
    }
}
