package com.file.manager.v2.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.data.Files
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun PageList(
    scrollBehavior: ScrollBehavior,
    padding: PaddingValues,
    bottom: Dp,
    content: LazyListScope.() -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .scrollEndHaptic()
            .overScrollVertical()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = bottom + 88.dp),
        overscrollEffect = null,
        content = content
    )
}

@Composable
fun SectionCard(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
        content()
    }
}

@Composable
fun SheetAction(title: String, summary: String? = null, onClick: () -> Unit) {
    BasicComponent(title = title, summary = summary, onClick = onClick)
}

@Composable
fun ActionSheet(show: Boolean, title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    WindowBottomSheet(show = show, title = title, onDismissRequest = onDismiss) {
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Column { content() }
        }
    }
}

@Composable
private fun DialogButtons(confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(text = "Cancel", onClick = onDismiss, modifier = Modifier.weight(1f))
        TextButton(
            text = confirm,
            onClick = onConfirm,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.textButtonColorsPrimary()
        )
    }
}

@Composable
fun InputDialog(show: Boolean, title: String, initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(initial) }
    LaunchedEffect(show) { if (show) value = initial }
    WindowDialog(show = show, title = title, onDismissRequest = onDismiss) {
        Column {
            TextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.padding(bottom = 16.dp),
                label = "Name",
                singleLine = true
            )
            DialogButtons(
                confirm = "OK",
                onConfirm = {
                    if (value.isNotBlank()) {
                        onConfirm(value.trim())
                        onDismiss()
                    }
                },
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
fun DeleteDialog(viewModel: FileViewModel, show: Boolean, onDismiss: () -> Unit) {
    WindowDialog(
        show = show,
        title = "Delete",
        summary = "Permanently delete ${viewModel.selection.size} selected item(s)?",
        onDismissRequest = onDismiss
    ) {
        DialogButtons(
            confirm = "Delete",
            onConfirm = {
                viewModel.delete(viewModel.selection.toList())
                onDismiss()
            },
            onDismiss = onDismiss
        )
    }
}

@Composable
fun BusyDialog(show: Boolean) {
    WindowDialog(show = show, title = "Please wait") {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            InfiniteProgressIndicator()
        }
    }
}

@Composable
fun SelectionSheet(viewModel: FileViewModel, show: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val selected = viewModel.selection.toList()
    val single = selected.singleOrNull()
    var renaming by remember { mutableStateOf<File?>(null) }
    var details by remember { mutableStateOf<File?>(null) }
    var lastRenaming by remember { mutableStateOf<File?>(null) }
    var lastDetails by remember { mutableStateOf<File?>(null) }
    var size by remember { mutableStateOf("Calculating") }

    LaunchedEffect(details) {
        val file = details ?: return@LaunchedEffect
        size = "Calculating"
        size = withContext(Dispatchers.IO) { Files.formatSize(Files.totalSize(file)) }
    }

    ActionSheet(show, "${selected.size} selected", onDismiss) {
        if (single != null) {
            SheetAction("Rename") {
                lastRenaming = single
                renaming = single
                onDismiss()
            }
            SheetAction("Details") {
                lastDetails = single
                details = single
                onDismiss()
            }
        }
        if (selected.any { it.isFile }) {
            SheetAction("Share") {
                runCatching { Files.share(context, selected) }
                    .onFailure { viewModel.message = "Cannot share these files" }
                onDismiss()
            }
        }
        SheetAction("Compress to ZIP") {
            viewModel.zip(selected)
            onDismiss()
        }
        if (single != null && single.extension.equals("zip", ignoreCase = true)) {
            SheetAction("Extract here") {
                viewModel.unzip(single)
                onDismiss()
            }
        }
    }

    InputDialog(
        show = renaming != null,
        title = "Rename",
        initial = lastRenaming?.name.orEmpty(),
        onConfirm = { name -> lastRenaming?.let { viewModel.rename(it, name) } },
        onDismiss = { renaming = null }
    )

    WindowDialog(show = details != null, title = "Details", onDismissRequest = { details = null }) {
        Column {
            lastDetails?.let {
                BasicComponent(title = "Name", summary = it.name)
                BasicComponent(title = "Path", summary = it.absolutePath)
                BasicComponent(title = "Size", summary = size)
                BasicComponent(title = "Modified", summary = Files.formatDate(it.lastModified()))
            }
            TextButton(text = "Close", onClick = { details = null }, modifier = Modifier.fillMaxWidth())
        }
    }
}
