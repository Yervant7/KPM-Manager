package me.bmax.apatch.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.bmax.apatch.R
import me.bmax.apatch.ui.page.home.HomeScreen
import me.bmax.apatch.ui.page.kpm.KPModuleScreen
import me.bmax.apatch.ui.page.patch.PatchMode
import me.bmax.apatch.ui.page.patch.PatchScreen
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold

@Composable
fun MainScreen() {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var activePatchMode by rememberSaveable { mutableStateOf<PatchMode?>(null) }

    val patchMode = activePatchMode
    if (patchMode != null) {
        PatchScreen(
            mode = patchMode,
            onBack = { activePatchMode = null },
        )
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = if (selectedTab == 0) Icons.Filled.Home else Icons.Outlined.Home,
                    label = stringResource(R.string.home),
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = if (selectedTab == 1) Icons.Filled.Build else Icons.Outlined.Build,
                    label = stringResource(R.string.kpm),
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            when (selectedTab) {
                0 -> HomeScreen(
                    bottomPadding = innerPadding.calculateBottomPadding(),
                    onOpenPatch = { mode -> activePatchMode = mode },
                    onOpenKpmTab = { selectedTab = 1 },
                )
                else -> KPModuleScreen(
                    bottomPadding = innerPadding.calculateBottomPadding(),
                )
            }
        }
    }
}
