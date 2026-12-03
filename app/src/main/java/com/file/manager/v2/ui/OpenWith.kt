package com.file.manager.v2.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.OpenRequest
import com.file.manager.v2.data.Files
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.preference.SwitchPreference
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
fun OpenWithSheet(viewModel: FileViewModel, edit: (File) -> Unit) {
    val context = LocalContext.current
    val request = viewModel.openRequest
    var shown by remember { mutableStateOf<OpenRequest?>(null) }
    var type by remember { mutableIntStateOf(0) }
    var remembered by remember { mutableStateOf(false) }
    var apps by remember { mutableStateOf<List<AppTarget>?>(null) }
    val dismiss = { viewModel.openRequest = null }

    LaunchedEffect(request) {
        if (request == null) return@LaunchedEffect
        val saved = viewModel.defaultApp(request.file.extension)
        if (!request.choose && saved != null) {
            val component = ComponentName.unflattenFromString(saved.substringBefore('|'))
            if (component != null && launchApp(context, request.file, saved.substringAfter('|'), component)) {
                viewModel.openRequest = null
                return@LaunchedEffect
            }
            viewModel.setDefaultApp(request.file.extension, null)
        }
        type = 0
        remembered = false
        apps = null
        shown = request
    }

    val file = shown?.file

    LaunchedEffect(shown, type) {
        val target = shown?.file ?: return@LaunchedEffect
        apps = null
        apps = withContext(Dispatchers.IO) {
            runCatching { queryApps(context, target, mimeFor(target, type)) }.getOrDefault(emptyList())
        }
    }

    WindowBottomSheet(
        show = request != null && request === shown,
        title = "Open with",
        onDismissRequest = { dismiss() }
    ) {
        if (file == null) return@WindowBottomSheet
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                BasicComponent(
                    title = file.name,
                    summary = "${Files.formatSize(file.length())}  |  ${Files.mimeType(file)}",
                    startAction = {
                        Box(Modifier.padding(end = 4.dp)) {
                            FileVisual(Files.item(file), viewModel.preferences.thumbnails, 52.dp)
                        }
                    }
                )
            }
            TabRow(tabs = types, selectedTabIndex = type, onTabSelected = { type = it })
            SmallTitle("Apps")
            val found = apps
            if (found.isNullOrEmpty()) {
                EmptyState(found == null, "No apps found. Try another type.")
            } else {
                found.chunked(4).forEach { row ->
                    TileRow(
                        row.map { app ->
                            Tile(
                                title = app.label,
                                summary = "Open",
                                visual = { Image(app.icon, null, Modifier.size(46.dp)) },
                                onClick = {
                                    val mime = mimeFor(file, type)
                                    if (launchApp(context, file, mime, app.component)) {
                                        if (remembered) {
                                            viewModel.setDefaultApp(
                                                file.extension,
                                                "${app.component.flattenToString()}|$mime"
                                            )
                                        }
                                        dismiss()
                                    } else {
                                        viewModel.message = "Cannot open this file"
                                    }
                                }
                            )
                        },
                        columns = 4
                    )
                }
            }
            Card(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                if (file.extension.isNotEmpty()) {
                    SwitchPreference(
                        checked = remembered,
                        onCheckedChange = { remembered = it },
                        title = "Always use for .${file.extension.lowercase()}"
                    )
                }
                if (file.length() <= 256 * 1024) {
                    SheetAction("Built-in text editor") {
                        dismiss()
                        edit(file)
                    }
                }
                if (file.extension.equals("zip", ignoreCase = true)) {
                    SheetAction("Extract here") {
                        dismiss()
                        viewModel.unzip(file)
                    }
                }
                SheetAction("Share") {
                    dismiss()
                    runCatching { Files.share(context, listOf(file)) }
                        .onFailure { viewModel.message = "Cannot share this file" }
                }
            }
        }
    }
}
