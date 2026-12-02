package com.file.manager.v2.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.data.FileItem
import com.file.manager.v2.data.Files
import com.file.manager.v2.data.SortMode
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Paste
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.SelectAll
import top.yukonga.miuix.kmp.icon.extended.Sort
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun BrowserScreen(viewModel: FileViewModel, bottom: Dp, active: Boolean) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var creatingFolder by remember { mutableStateOf(true) }
    var showName by remember { mutableStateOf(false) }
    val selecting = viewModel.selection.isNotEmpty()
    val atRoot = viewModel.directory == viewModel.root
    val visible = if (query.isBlank()) viewModel.items else viewModel.items.filter { it.name.contains(query, true) }
    val closeSearch = {
        searching = false
        query = ""
    }

    LaunchedEffect(viewModel.directory) { closeSearch() }

    BackHandler(enabled = active && (selecting || searching || !atRoot)) {
        when {
            selecting -> viewModel.select(emptyList())
            searching -> closeSearch()
            else -> viewModel.navigateUp()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = when {
                    selecting -> "${viewModel.selection.size} selected"
                    atRoot -> "Files"
                    else -> viewModel.directory.name
                },
                subtitle = viewModel.directory.absolutePath,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    if (selecting) {
                        IconButton(onClick = { viewModel.select(emptyList()) }) {
                            Icon(MiuixIcons.Close, "Clear selection")
                        }
                    } else if (!atRoot) {
                        IconButton(onClick = { viewModel.navigateUp() }) { Icon(MiuixIcons.Back, "Back") }
                    }
                },
                actions = {
                    if (selecting) {
                        IconButton(onClick = { viewModel.select(visible.map { it.file }) }) {
                            Icon(MiuixIcons.SelectAll, "Select all")
                        }
                    } else if (viewModel.hasAccess) {
                        IconButton(onClick = { if (searching) closeSearch() else searching = true }) {
                            Icon(MiuixIcons.Search, "Search")
                        }
                        IconButton(onClick = { showSort = true }) { Icon(MiuixIcons.Sort, "Sort") }
                        IconButton(onClick = { showCreate = true }) { Icon(MiuixIcons.Add, "Create") }
                    }
                },
                bottomContent = {
                    if (searching) {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp),
                            label = "Search in this folder",
                            useLabelAsPlaceholder = true,
                            singleLine = true
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (viewModel.clipboard != null && !selecting) {
                FloatingActionButton(onClick = { viewModel.paste() }, modifier = Modifier.padding(bottom = bottom)) {
                    Icon(MiuixIcons.Paste, "Paste", tint = MiuixTheme.colorScheme.onPrimary)
                }
            }
        },
        popupHost = {}
    ) { padding ->
        PageList(scrollBehavior, padding, bottom) {
            if (!viewModel.hasAccess) {
                item { PermissionCard(viewModel) }
            } else {
                viewModel.clipboard?.let { clipboard ->
                    item {
                        SectionCard {
                            BasicComponent(
                                title = "${clipboard.files.size} item(s) ready to ${if (clipboard.move) "move" else "copy"}",
                                summary = "Open the destination folder, then tap Paste",
                                endActions = {
                                    IconButton(onClick = { viewModel.clearClipboard() }) {
                                        Icon(MiuixIcons.Close, "Cancel")
                                    }
                                }
                            )
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                            if (viewModel.loading) InfiniteProgressIndicator() else Text("No files")
                        }
                    }
                }
                items(visible, key = { it.file.absolutePath }) { item ->
                    FileRow(
                        item = item,
                        selecting = selecting,
                        selected = item.file in viewModel.selection,
                        onClick = {
                            when {
                                selecting -> viewModel.toggle(item.file)
                                item.isDirectory -> viewModel.navigate(item.file)
                                else -> runCatching { Files.open(context, item.file) }
                                    .onFailure { viewModel.message = "Cannot open this file" }
                            }
                        },
                        onLongClick = { viewModel.toggle(item.file) }
                    )
                }
            }
        }
        ActionSheet(showCreate, "Create", { showCreate = false }) {
            listOf("New folder" to true, "New file" to false).forEach { (label, folder) ->
                SheetAction(label) {
                    creatingFolder = folder
                    showCreate = false
                    showName = true
                }
            }
        }
        ActionSheet(showSort, "Sort by", { showSort = false }) {
            SortMode.entries.forEach { mode ->
                SheetAction(mode.label, if (mode == viewModel.sort) "Selected" else null) {
                    viewModel.updateSort(mode)
                    showSort = false
                }
            }
        }
        InputDialog(
            show = showName,
            title = if (creatingFolder) "New folder" else "New file",
            initial = "",
            onConfirm = { viewModel.create(it, creatingFolder) },
            onDismiss = { showName = false }
        )
    }
}

@Composable
private fun FileRow(item: FileItem, selecting: Boolean, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val detail = if (item.isDirectory) "${item.childCount} item(s)" else Files.formatSize(item.size)
    SectionCard {
        BasicComponent(
            modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
            title = item.name,
            summary = "$detail  |  ${Files.formatDate(item.modified)}",
            startAction = {
                Icon(
                    if (item.isDirectory) MiuixIcons.Folder else MiuixIcons.File,
                    null,
                    Modifier.padding(end = 4.dp),
                    tint = if (item.isDirectory) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface
                )
            },
            endActions = {
                if (selecting) Checkbox(state = ToggleableState(selected), onClick = onClick)
            }
        )
    }
}

@Composable
private fun PermissionCard(viewModel: FileViewModel) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        val activity = context as? Activity
        if (result[permission] == false && activity?.shouldShowRequestPermissionRationale(permission) == false) {
            openAppSettings(context)
        }
        viewModel.refreshAccess()
    }
    SectionCard {
        BasicComponent(
            title = "Storage permission required",
            summary = "Allow file access to browse and manage your files"
        )
        TextButton(
            text = "Grant access",
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    openAllFilesSettings(context)
                } else {
                    launcher.launch(
                        arrayOf(
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        )
                    )
                }
            }
        )
    }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    )
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
private fun openAllFilesSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
        )
    }.onFailure {
        context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
    }
}
