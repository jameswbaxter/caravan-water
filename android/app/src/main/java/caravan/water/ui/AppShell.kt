package caravan.water.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import caravan.water.R
import caravan.water.meter.DayUsage
import caravan.water.meter.MeterState

enum class Tab { WATER, HISTORY }

/** The paired app: the Water and History tabs over a bottom navigation bar. */
@Composable
fun AppShell(
    state: MeterState,
    history: List<DayUsage>,
    onRefresh: () -> Unit,
    onReset: () -> Unit,
    onChangeMeter: () -> Unit,
    initialTab: Tab = Tab.WATER,
) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    Column(Modifier.fillMaxSize().background(Palette.Ground)) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.WATER -> MainScreen(state, onRefresh, onReset, onChangeMeter)
                Tab.HISTORY -> HistoryScreen(
                    history, state.reading,
                    Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ),
                )
            }
        }
        NavigationBar(containerColor = Palette.Ground) {
            val colors = NavigationBarItemDefaults.colors(
                selectedIconColor = Palette.Ink,
                selectedTextColor = Palette.Ink,
                indicatorColor = Color(0xFFCFE6EF),
                unselectedIconColor = Palette.Muted,
                unselectedTextColor = Palette.Muted,
            )
            NavigationBarItem(
                selected = tab == Tab.WATER, onClick = { tab = Tab.WATER }, colors = colors,
                icon = { Icon(painterResource(R.drawable.ic_drop_outline), null, Modifier.size(22.dp)) },
                label = { Text("Water") },
            )
            NavigationBarItem(
                selected = tab == Tab.HISTORY, onClick = { tab = Tab.HISTORY }, colors = colors,
                icon = { Icon(painterResource(R.drawable.ic_history), null, Modifier.size(22.dp)) },
                label = { Text("History") },
            )
        }
    }
}
