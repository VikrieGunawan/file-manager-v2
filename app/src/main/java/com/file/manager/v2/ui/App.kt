package com.file.manager.v2.ui

import android.graphics.Color
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove as DriveFileMoveGlyph
import androidx.compose.material.icons.filled.ContentCopy as ContentCopyGlyph
import androidx.compose.material.icons.filled.Delete as DeleteGlyph
import androidx.compose.material.icons.filled.Folder as FolderGlyph
import androidx.compose.material.icons.filled.Home as HomeGlyph
import androidx.compose.material.icons.filled.MoreHoriz as MoreHorizGlyph
import androidx.compose.material.icons.filled.Settings as SettingsGlyph
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import com.file.manager.v2.FileViewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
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

    @Serializable
    data object RecycleBin : Route

    @Serializable
    data class Collection(val name: String) : Route

    @Serializable
    data class Editor(val path: String) : Route
}

val accents = listOf(
    "Wallpaper" to null,
    "Blue" to ComposeColor(0xFF3482FF),
    "Green" to ComposeColor(0xFF22B573),
    "Orange" to ComposeColor(0xFFFF8A1C),
    "Red" to ComposeColor(0xFFE5484D),
    "Purple" to ComposeColor(0xFF8E5CF7)
)

@Composable
fun App(viewModel: FileViewModel) {
    val preferences = viewModel.preferences
    val systemDark = isSystemInDarkTheme()
    val dark = when (preferences.theme) {
        1 -> false
        2 -> true
        else -> systemDark
    }
    val mode = when (preferences.theme) {
        1 -> if (preferences.monet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
        2 -> if (preferences.monet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
        else -> if (preferences.monet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
    }
    val accent = accents.getOrNull(preferences.accent)?.second
    val controller = remember(mode, accent) { ThemeController(mode, keyColor = accent) }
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
        val back: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }
        val push: (Route) -> Unit = { if (backStack.lastOrNull() != it) backStack.add(it) }
        val edit: (File) -> Unit = { push(Route.Editor(it.absolutePath)) }

        LaunchedEffect(viewModel.requestedPage) {
            if (viewModel.requestedPage != null) while (backStack.size > 1) backStack.removeLastOrNull()
        }

        NavDisplay(backStack = backStack, onBack = back, transition = SmoothTransition) {
            entry<Route.Main> { MainScreen(viewModel, active = backStack.size == 1, push = push, edit = edit) }
            entry<Route.About> { AboutScreen(back) }
            entry<Route.RecycleBin> { RecycleBinScreen(viewModel, back) }
            entry<Route.Collection> { CollectionScreen(viewModel, it.name, back, edit) }
            entry<Route.Editor> { EditorScreen(viewModel, File(it.path), back) }
        }
        GlobalDialogs(viewModel)
    }
}

@Composable
private fun MainScreen(viewModel: FileViewModel, active: Boolean, push: (Route) -> Unit, edit: (File) -> Unit) {
    val pager = rememberPagerState(initialPage = viewModel.preferences.startPage.coerceIn(0, 1)) { 3 }
    val scope = rememberCoroutineScope()
    val selected = viewModel.selection.toList()
    val selecting = pager.currentPage == 1 && selected.isNotEmpty()
    var showActions by remember { mutableStateOf(false) }
    val show: (Int) -> Unit = { page -> scope.launch { pager.slideTo(page) } }

    LaunchedEffect(viewModel.requestedPage) {
        viewModel.requestedPage?.let {
            pager.slideTo(it)
            viewModel.requestedPage = null
        }
    }

    BackHandler(enabled = active && pager.currentPage != 0) { show(0) }

    val items = if (selecting) {
        listOf(
            BarItem(Icons.Filled.ContentCopyGlyph, "Copy", false) { viewModel.copy(selected, move = false) },
            BarItem(Icons.AutoMirrored.Filled.DriveFileMoveGlyph, "Move", false) { viewModel.copy(selected, move = true) },
            BarItem(Icons.Filled.DeleteGlyph, "Delete", false) { viewModel.requestDelete(selected) },
            BarItem(Icons.Filled.MoreHorizGlyph, "More", false) { showActions = true }
        )
    } else {
        listOf(Icons.Filled.HomeGlyph to "Home", Icons.Filled.FolderGlyph to "Files", Icons.Filled.SettingsGlyph to "Settings")
            .mapIndexed { index, (icon, label) -> BarItem(icon, label, pager.targetPage == index) { show(index) } }
    }

    val surface = MiuixTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop {
        drawRect(surface)
        drawContent()
    }

    Scaffold(
        bottomBar = {
            if (viewModel.preferences.liquidGlass) {
                GlassNavigationBar(backdrop, items)
            } else {
                NavigationBar {
                    items.forEach { NavigationBarItem(it.selected, it.onClick, it.icon, it.label) }
                }
            }
        }
    ) { padding ->
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().layerBackdrop(backdrop),
            userScrollEnabled = viewModel.selection.isEmpty(),
            beyondViewportPageCount = 2,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pager,
                snapAnimationSpec = spring(stiffness = Spring.StiffnessLow)
            )
        ) { page ->
            val bottom = padding.calculateBottomPadding()
            when (page) {
                0 -> HomeScreen(viewModel, bottom, push)
                1 -> BrowserScreen(viewModel, bottom, active && pager.currentPage == 1, edit)
                else -> SettingsScreen(viewModel, bottom, push)
            }
        }
        FileActions(viewModel, selected, showActions, { showActions = false }, edit)
    }
}
