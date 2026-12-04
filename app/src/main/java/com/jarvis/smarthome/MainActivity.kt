package com.jarvis.smarthome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jarvis.smarthome.ui.Banner
import com.jarvis.smarthome.ui.DevicesPage
import com.jarvis.smarthome.ui.HomePage
import com.jarvis.smarthome.ui.JarvisMark
import com.jarvis.smarthome.ui.JarvisTheme
import com.jarvis.smarthome.ui.LinkPill
import com.jarvis.smarthome.ui.Navy
import com.jarvis.smarthome.ui.ScenesPage
import com.jarvis.smarthome.ui.SensorsPage
import com.jarvis.smarthome.ui.SystemPage
import com.jarvis.smarthome.ui.TabBar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(0xFF070B16.toInt()),
            navigationBarStyle = SystemBarStyle.dark(0xFF070B16.toInt())
        )
        setContent {
            JarvisTheme {
                JarvisApp()
            }
        }
    }
}

@Composable
private fun JarvisApp(viewModel: JarvisViewModel = viewModel()) {
    val state by viewModel.ui.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Navy)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) { JarvisMark() }
            LinkPill(state.link)
        }
        state.banner?.let { message ->
            Box(Modifier.padding(horizontal = 16.dp)) { Banner(message) }
        }
        Column(Modifier.weight(1f)) {
            when (tab) {
                0 -> HomePage(state, viewModel::applyScene)
                1 -> DevicesPage(state, viewModel::toggle)
                2 -> ScenesPage(state, viewModel::applyScene)
                3 -> SensorsPage(state)
                else -> SystemPage(state, viewModel::updateDraft, viewModel::connect, viewModel::useSimulation)
            }
        }
        Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            TabBar(tab) { tab = it }
        }
    }
}
