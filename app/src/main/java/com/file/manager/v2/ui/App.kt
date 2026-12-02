package com.file.manager.v2.ui

import android.graphics.Color
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.file.manager.v2.FileViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Cut
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Main : Route

    @Serializable
    data object About : Route
}

@Composable
fun App(viewModel: FileViewModel) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (viewModel.themeMode) {
        1 -> false
        2 -> true
        else -> systemDark
    }
    val mode = when (viewModel.themeMode) {
        1 -> if (viewModel.monet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
        2 -> if (viewModel.monet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
        else -> if (viewModel.monet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
    }
    val controller = remember(mode) { ThemeController(mode) }
    val context = LocalContext.current

    LaunchedEffect(dark) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        (context as? ComponentActivity)?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    LaunchedEffect(viewModel.message) {
        viewModel.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.message = null
        }
    }

    MiuixTheme(controller = controller) {
        val backStack = rememberNavBackStack<Route>(Route.Main)
        NavDisplay(backStack = backStack, onBack = { backStack.removeLastOrNull() }) {
            entry<Route.Main> {
                MainScreen(
                    viewModel = viewModel,
                    active = backStack.size == 1,
                    onAbout = { if (backStack.size == 1) backStack.add(Route.About) }
                )
            }
            entry<Route.About> {
                AboutScreen(onBack = { backStack.removeLastOrNull() })
            }
        }
    }
}

@Composable
private fun MainScreen(viewModel: FileViewModel, active: Boolean, onAbout: () -> Unit) {
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    val selecting = pager.currentPage == 1 && viewModel.selection.isNotEmpty()
    var showActions by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val show: (Int) -> Unit = { page -> scope.launch { pager.animateScrollToPage(page) } }

    BackHandler(enabled = active && pager.currentPage != 0) { show(0) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                if (selecting) {
                    NavigationBarItem(false, { viewModel.copy(move = false) }, MiuixIcons.Copy, "Copy")
                    NavigationBarItem(false, { viewModel.copy(move = true) }, MiuixIcons.Cut, "Cut")
                    NavigationBarItem(false, { confirmDelete = true }, MiuixIcons.Delete, "Delete")
                    NavigationBarItem(false, { showActions = true }, MiuixIcons.More, "More")
                } else {
                    NavigationBarItem(pager.currentPage == 0, { show(0) }, MiuixIcons.Home, "Home")
                    NavigationBarItem(pager.currentPage == 1, { show(1) }, MiuixIcons.Folder, "Files")
                    NavigationBarItem(pager.currentPage == 2, { show(2) }, MiuixIcons.Settings, "Settings")
                }
            }
        }
    ) { padding ->
        HorizontalPager(state = pager, userScrollEnabled = viewModel.selection.isEmpty()) { page ->
            val bottom = padding.calculateBottomPadding()
            when (page) {
                0 -> HomeScreen(viewModel, bottom, onBrowse = { show(1) })
                1 -> BrowserScreen(viewModel, bottom, active = active && pager.currentPage == 1)
                else -> SettingsScreen(viewModel, bottom, onAbout)
            }
        }
        SelectionSheet(viewModel, showActions) { showActions = false }
        DeleteDialog(viewModel, confirmDelete) { confirmDelete = false }
        BusyDialog(viewModel.busy)
    }
}
