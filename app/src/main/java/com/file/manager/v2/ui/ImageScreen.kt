package com.file.manager.v2.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.drawable.AnimatedImageDrawable
import android.media.ExifInterface
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.file.manager.v2.FileViewModel
import com.file.manager.v2.data.Files
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val LIMIT = 4096

private fun decode(file: File): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > LIMIT) sample *= 2
    val bitmap = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return@runCatching null
    val degrees = when (
        ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    ) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) {
        bitmap
    } else {
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
    }
}.getOrNull()

private class Picture(val bitmap: ImageBitmap?, val animation: AnimatedImageDrawable?, val width: Int, val height: Int)

private fun animated(file: File): Picture? {
    if (file.extension.lowercase() !in setOf("gif", "webp")) return null
    return runCatching {
        val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
            var sample = 1
            while (max(info.size.width, info.size.height) / sample > 1600) sample *= 2
            if (sample > 1) decoder.setTargetSampleSize(sample)
        }
        if (drawable is AnimatedImageDrawable) {
            drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            Picture(null, drawable, drawable.intrinsicWidth, drawable.intrinsicHeight)
        } else {
            null
        }
    }.getOrNull()
}

@Composable
fun ImageScreen(viewModel: FileViewModel, file: File, onBack: () -> Unit) {
    val scrollBehavior = MiuixScrollBehavior()
    val loaded by produceState<Pair<Picture?, Boolean>>(null to false, file) {
        val ready = viewModel.prepare(file)
        val picture = ready?.let { source ->
            withContext(Dispatchers.IO) {
                animated(source) ?: decode(source)?.let { Picture(it.asImageBitmap(), null, it.width, it.height) }
            }
        }
        value = picture to true
    }
    val picture = loaded.first
    var playing by remember(file) { mutableStateOf(true) }
    Scaffold(
        topBar = {
            BackBar(
                title = file.name,
                subtitle = if (picture == null) "" else "${picture.width} x ${picture.height}  |  ${Files.formatSize(file.length())}",
                scrollBehavior = scrollBehavior,
                onBack = onBack
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()), contentAlignment = Alignment.Center) {
            when {
                picture?.bitmap != null -> Zoomable(null) {
                    Image(picture.bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
                picture?.animation != null -> {
                    val animation = picture.animation
                    DisposableEffect(animation, playing) {
                        if (playing) animation.start() else animation.stop()
                        onDispose { animation.stop() }
                    }
                    Zoomable({ playing = !playing }) {
                        AndroidView(
                            factory = { context ->
                                ImageView(context).apply {
                                    scaleType = ImageView.ScaleType.FIT_CENTER
                                    setImageDrawable(animation)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Text(
                        if (playing) "Tap to pause" else "Paused, tap to play",
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                    )
                }
                loaded.second -> Text("Cannot preview this image", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                else -> EmptyState(true, "")
            }
        }
    }
}

@Composable
private fun Zoomable(onTap: (() -> Unit)?, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    fun limit(value: Offset, zoom: Float): Offset {
        val x = box.width * (zoom - 1f) / 2f
        val y = box.height * (zoom - 1f) / 2f
        return Offset(value.x.coerceIn(-x, x), value.y.coerceIn(-y, y))
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(onTap) {
                detectTapGestures(
                    onTap = { onTap?.invoke() },
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 8f)
                    offset = if (scale == 1f) Offset.Zero else limit(offset + pan * scale, scale)
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
    ) { content() }
}
