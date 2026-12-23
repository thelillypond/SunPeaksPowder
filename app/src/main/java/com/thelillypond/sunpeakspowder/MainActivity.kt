package com.thelillypond.sunpeakspowder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thelillypond.sunpeakspowder.log.PowLogScreen
import com.thelillypond.sunpeakspowder.ui.EventsScreen
import com.thelillypond.sunpeakspowder.ui.PowderScreen
import com.thelillypond.sunpeakspowder.ui.theme.SunPeaksPowderTheme

class MainActivity : ComponentActivity() {
    private val vm: PowderViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SunPeaksPowderTheme(dynamicColor = false) {
                val state by vm.state.collectAsStateWithLifecycle()
                val cams by vm.cams.collectAsStateWithLifecycle()
                var tab by rememberSaveable { mutableIntStateOf(0) }
                val navColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White, selectedTextColor = Color(0xFF8FD3FF),
                    indicatorColor = Color(0xFF1E3A66),
                    unselectedIconColor = Color.White.copy(alpha = 0.6f), unselectedTextColor = Color.White.copy(alpha = 0.6f),
                )

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Black,
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        NavigationBar(containerColor = Color(0xFF0A1226), contentColor = Color.White) {
                            NavigationBarItem(tab == 0, { tab = 0 }, { Text("❄️", fontSize = 20.sp) },
                                label = { Text("Powder") }, colors = navColors)
                            NavigationBarItem(tab == 1, { tab = 1 }, { Text("📓", fontSize = 20.sp) },
                                label = { Text("Pow Log") }, colors = navColors)
                            NavigationBarItem(tab == 2, { tab = 2 }, { Text("🎿", fontSize = 20.sp) },
                                label = { Text("Events") }, colors = navColors)
                        }
                    },
                ) { inner ->
                    Box(Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding())) {
                        if (tab == 0) {
                            PowderScreen(
                                state = state, cams = cams,
                                onRefresh = vm::refresh, onRefreshCams = vm::refreshCams, onRefreshLifts = vm::refreshLifts,
                                onSetTestMode = vm::setTestMode, onSetTestCm = vm::setTestCm,
                            )
                        } else if (tab == 2) {
                            EventsScreen()
                        } else {
                            PowLogScreen(live = state.live)
                        }
                    }
                }
            }
        }
    }
}
