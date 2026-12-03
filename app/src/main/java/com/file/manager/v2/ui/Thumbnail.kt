package com.file.manager.v2.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile as InsertDriveFileGlyph
import androidx.compose.material.icons.filled.Android as AndroidGlyph
import androidx.compose.material.icons.filled.Description as DescriptionGlyph
import androidx.compose.material.icons.filled.Folder as FolderGlyph
import androidx.compose.material.icons.filled.FolderZip as FolderZipGlyph
import androidx.compose.material.icons.filled.Image as ImageGlyph
import androidx.compose.material.icons.filled.Movie as MovieGlyph
import androidx.compose.material.icons.filled.MusicNote as MusicNoteGlyph
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.file.manager.v2.data.Category
import com.file.manager.v2.data.FileItem
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon

private const val EDGE = 192

object Thumbnails {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun clear() = cache.evictAll()

    fun load(context: Context, file: File): Bitmap? {
        val key = "${file.absolutePath}:${file.lastModified()}"
        cache.get(key)?.let { return it }
        val bitmap = runCatching {
            when (Category.of(file)) {
                Category.Images -> image(file)
                Category.Videos -> video(file)
                Category.Apps -> app(context, file)
                else -> null
            }
        }.getOrNull() ?: return null
        cache.put(key, bitmap)
        return bitmap
    }

    private fun image(file: File): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        var sample = 1
        while (maxOf(options.outWidth, options.outHeight) / (sample * 2) >= EDGE) sample *= 2
        return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun video(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, EDGE, EDGE)
        } finally {
            retriever.release()
        }
    }

    private fun app(context: Context, file: File): Bitmap? {
        val manager = context.packageManager
        val info = manager.getPackageArchiveInfo(file.absolutePath, 0)?.applicationInfo ?: return null
        info.sourceDir = file.absolutePath
        info.publicSourceDir = file.absolutePath
        val drawable = info.loadIcon(manager)
        val bitmap = Bitmap.createBitmap(EDGE, EDGE, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, EDGE, EDGE)
        drawable.draw(Canvas(bitmap))
        return bitmap
    }
}

fun categoryStyle(category: Category?): Pair<ImageVector, Color> = when (category) {
    Category.Images -> Icons.Filled.ImageGlyph to Color(0xFF2E9BFF)
    Category.Videos -> Icons.Filled.MovieGlyph to Color(0xFFFF5A5F)
    Category.Audio -> Icons.Filled.MusicNoteGlyph to Color(0xFFA066FF)
    Category.Documents -> Icons.Filled.DescriptionGlyph to Color(0xFF22B573)
    Category.Apps -> Icons.Filled.AndroidGlyph to Color(0xFF14B8A6)
    Category.Archives -> Icons.Filled.FolderZipGlyph to Color(0xFFFF9F1C)
    null -> Icons.AutoMirrored.Filled.InsertDriveFileGlyph to Color(0xFF8A8F99)
}

@Composable
fun IconBadge(icon: ImageVector, color: Color, size: Dp = 44.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, Modifier.size(size / 2), tint = color)
    }
}

@Composable
fun FileVisual(item: FileItem, thumbnails: Boolean, size: Dp = 44.dp) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, item.file, item.modified, thumbnails) {
        value = if (thumbnails && !item.isDirectory) {
            withContext(Dispatchers.IO) { Thumbnails.load(context, item.file)?.asImageBitmap() }
        } else {
            null
        }
    }
    val bitmap = image
    if (bitmap != null) {
        Image(bitmap, null, Modifier.size(size).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
    } else if (item.isDirectory) {
        IconBadge(Icons.Filled.FolderGlyph, Color(0xFFFFB020), size)
    } else {
        val (icon, color) = categoryStyle(Category.of(item.file))
        IconBadge(icon, color, size)
    }
}
