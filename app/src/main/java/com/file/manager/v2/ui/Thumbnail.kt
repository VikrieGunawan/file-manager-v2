package com.file.manager.v2.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.file.manager.v2.R
import com.file.manager.v2.data.Category
import com.file.manager.v2.data.FileItem
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    Image(painterResource(art), null, Modifier.size(size))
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
    } else {
        IconBadge(if (item.isDirectory) R.drawable.ic3d_folder else categoryArt(Category.of(item.file)), size)
    }
}
