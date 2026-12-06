package com.file.manager.v2.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.OpenRequest
import com.file.manager.v2.R
import com.file.manager.v2.access.Access
import com.file.manager.v2.data.Archives
import com.file.manager.v2.data.Category
import com.file.manager.v2.data.Files
import com.file.manager.v2.data.Markdown
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.window.WindowBottomSheet

private data class AppTarget(val label: String, val component: ComponentName, val icon: ImageBitmap)

private val types = listOf("Auto", "Text", "Image", "Audio", "Video", "Any")

private fun mimeFor(file: File, type: Int): String = when (type) {
    1 -> "text/plain"
    2 -> "image/*"
    3 -> "audio/*"
    4 -> "video/*"
    5 -> "*/*"
    else -> Files.mimeType(file)
}

private fun launchApp(context: Context, file: File, mime: String, component: ComponentName): Boolean =
    runCatching { context.startActivity(Files.viewIntent(context, file, mime).setComponent(component)) }.isSuccess

private fun queryApps(context: Context, file: File, mime: String): List<AppTarget> {
    val manager = context.packageManager
    return manager.queryIntentActivities(Files.viewIntent(context, file, mime), PackageManager.MATCH_DEFAULT_ONLY)
        .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
        .mapNotNull { info ->
            runCatching {
                val bitmap = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
                val drawable = info.loadIcon(manager)
                drawable.setBounds(0, 0, 144, 144)
                drawable.draw(Canvas(bitmap))
                AppTarget(
                    label = info.loadLabel(manager).toString(),
                    component = ComponentName(info.activityInfo.packageName, info.activityInfo.name),
                    icon = bitmap.asImageBitmap()
                )
            }.getOrNull()
        }
        .sortedBy { it.label.lowercase() }
}

@Composable
private fun RowScope.QuickAction(art: Int, label: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.weight(1f),
        colors = sheetCardColors(),
        pressFeedbackType = PressFeedbackType.Sink,
        showIndication = true,
        onClick = onClick
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            IconBadge(art, 30.dp)
            Text(label, Modifier.padding(top = 6.dp), fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun AppRow(app: AppTarget, selected: Boolean, onClick: () -> Unit) {
    val highlight = if (selected) MiuixTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
    Row(
        Modifier.fillMaxWidth().background(highlight).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(app.icon, null, Modifier.size(42.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(app.label, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                app.component.packageName,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Checkbox(state = if (selected) ToggleableState.On else ToggleableState.Off, onClick = onClick)
    }
}

@Composable
fun OpenWithSheet(viewModel: FileViewModel, edit: (File) -> Unit, preview: (File) -> Unit, photo: (File) -> Unit) {
    val context = LocalContext.current
    val request = viewModel.openRequest
    var shown by remember { mutableStateOf<OpenRequest?>(null) }
    var type by remember { mutableIntStateOf(0) }
    var apps by remember { mutableStateOf<List<AppTarget>?>(null) }
    var chosen by remember { mutableStateOf<ComponentName?>(null) }
    val dismiss = { viewModel.openRequest = null }
    val scope = rememberCoroutineScope()

    LaunchedEffect(request) {
        if (request == null) return@LaunchedEffect
        val saved = viewModel.defaultApp(request.file.extension)
        if (!request.choose && saved != null) {
            val component = ComponentName.unflattenFromString(saved.substringBefore('|'))
            val ready = viewModel.prepare(request.file)
            if (component != null && ready != null && launchApp(context, ready, saved.substringAfter('|'), component)) {
                viewModel.openRequest = null
                return@LaunchedEffect
            }
            viewModel.setDefaultApp(request.file.extension, null)
        }
        type = 0
        apps = null
        shown = request
    }

    val file = shown?.file
    val editable by produceState(false, shown) {
        value = false
        val target = shown?.file ?: return@produceState
        value = withContext(Dispatchers.IO) { Files.editable(target) }
    }

    LaunchedEffect(shown, type) {
        val target = shown?.file ?: return@LaunchedEffect
        apps = null
        chosen = null
        apps = withContext(Dispatchers.IO) {
            runCatching { queryApps(context, target, mimeFor(target, type)) }.getOrDefault(emptyList())
        }
    }

    fun open(target: File, keep: Boolean) {
        val component = chosen ?: return
        val mime = mimeFor(target, type)
        dismiss()
        scope.launch {
            val ready = viewModel.prepare(target) ?: return@launch
            if (!launchApp(context, ready, mime, component)) {
                viewModel.message = "Cannot open this file"
            } else if (keep) {
                viewModel.setDefaultApp(target.extension, "${component.flattenToString()}|$mime")
            }
        }
    }

    WindowBottomSheet(
        show = request != null && request === shown,
        title = "Open with",
        onDismissRequest = { dismiss() }
    ) {
        if (file == null) return@WindowBottomSheet
        val details = remember(file) { Files.item(file) }
        val temporary = file.absolutePath.startsWith(context.cacheDir.absolutePath)
        Column(Modifier.heightIn(max = 600.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(Modifier.fillMaxWidth(), colors = sheetCardColors()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    FileVisual(details, viewModel.preferences.thumbnails, 60.dp)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(file.name, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${file.extension.uppercase().ifEmpty { "FILE" }}  |  ${Files.formatSize(details.size)}",
                            Modifier.padding(top = 4.dp),
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        Text(
                            Files.formatDate(details.modified),
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickAction(R.drawable.ic3d_move, "Share") {
                    dismiss()
                    viewModel.share(context, listOf(file))
                }
                QuickAction(R.drawable.ic3d_copy, "Copy path") {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Path", file.absolutePath))
                    viewModel.message = "Path copied"
                    dismiss()
                }
                if (Category.of(file) == Category.Images && file.extension.lowercase() != "svg") {
                    QuickAction(R.drawable.ic3d_picture, "Preview") {
                        dismiss()
                        photo(file)
                    }
                }
                if (editable && !temporary && Markdown.supports(file)) {
                    QuickAction(R.drawable.ic3d_markdown, "Preview") {
                        dismiss()
                        preview(file)
                    }
                }
                if (editable && !temporary) {
                    QuickAction(R.drawable.ic3d_edit, "Edit text") {
                        dismiss()
                        edit(file)
                    }
                }
                if (Archives.browsable(file) && !Access.isElevated(file) && !temporary) {
                    QuickAction(R.drawable.ic3d_archive, "Extract") {
                        dismiss()
                        viewModel.openArchive(file)
                    }
                }
            }
            TabRowWithContour(tabs = types, selectedTabIndex = type, onTabSelected = { type = it })
            Card(Modifier.fillMaxWidth().weight(1f, fill = false), colors = sheetCardColors()) {
                val found = apps
                if (found.isNullOrEmpty()) {
                    EmptyState(found == null, "No apps found. Try another type.")
                } else {
                    Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                        found.forEach { app ->
                            AppRow(app, app.component == chosen) { chosen = app.component }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    text = "Just once",
                    onClick = { open(file, false) },
                    enabled = chosen != null,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "Always",
                    onClick = { open(file, true) },
                    enabled = chosen != null && file.extension.isNotEmpty() && !Archives.supports(file),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
