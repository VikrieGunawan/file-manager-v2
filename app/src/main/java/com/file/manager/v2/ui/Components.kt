package com.file.manager.v2.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.access.Access
import com.file.manager.v2.data.Archives
import com.file.manager.v2.data.FileItem
import com.file.manager.v2.data.Files
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun PageList(
    scrollBehavior: ScrollBehavior,
    padding: PaddingValues,
    bottom: Dp,
    refreshing: () -> Boolean = { false },
    onRefresh: (() -> Unit)? = null,
    motion: FolderMotion? = null,
    content: LazyListScope.() -> Unit
) {
    val listState = motion?.state ?: rememberLazyListState()
    val contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = bottom + 88.dp)
    val list: @Composable () -> Unit = {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = motion?.alpha?.value ?: 1f }
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = contentPadding,
            overscrollEffect = null,
            content = content
        )
    }
    if (onRefresh == null) {
        list()
        return
    }
    var pulled by remember { mutableStateOf(false) }
    val busy by rememberUpdatedState(refreshing)
    LaunchedEffect(pulled) {
        if (pulled) {
            onRefresh()
            delay(500)
            snapshotFlow { busy() }.first { !it }
            pulled = false
        }
    }
    PullToRefresh(
        isRefreshing = pulled,
        onRefresh = { pulled = true },
        topAppBarScrollBehavior = scrollBehavior,
        contentPadding = contentPadding
    ) { list() }
}

@Composable
fun SectionCard(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp)) {
        content()
    }
}

data class Tile(
    val title: String,
    val summary: String,
    val visual: @Composable () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit
)

@Composable
fun TileRow(tiles: List<Tile>, columns: Int = 3) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        tiles.forEach { tile ->
            Card(
                modifier = Modifier.weight(1f),
                pressFeedbackType = PressFeedbackType.Sink,
                showIndication = true,
                onClick = tile.onClick,
                onLongPress = tile.onLongClick
            ) {
                Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    tile.visual()
                    Text(
                        tile.title,
                        Modifier.padding(top = 8.dp),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        tile.summary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
            }
        }
        repeat(columns - tiles.size) { Spacer(Modifier.weight(1f)) }
    }
}

fun describe(item: FileItem): String {
    val detail = if (item.isDirectory) "${item.childCount} item(s)" else Files.formatSize(item.size)
    return "$detail  |  ${Files.formatDate(item.modified)}"
}

@Composable
fun FileRow(
    item: FileItem,
    thumbnails: Boolean,
    selected: Boolean?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    favorite: Boolean = false
) {
    SectionCard {
        BasicComponent(
            modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
            title = item.name,
            summary = describe(item) + if (favorite) "  |  Favorite" else "",
            startAction = { Box(Modifier.padding(end = 4.dp)) { FileVisual(item, thumbnails) } },
            endActions = {
                if (selected != null) Checkbox(state = ToggleableState(selected), onClick = onClick)
            }
        )
    }
}

@Composable
fun EmptyState(loading: Boolean, text: String) {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        if (loading) InfiniteProgressIndicator() else Text(text)
    }
}

@Composable
fun sheetCardColors(): CardColors {
    val background = MiuixTheme.colorScheme.background
    val color = if (background.luminance() > 0.5f) lerp(background, Color.Black, 0.06f) else lerp(background, Color.White, 0.12f)
    return CardDefaults.defaultColors(color = color)
}

@Composable
fun SheetAction(title: String, summary: String? = null, onClick: () -> Unit) {
    BasicComponent(title = title, summary = summary, onClick = onClick)
}

