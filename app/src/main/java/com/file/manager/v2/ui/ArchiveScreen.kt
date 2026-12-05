package com.file.manager.v2.ui

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.file.manager.v2.ArchiveSession
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.R
import com.file.manager.v2.data.ArchiveInfo
import com.file.manager.v2.data.ArchiveItem
import com.file.manager.v2.data.Archives
import com.file.manager.v2.data.Conflict
import com.file.manager.v2.data.FileItem
import com.file.manager.v2.data.Files
import java.io.File
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val cardModifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp)

@Composable
private fun ArchiveArt(art: Int, size: Int = 44) {
    Box(Modifier.padding(end = 4.dp)) { IconBadge(art, size.dp) }
}

@Composable
private fun Overview(file: File, info: ArchiveInfo?) {
    SectionCard {
        BasicComponent(
            title = file.name,
            summary = listOfNotNull(
                info?.format?.ifEmpty { null } ?: file.extension.uppercase(),
                Files.formatSize(Archives.parts(file).sumOf { it.length() }),
                info?.takeIf { it.parts > 1 }?.let { "${it.parts} parts" },
                info?.takeIf { it.encrypted }?.let { "Password protected" }
            ).joinToString("  |  "),
            startAction = { ArchiveArt(R.drawable.ic3d_archive, 56) }
        )
        if (info != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                val files = info.items.filter { !it.directory }
                listOf(
                    files.size.toString() to "Files",
                    info.items.count { it.directory }.toString() to "Folders",
                    Files.formatSize(files.sumOf { it.size }) to "Unpacked"
                ).forEach { (value, label) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.primary)
                        Text(label, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
            }
        }
    }
}

@Composable
private fun Status(viewModel: FileViewModel, session: ArchiveSession, target: File) {
    val progress = session.progress
    val outcome = session.outcome.takeIf { session.file == target }
    if (progress != null) {
        val fraction = if (progress.total > 0) (progress.done.toFloat() / progress.total).coerceIn(0f, 1f) else null
        Card(cardModifier) {
            BasicComponent(
                title = (if (progress.testing) "Testing " else "Extracting ") + session.file?.name.orEmpty(),
                summary = progress.name.ifEmpty { "Preparing" }
            )
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                LinearProgressIndicator(progress = fraction)
                Text(
                    "${Files.formatSize(progress.done)} of ${Files.formatSize(progress.total)}" +
                        fraction?.let { "  |  ${(it * 100).toInt()}%" }.orEmpty(),
                    Modifier.padding(vertical = 10.dp),
                    fontSize = 13.sp
                )
                TextButton(text = "Cancel", onClick = { session.cancel() }, modifier = Modifier.fillMaxWidth())
            }
        }
    } else if (outcome != null) {
        Card(cardModifier) {
            BasicComponent(
                title = if (outcome.success) "Completed" else "Not completed",
                summary = outcome.message,
                startAction = { ArchiveArt(if (outcome.success) R.drawable.ic3d_select else R.drawable.ic3d_info) }
            )
            outcome.folder?.let { folder ->
                TextButton(
                    text = "Open folder",
                    onClick = { viewModel.openFolder(folder) },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)
                )
            }
        }
    }
}

