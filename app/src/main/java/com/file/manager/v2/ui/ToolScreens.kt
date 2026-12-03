package com.file.manager.v2.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack as ArrowBackGlyph
import androidx.compose.material.icons.filled.Check as CheckGlyph
import androidx.compose.material.icons.filled.Delete as DeleteGlyph
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.data.Category
import com.file.manager.v2.data.Files
import com.file.manager.v2.data.TrashEntry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar

@Composable
fun BackBar(
    title: String,
    scrollBehavior: ScrollBehavior,
    onBack: () -> Unit,
    subtitle: String = "",
    action: @Composable () -> Unit = {}
) {
    TopAppBar(
        title = title,
        subtitle = subtitle,
        scrollBehavior = scrollBehavior,
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBackGlyph, "Back") } },
        actions = { action() }
    )
}

@Composable
fun CollectionScreen(viewModel: FileViewModel, name: String, onBack: () -> Unit, edit: (File) -> Unit) {
    val context = LocalContext.current
    val scrollBehavior = MiuixScrollBehavior()
    val category = Category.entries.firstOrNull { it.name == name }
    val files = if (category == null) {
        viewModel.index?.large.orEmpty()
    } else {
        viewModel.index?.categories?.get(category).orEmpty()
    }
    var target by remember { mutableStateOf<File?>(null) }
    var showActions by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BackBar(
                title = category?.label ?: "Large files",
                subtitle = "${files.size} file(s), ${Files.formatSize(files.sumOf { it.size })}",
                scrollBehavior = scrollBehavior,
                onBack = onBack
            )
        }
    ) { padding ->
        PageList(scrollBehavior, padding, 0.dp, { viewModel.indexing }, { viewModel.refreshIndex() }) {
            if (files.isEmpty()) item { EmptyState(viewModel.indexing, "No files") }
            items(files, key = { it.file.absolutePath }) { item ->
                FileRow(
                    item = item,
                    thumbnails = viewModel.preferences.thumbnails,
                    selected = null,
                    onClick = {
                        runCatching { Files.open(context, item.file) }
                            .onFailure { viewModel.message = "Cannot open this file" }
                    },
                    onLongClick = {
                        target = item.file
                        showActions = true
                    }
                )
            }
        }
        FileActions(viewModel, listOfNotNull(target), showActions, { showActions = false }, edit)
    }
}

@Composable
fun RecycleBinScreen(viewModel: FileViewModel, onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    var target by remember { mutableStateOf<TrashEntry?>(null) }
    var showActions by remember { mutableStateOf(false) }
    var confirmEmpty by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.hasAccess) { viewModel.refreshTrash() }

    Scaffold(
        topBar = {
            BackBar(
                title = "Recycle bin",
                subtitle = "${viewModel.trash.size} item(s)",
                scrollBehavior = scrollBehavior,
                onBack = onBack
            ) {
                if (viewModel.trash.isNotEmpty()) {
                    IconButton(onClick = { confirmEmpty = true }) { Icon(Icons.Filled.DeleteGlyph, "Empty") }
                }
            }
        }
    ) { padding ->
        PageList(scrollBehavior, padding, 0.dp) {
            if (viewModel.trash.isEmpty()) item { EmptyState(false, "Recycle bin is empty") }
            items(viewModel.trash, key = { it.slot.absolutePath }) { entry ->
                SectionCard {
                    BasicComponent(
                        title = entry.origin.name,
                        summary = "${entry.origin.parent}  |  ${Files.formatDate(entry.deletedAt)}",
                        onClick = {
                            target = entry
                            showActions = true
                        }
                    )
                }
            }
        }
        ActionSheet(showActions, target?.origin?.name.orEmpty(), { showActions = false }) {
            SheetAction("Restore") {
                target?.let { viewModel.restore(it) }
                showActions = false
            }
            SheetAction("Delete permanently") {
                target?.let { viewModel.purge(listOf(it)) }
                showActions = false
            }
        }
        ConfirmDialog(
            show = confirmEmpty,
            title = "Empty recycle bin",
            summary = "All items will be permanently deleted.",
            confirm = "Empty",
            onConfirm = { viewModel.purge(viewModel.trash) },
            onDismiss = { confirmEmpty = false }
        )
    }
}

@Composable
fun EditorScreen(viewModel: FileViewModel, file: File, onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    val scope = rememberCoroutineScope()
    var confirmDiscard by remember { mutableStateOf(false) }
    val content = if (viewModel.draftFile == file) viewModel.draft else null
    val dirty = viewModel.draftFile == file && viewModel.draftChanged

    fun close() {
        viewModel.closeDraft()
        onBack()
    }

    fun leave() {
        if (dirty) confirmDiscard = true else close()
    }

    fun save(text: String) {
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { Files.writeText(file, text) } }
                .onSuccess {
                    viewModel.draftChanged = viewModel.draft != text
                    viewModel.message = "Saved"
                    viewModel.refresh()
                }
                .onFailure { viewModel.message = it.message }
        }
    }

    LaunchedEffect(file) {
        if (viewModel.draftFile == file) return@LaunchedEffect
        viewModel.closeDraft()
        withContext(Dispatchers.IO) { runCatching { Files.readText(file) } }
            .onSuccess {
                viewModel.draft = it
                viewModel.draftFile = file
            }
            .onFailure {
                viewModel.message = it.message
                onBack()
            }
    }

    BackHandler { leave() }

    Scaffold(
        topBar = {
            BackBar(
                title = file.name,
                subtitle = if (dirty) "Unsaved changes" else "",
                scrollBehavior = scrollBehavior,
                onBack = { leave() }
            ) {
                IconButton(onClick = { content?.let { save(it) } }, enabled = dirty) {
                    Icon(Icons.Filled.CheckGlyph, "Save")
                }
            }
        }
    ) { padding ->
        PageList(scrollBehavior, padding, 0.dp) {
            item {
                if (content == null) {
                    EmptyState(true, "")
                } else {
                    TextField(
                        value = content,
                        onValueChange = {
                            if (it != viewModel.draft) viewModel.draftChanged = true
                            viewModel.draft = it
                        },
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                }
            }
        }
        ConfirmDialog(
            show = confirmDiscard,
            title = "Discard changes",
            summary = "Your changes have not been saved.",
            confirm = "Discard",
            onConfirm = { close() },
            onDismiss = { confirmDiscard = false }
        )
    }
}