@Composable
fun ActionSheet(show: Boolean, title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    WindowBottomSheet(show = show, title = title, onDismissRequest = onDismiss) {
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp), colors = sheetCardColors()) {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) { content() }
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
fun ConfirmDialog(show: Boolean, title: String, summary: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    WindowDialog(show = show, title = title, summary = summary, onDismissRequest = onDismiss) {
        DialogButtons(confirm, { onConfirm(); onDismiss() }, onDismiss)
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
fun GlobalDialogs(viewModel: FileViewModel) {
    val pending = viewModel.pendingDelete
    var count by remember { mutableStateOf(0) }
    LaunchedEffect(pending) { if (pending != null) count = pending.size }
    var recycle by remember { mutableStateOf(true) }
    LaunchedEffect(pending) { if (pending != null) recycle = viewModel.recycles(pending) }
    ConfirmDialog(
        show = pending != null,
        title = if (recycle) "Move to recycle bin" else "Delete permanently",
        summary = "$count item(s) will be ${if (recycle) "moved to the recycle bin" else "permanently deleted"}.",
        confirm = "Delete",
        onConfirm = { pending?.let { viewModel.delete(it) } },
        onDismiss = { viewModel.pendingDelete = null }
    )
    WindowDialog(show = viewModel.busy, title = "Please wait") {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { InfiniteProgressIndicator() }
    }
}

@Composable
fun FileActions(
    viewModel: FileViewModel,
    files: List<File>,
    show: Boolean,
    onDismiss: () -> Unit,
    onEdit: (File) -> Unit,
    onSelect: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val single = files.singleOrNull()
    var renaming by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<File?>(null) }
    var size by remember { mutableStateOf("Calculating") }
    var checksum by remember { mutableStateOf<String?>(null) }
    var hashing by remember { mutableStateOf(false) }

    LaunchedEffect(details, target) {
        val file = target ?: return@LaunchedEffect
        if (!details) return@LaunchedEffect
        size = "Calculating"
        size = withContext(Dispatchers.IO) { Files.formatSize(Files.totalSize(file)) }
    }
    LaunchedEffect(hashing, details) {
        val file = target ?: return@LaunchedEffect
        if (hashing && details) {
            checksum = "Calculating"
            checksum = withContext(Dispatchers.IO) {
                runCatching { Files.checksum(file) }.getOrDefault("Unavailable")
            }
            hashing = false
        }
    }

    val editable by produceState(false, single, show) {
        value = false
        val file = single
        if (show && file != null) value = withContext(Dispatchers.IO) { file.isFile && Files.editable(file) }
    }

    val act: (() -> Unit) -> Unit = { block ->
        onDismiss()
        block()
    }

    ActionSheet(show, single?.name ?: "${files.size} selected", onDismiss) {
        val extractable = single != null && Archives.browsable(single) && !Access.isElevated(single)
        if (single != null && extractable) {
            SheetAction("Extract") { act { viewModel.openArchive(single) } }
        }
        if (onSelect != null) SheetAction("Select") { act(onSelect) }
        if (single != null) {
            if (single.isFile) {
                SheetAction("Open with") {
                    act {
                        viewModel.openFile(single, choose = true)
                    }
                }
                if (editable) SheetAction("Edit as text") { act { onEdit(single) } }
            } else {
                val favorite = single.absolutePath in viewModel.favorites
                SheetAction(if (favorite) "Remove from favorites" else "Add to favorites") {
                    act { viewModel.toggleFavorite(single) }
                }
            }
            SheetAction("Rename") { act { target = single; renaming = true } }
            SheetAction("Details") { act { target = single; checksum = null; details = true } }
            SheetAction("Copy path") {
                act {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Path", single.absolutePath))
                    viewModel.message = "Path copied"
                }
            }
        }
        SheetAction("Copy") { act { viewModel.copy(files, move = false) } }
        SheetAction("Move") { act { viewModel.copy(files, move = true) } }
        SheetAction("Duplicate") { act { viewModel.duplicate(files) } }
        if (files.any { it.isFile }) {
            SheetAction("Share") { act { viewModel.share(context, files) } }
        }
        SheetAction("Compress to ZIP") { act { viewModel.zip(files) } }
        SheetAction("Delete") { act { viewModel.requestDelete(files) } }
    }

    InputDialog(
        show = renaming,
        title = "Rename",
        initial = target?.name.orEmpty(),
        onConfirm = { name -> target?.let { viewModel.rename(it, name) } },
        onDismiss = { renaming = false }
    )

    WindowDialog(show = details, title = "Details", onDismissRequest = { details = false }) {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
            target?.let {
                BasicComponent(title = "Name", summary = it.name)
                BasicComponent(title = "Path", summary = it.absolutePath)
                BasicComponent(title = "Size", summary = size)
                BasicComponent(title = "Modified", summary = Files.formatDate(it.lastModified()))
                if (it.isFile) {
                    BasicComponent(
                        title = "SHA-256",
                        summary = checksum ?: "Tap to calculate",
                        onClick = { hashing = true }
                    )
                }
            }
            TextButton(text = "Close", onClick = { details = false }, modifier = Modifier.fillMaxWidth())
        }
    }
}

fun openPermissionSettings(context: Context) {
    val address = Uri.parse("package:${context.packageName}")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, address))
        }.onFailure {
            context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    } else {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, address))
    }
}

class Frozen<T>(var value: T)

class FolderMotion(
    val state: LazyListState,
    val alpha: Animatable<Float, AnimationVector1D>,
    val stalled: Boolean,
    val transitioning: Boolean
)

@Composable
fun ActionCard(
    art: Int,
    label: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    colors: CardColors = CardDefaults.defaultColors(),
    onClick: () -> Unit
) {
    val accent = MiuixTheme.colorScheme.primary
    Card(
        modifier = modifier,
        colors = if (selected) CardDefaults.defaultColors(color = accent.copy(alpha = 0.16f)) else colors,
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
        onClick = onClick
    ) {
        Column(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconBadge(art, 30.dp)
            Text(
                label,
                Modifier.padding(top = 6.dp),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else null,
                color = if (selected) accent else MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun rememberFolderMotion(
    key: String,
    memory: MutableMap<String, IntArray>,
    scrollBehavior: ScrollBehavior,
    crossfade: Boolean,
    ready: () -> Boolean
): FolderMotion {
    val state = rememberLazyListState()
    val alpha = remember { Animatable(1f) }
    var settled by remember { mutableStateOf<String?>(null) }
    var stalled by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(key)
    val loaded by rememberUpdatedState(ready)

    LaunchedEffect(key) {
        stalled = false
        if (settled == null) {
            alpha.snapTo(1f)
        } else if (crossfade) {
            alpha.animateTo(0f, tween(110))
        } else {
            alpha.snapTo(0f)
        }
        val waiting = launch {
            delay(300)
            stalled = true
        }
        snapshotFlow { loaded() }.first { it }
        waiting.cancel()
        stalled = false
        val saved = memory[key]?.copyOf()
        val moved = saved != null && (saved[0] > 0 || saved[1] > 0)
        settled = key
        withFrameNanos { }
        scrollBehavior.state.heightOffset = if (moved) scrollBehavior.state.heightOffsetLimit else 0f
        state.scrollToItem(saved?.get(0) ?: 0, saved?.get(1) ?: 0)
        alpha.animateTo(1f, tween(240))
    }

    LaunchedEffect(state) {
        snapshotFlow { Triple(settled == current, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
            .collect { (active, index, offset) -> if (active) memory[current] = intArrayOf(index, offset) }
    }
    return FolderMotion(state, alpha, stalled, settled != null && settled != key)
}