@Composable
fun ArchiveScreen(viewModel: FileViewModel, target: File, extract: Boolean, onBack: () -> Unit) {
    val session = viewModel.archive
    val scrollBehavior = MiuixScrollBehavior()
    var folder by remember(target) { mutableStateOf("") }
    var selected by remember(target) { mutableStateOf(emptySet<String>()) }
    var query by remember(target) { mutableStateOf("") }
    var place by remember { mutableIntStateOf(0) }
    var conflict by remember { mutableStateOf(Conflict.Rename) }
    var removeArchive by remember { mutableStateOf(false) }
    var reveal by remember { mutableStateOf(false) }
    // Menekan arsip = masuk isi (browse); Extract dari popup menempatkan
    // layar ini langsung pada mode ekstraksi.
    var extractMode by remember(target) { mutableStateOf(extract) }

    LaunchedEffect(target, viewModel.hasAccess) {
        if (viewModel.hasAccess) session.open(target)
    }
    LaunchedEffect(session.progress == null) {
        if (session.progress == null && session.file != target && viewModel.hasAccess) session.open(target)
    }

    val mine = session.file == target
    val info = session.info.takeIf { mine }
    val error = session.error.takeIf { mine }
    val running = session.progress != null
    val tree = remember(info) { info?.let { Archives.tree(it.items) }.orEmpty() }
    val shown = remember(info, tree, folder, query) {
        if (query.isBlank()) {
            tree[folder].orEmpty()
        } else {
            info?.items.orEmpty().filter { !it.directory && it.name.contains(query, ignoreCase = true) }.take(500)
        }
    }

    fun toggle(path: String) {
        selected = if (path in selected) {
            selected - path
        } else {
            selected.filterNot { it.startsWith("$path/") }.toSet() + path
        }
    }

    fun run(testing: Boolean) {
        val parent = target.parentFile ?: return
        val destination = when {
            testing -> null
            place == 2 -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            else -> parent
        }
        session.start(destination, place == 0 && !testing, selected, conflict, removeArchive)
    }

    BackHandler(enabled = folder.isNotEmpty()) { folder = folder.substringBeforeLast('/', "") }

    Scaffold(
        topBar = {
            BackBar(
                title = target.name,
                subtitle = if (extractMode) "Extract" else folder.ifEmpty { "Contents" },
                scrollBehavior = scrollBehavior,
                onBack = onBack
            ) {
                if (info != null && !running && !extractMode) {
                    IconButton(onClick = { extractMode = true }) { HeaderIcon(R.drawable.ic3d_archive, "Extract") }
                }
            }
        },
        bottomBar = {
            if (info != null && !running && extractMode) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(MiuixTheme.colorScheme.surface)
                        .navigationBarsPadding()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(text = "Test", onClick = { run(true) }, modifier = Modifier.weight(1f))
                    TextButton(
                        text = if (selected.isEmpty()) "Extract all" else "Extract (${selected.size})",
                        onClick = { run(false) },
                        enabled = info.items.isNotEmpty(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        modifier = Modifier.weight(2f)
                    )
                }
            }
        }
    ) { padding ->
        PageList(scrollBehavior, padding, padding.calculateBottomPadding()) {
            item { Overview(target, info) }
            item { Status(viewModel, session, target) }
            if (!viewModel.hasAccess) {
                item { EmptyState(false, "Storage permission required") }
            } else if (mine && session.loading) {
                item { EmptyState(true, "") }
            }
            if (error != null) {
                item {
                    SectionCard {
                        BasicComponent(
                            title = "Cannot open this archive",
                            summary = error,
                            startAction = { ArchiveArt(R.drawable.ic3d_info) }
                        )
                    }
                }
            }
            val locked = info?.encrypted == true || error?.contains("password", ignoreCase = true) == true
            if (locked && Archives.acceptsPassword(target)) {
                item {
                    SectionHeader(R.drawable.ic3d_lock, "Password")
                    TextField(
                        value = session.password,
                        onValueChange = { session.password = it },
                        label = "Password",
                        singleLine = true,
                        visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)
                    )
                    SectionCard {
                        SwitchPreference(checked = reveal, onCheckedChange = { reveal = it }, title = "Show password")
                        if (error != null) BasicComponent(title = "Try again", onClick = { session.load() })
                    }
                }
            }
            if (info != null) {
                item {
                    SectionHeader(R.drawable.ic3d_list, "Contents")
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        label = "Search in archive",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)
                    )
                    SectionCard {
                        BasicComponent(
                            title = if (folder.isEmpty()) "Top level" else folder,
                            summary = if (selected.isEmpty()) "Nothing selected, all will be extracted" else "${selected.size} selected"
                        )
                        Row(
                            Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                text = "Up",
                                onClick = { folder = folder.substringBeforeLast('/', "") },
                                enabled = folder.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                text = "Select all",
                                onClick = { shown.filterNot { Archives.included(it.path, selected) && selected.isNotEmpty() }.forEach { toggle(it.path) } },
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                text = "Clear",
                                onClick = { selected = emptySet() },
                                enabled = selected.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                if (shown.isEmpty()) item { EmptyState(false, "No items") }
                items(shown.distinctBy { it.path }, key = { it.path }) { entry ->
                    val checked = selected.isNotEmpty() && Archives.included(entry.path, selected)
                    val inherited = checked && entry.path !in selected
                    EntryRow(
                        entry = entry,
                        children = tree[entry.path]?.size ?: 0,
                        location = if (query.isBlank()) "" else entry.parent,
                        checked = checked,
                        enabled = !inherited,
                        onToggle = { toggle(entry.path) },
                        onClick = {
                            if (entry.directory) {
                                folder = entry.path
                                query = ""
                            } else if (!inherited) {
                                toggle(entry.path)
                            }
                        }
                    )
                }
                if (extractMode) {
                    item {
                        SectionHeader(R.drawable.ic3d_folder_open, "Destination")
                        SectionCard {
                            OverlayDropdownPreference(
                                items = listOf("New folder", "Same folder", "Download folder"),
                                selectedIndex = place,
                                title = "Extract to",
                                summary = if (place == 0) Archives.baseName(target) else null,
                                onSelectedIndexChange = { place = it }
                            )
                            OverlayDropdownPreference(
                                items = Conflict.entries.map { it.label },
                                selectedIndex = conflict.ordinal,
                                title = "If a file exists",
                                onSelectedIndexChange = { conflict = Conflict.entries[it] }
                            )
                            SwitchPreference(
                                checked = removeArchive,
                                onCheckedChange = { removeArchive = it },
                                title = "Delete archive afterwards",
                                summary = "Only after everything is extracted"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryRow(
    entry: ArchiveItem,
    children: Int,
    location: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit
) {
    BasicComponent(
        title = entry.name,
        summary = listOfNotNull(
            if (entry.directory) "$children item(s)" else null,
            Files.formatSize(entry.size),
            if (entry.encrypted) "Locked" else null,
            location.ifEmpty { null }
        ).joinToString("  |  "),
        startAction = {
            Box(Modifier.padding(end = 4.dp)) {
                FileVisual(FileItem(File(entry.name), entry.name, entry.directory, entry.size, entry.modified, children), false, 40.dp)
            }
        },
        endActions = {
            Checkbox(
                state = if (checked) ToggleableState.On else ToggleableState.Off,
                onClick = onToggle,
                enabled = enabled
            )
        },
        onClick = onClick
    )
}
