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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.file.manager.v2.R
import com.file.manager.v2.access.Access
import com.file.manager.v2.data.Category
import com.file.manager.v2.data.FileItem
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text

private const val EDGE = 192

object Thumbnails {
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun clear() = cache.evictAll()

    fun load(context: Context, file: File): Bitmap? {
        if (Access.isElevated(file)) return null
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

    private val packageName = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val appIcons = LruCache<String, Bitmap>(2 * 1024 * 1024)
    private val missing = HashSet<String>()

    fun isPackage(name: String): Boolean = packageName.matches(name)

    fun appIcon(context: Context, name: String): Bitmap? {
        appIcons.get(name)?.let { return it }
        if (synchronized(missing) { name in missing }) return null
        val bitmap = runCatching {
            val drawable = context.packageManager.getApplicationIcon(name)
            val result = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, 96, 96)
            drawable.draw(Canvas(result))
            result
        }.getOrNull()
        if (bitmap == null) {
            synchronized(missing) { missing.add(name) }
        } else {
            appIcons.put(name, bitmap)
        }
        return bitmap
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

fun categoryArt(category: Category?): Int = when (category) {
    Category.Images -> R.drawable.ic3d_picture
    Category.Videos -> R.drawable.ic3d_video
    Category.Audio -> R.drawable.ic3d_audio
    Category.Documents -> R.drawable.ic3d_document
    Category.Apps -> R.drawable.ic3d_app
    Category.Archives -> R.drawable.ic3d_archive
    null -> R.drawable.ic3d_file
}

@Composable
fun IconBadge(art: Int, size: Dp = 44.dp) {
    AppIcon(art, Modifier.size(size))
}

private data class FileStyle(val art: Int, val color: Color)

private fun fileStyle(extension: String): FileStyle? = when (extension) {
    "pdf" -> FileStyle(R.drawable.ic3d_pdf, Color(0xFFE5252A))
    "doc", "docx", "odt", "rtf" -> FileStyle(R.drawable.ic3d_word, Color(0xFF2B579A))
    "xls", "xlsx", "xlsm", "xlc", "ods" -> FileStyle(R.drawable.ic3d_excel, Color(0xFF217346))
    "ppt", "pptx", "odp" -> FileStyle(R.drawable.ic3d_slides, Color(0xFFD24726))
    "csv" -> FileStyle(R.drawable.ic3d_sheet, Color(0xFF0F9D8A))
    "txt", "log" -> FileStyle(R.drawable.ic3d_text, Color(0xFF5F6B7A))
    "md" -> FileStyle(R.drawable.ic3d_markdown, Color(0xFF7B4FD6))
    "epub" -> FileStyle(R.drawable.ic3d_ebook, Color(0xFFB7791F))
    "json", "xml", "html", "css", "js", "kt", "java", "py", "sh", "yml" ->
        FileStyle(R.drawable.ic3d_code, Color(0xFF334155))
    "zip", "zipx", "rar", "7z", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz", "zst", "tzst", "iso", "cab" -> FileStyle(R.drawable.ic3d_archive, Color(0xFFC2660C))
    "apk", "apks", "xapk" -> FileStyle(R.drawable.ic3d_app, Color(0xFF15803D))
    else -> null
}

@Composable
private fun TypedIcon(file: File, size: Dp) {
    val extension = file.extension.lowercase()
    val style = fileStyle(extension)
    if (style == null) {
        IconBadge(categoryArt(Category.of(file)), size)
        return
    }
    val fontSize = with(LocalDensity.current) { (size * 0.2f).toSp() }
    val glyphSize = if (LocalIcons3d.current) size else size * 0.74f
    Box(Modifier.size(size), contentAlignment = Alignment.TopCenter) {
        IconBadge(style.art, glyphSize)
        Text(
            extension.uppercase().take(4),
            Modifier
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(4.dp))
                .background(style.color)
                .padding(horizontal = 3.dp),
            color = Color.White,
            fontSize = fontSize,
            lineHeight = fontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun HeaderIcon(art: Int, description: String, enabled: Boolean = true) {
    AppIcon(art, Modifier.size(26.dp).alpha(if (enabled) 1f else 0.35f), description)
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
    val owner by produceState<ImageBitmap?>(null, item.name, thumbnails) {
        value = if (thumbnails && item.isDirectory && Thumbnails.isPackage(item.name)) {
            withContext(Dispatchers.IO) { Thumbnails.appIcon(context, item.name)?.asImageBitmap() }
        } else {
            null
        }
    }
    val bitmap = image
    if (bitmap != null) {
        Image(bitmap, null, Modifier.size(size).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
    } else if (item.isDirectory) {
        val badge = owner
        if (badge == null) {
            IconBadge(R.drawable.ic3d_folder, size)
        } else {
            Box(Modifier.size(size)) {
                IconBadge(R.drawable.ic3d_folder, size)
                Image(
                    badge,
                    null,
                    Modifier.align(Alignment.BottomEnd).size(size * 0.46f).clip(RoundedCornerShape(size * 0.12f)),
                    contentScale = ContentScale.Crop
                )
            }
        }
    } else {
        TypedIcon(item.file, size)
    }
}
