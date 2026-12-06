package com.file.manager.v2.ui

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add as AddGlyph
import androidx.compose.material.icons.filled.ContentPaste as ContentPasteGlyph
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.R
import com.file.manager.v2.data.Archives
import com.file.manager.v2.data.Category
import com.file.manager.v2.data.FileItem
import com.file.manager.v2.data.Files
import com.file.manager.v2.data.SortMode
import java.io.File
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BreadcrumbBar
import top.yukonga.miuix.kmp.basic.BreadcrumbItem
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val filters = listOf("All", "Folders", "Images", "Videos", "Audio", "Documents")

private val filterArt = listOf(
    R.drawable.ic3d_file,
    R.drawable.ic3d_folder_open,
    R.drawable.ic3d_picture,
    R.drawable.ic3d_video,
    R.drawable.ic3d_audio,
    R.drawable.ic3d_document
)

private fun matches(item: FileItem, filter: Int): Boolean = when (filter) {
    0 -> true
    1 -> item.isDirectory
    else -> !item.isDirectory && Category.of(item.file)?.label == filters[filter]
}

@Composable
fun BrowserScreen(viewModel: FileViewModel, bottom: Dp, active: Boolean, edit: (File) -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    val preferences = viewModel.preferences
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var creatingFolder by remember { mutableStateOf(true) }
    var showName by remember { mutableStateOf(false) }
    val selecting = viewModel.selection.isNotEmpty()
    val atRoot = viewModel.directory == viewModel.root
    val query = viewModel.query
    val source = when {
        query.isBlank() -> viewModel.items
        viewModel.deepSearch -> viewModel.sorted(viewModel.results)
        else -> viewModel.items.filter { it.name.contains(query, ignoreCase = true) }
    }
    val visible = source.filter { matches(it, filter) }
    val trail = generateSequence(viewModel.directory) { if (it == viewModel.root) null else it.parentFile }
        .toList()
        .asReversed()
    val rootLabel = viewModel.volumes.firstOrNull { it.root == viewModel.root }?.label ?: "Storage"

    LaunchedEffect(viewModel.directory) { filter = 0 }
    val motion = rememberFolderMotion(viewModel.directory.absolutePath, viewModel.scrollMemory, scrollBehavior, true) {
        !viewModel.loading
    }
    val frozen = remember { Frozen(visible) }
    if (!motion.transitioning) frozen.value = visible
    val listed = if (motion.transitioning) frozen.value else visible

    BackHandler(enabled = active && (selecting || viewModel.searching || !atRoot)) {
        when {
            selecting -> viewModel.select(emptyList())
            viewModel.searching -> viewModel.closeSearch()
            else -> viewModel.navigateUp()
        }
    }

    val open: (FileItem) -> Unit = { item ->
        when {
            selecting -> viewModel.toggle(item.file)
            item.isDirectory -> viewModel.navigate(item.file)
            else -> viewModel.openFile(item.file)
        }
    }

    val hold: (FileItem) -> Unit = { item ->
        if (!selecting && !item.isDirectory && Archives.supports(item.file)) {
            viewModel.showMenu(item.file, true)
        } else {
            viewModel.toggle(item.file)
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = when {
                    selecting -> "${viewModel.selection.size} selected"
                    atRoot -> "Files"
                    else -> viewModel.directory.name
                },
                subtitle = if (selecting) {
                    Files.formatSize(viewModel.items.filter { it.file in viewModel.selection }.sumOf { it.size })
                } else {
                    "${visible.count { it.isDirectory }} folder(s), ${visible.count { !it.isDirectory }} file(s)"
                },
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    if (selecting) {
                        IconButton(onClick = { viewModel.select(emptyList()) }) { HeaderIcon(R.drawable.ic3d_close, "Clear") }
                    } else if (!atRoot) {
                        IconButton(onClick = { viewModel.navigateUp() }) { HeaderIcon(R.drawable.ic3d_back, "Back") }
                    }
                },
                actions = {
                    if (selecting) {
                        IconButton(onClick = { viewModel.select(visible.map { it.file }) }) {
                            HeaderIcon(R.drawable.ic3d_select, "Select all")
                        }
                    } else if (viewModel.hasAccess) {
                        IconButton(onClick = { viewModel.toggleSearch() }) { HeaderIcon(R.drawable.ic3d_search, "Search") }
                        IconButton(onClick = { viewModel.update { copy(grid = !grid) } }) {
                            HeaderIcon(if (preferences.grid) R.drawable.ic3d_list else R.drawable.ic3d_grid, "Change view")
                        }
                        IconButton(onClick = { showMenu = true }) { HeaderIcon(R.drawable.ic3d_options, "Options") }
                    }
                },
                bottomContent = {
                    Column {
                        if (viewModel.searching) {
                            TextField(
                                value = query,
                                onValueChange = { viewModel.search(it, viewModel.deepSearch) },
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp),
                                label = "Search files",
                                useLabelAsPlaceholder = true,
                                singleLine = true
                            )
                        }
                        BreadcrumbBar(
                            items = trail.map {
                                BreadcrumbItem(it.absolutePath, if (it == viewModel.root) rootLabel else it.name)
                            },
                            onItemClick = { position -> trail.getOrNull(position)?.let { viewModel.navigate(it) } }
                        )
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            filters.forEachIndexed { index, label ->
                                ActionCard(filterArt[index], label, selected = filter == index) { filter = index }
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (viewModel.hasAccess && !selecting) {
                FloatingActionButton(
                    onClick = { if (viewModel.clipboard != null) viewModel.paste() else showCreate = true },
                    modifier = Modifier.padding(bottom = bottom)
                ) {
                    Icon(
                        if (viewModel.clipboard != null) Icons.Filled.ContentPasteGlyph else Icons.Filled.AddGlyph,
                        if (viewModel.clipboard != null) "Paste" else "Create",
                        tint = MiuixTheme.colorScheme.onPrimary
                    )
                }
            }
        },
        popupHost = {}
    ) { padding ->
        Box {
        PageList(scrollBehavior, padding, bottom, { viewModel.loading }, { viewModel.refresh() }, motion) {
            if (!viewModel.hasAccess) {
                item { PermissionCard(viewModel) }
                return@PageList
            }
            if (viewModel.searching) {
                item {
                    SectionCard {
                        SwitchPreference(
                            checked = viewModel.deepSearch,
                            onCheckedChange = { viewModel.search(query, it) },
                            title = "Include subfolders"
                        )
                    }
                }
            }
            viewModel.clipboard?.let { clipboard ->
                item {
                    SectionCard {
                        BasicComponent(
                            title = "${clipboard.files.size} item(s) ready to ${if (clipboard.move) "move" else "copy"}",
                            summary = "Open the destination folder, then tap Paste",
                            endActions = {
                                IconButton(onClick = { viewModel.clearClipboard() }) {
                                    HeaderIcon(R.drawable.ic3d_close, "Cancel")
                                }
                            }
                        )
                    }
                }
            }
            if (listed.isEmpty()) {
                item { EmptyState(viewModel.loading, "No files") }
            }
            if (preferences.grid) {
                items(listed.chunked(3)) { row ->
                    TileRow(row.map { item ->
                        Tile(
                            title = item.name,
                            summary = when {
                                item.file in viewModel.selection -> "Selected"
                                item.isDirectory -> "${item.childCount} item(s)"
                                else -> Files.formatSize(item.size)
                            },
                            visual = { FileVisual(item, preferences.thumbnails, 72.dp) },
                            onLongClick = { hold(item) },
                            onClick = { open(item) }
                        )
                    })
                }
            } else {
                items(listed, key = { it.file.absolutePath }) { item ->
                    FileRow(
                        item = item,
                        thumbnails = preferences.thumbnails,
                        selected = if (selecting) item.file in viewModel.selection else null,
                        onClick = { open(item) },
                        onLongClick = { hold(item) },
                        favorite = item.file.absolutePath in viewModel.favorites
                    )
                }
            }
        }
        if (motion.stalled) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { InfiniteProgressIndicator() }
        }
        }
        ActionSheet(showMenu, "Options", { showMenu = false }) {
            SheetAction("New folder or file") {
                showMenu = false
                showCreate = true
            }
            SheetAction("Select all") {
                viewModel.select(visible.map { it.file })
                showMenu = false
            }
            val favorite = viewModel.directory.absolutePath in viewModel.favorites
            SheetAction(if (favorite) "Remove folder from favorites" else "Add folder to favorites") {
                viewModel.toggleFavorite(viewModel.directory)
                showMenu = false
            }
            SheetAction("Show hidden files", if (preferences.hidden) "On" else "Off") {
                viewModel.update { copy(hidden = !hidden) }
                showMenu = false
            }
            SortMode.entries.forEach { mode ->
                val current = mode == preferences.sort
                SheetAction(
                    "Sort by ${mode.label.lowercase()}",
                    if (current) (if (preferences.descending) "Reversed" else "Selected") else null
                ) {
                    viewModel.update { copy(sort = mode, descending = current && !descending) }
                    showMenu = false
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
private fun PermissionCard(viewModel: FileViewModel) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        val activity = context as? Activity
        if (result[permission] == false && activity?.shouldShowRequestPermissionRationale(permission) == false) {
            openPermissionSettings(context)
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
                    openPermissionSettings(context)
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
