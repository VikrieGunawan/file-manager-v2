package com.file.manager.v2.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.res.painterResource
import com.file.manager.v2.R
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.All
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.BankCards
import top.yukonga.miuix.kmp.icon.extended.Carrier
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.FileDownloads
import top.yukonga.miuix.kmp.icon.extended.FolderFill
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.ListView
import top.yukonga.miuix.kmp.icon.extended.Lock
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.MoveFile
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.NotesFill
import top.yukonga.miuix.kmp.icon.extended.Photos
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Reset
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.SelectAll
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.TopDownloads

val LocalIcons3d = staticCompositionLocalOf { true }

private class Glyph(val vector: ImageVector, val color: Color, val badge: Boolean = false)

private val blue = Color(0xFF3482FF)
private val green = Color(0xFF22B573)
private val orange = Color(0xFFFF8A1C)
private val amber = Color(0xFFFFB02E)
private val red = Color(0xFFE5484D)
private val purple = Color(0xFF8E5CF7)
private val teal = Color(0xFF0F9D8A)
private val gray = Color(0xFF7A8594)

private fun ImageVector.solid(vararg keep: Int): ImageVector {
    val builder = ImageVector.Builder(
        name = "$name.Solid",
        defaultWidth = defaultWidth,
        defaultHeight = defaultHeight,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight
    )
    fun add(node: VectorNode) {
        when (node) {
            is VectorGroup -> {
                builder.addGroup(scaleY = node.scaleY, translationY = node.translationY)
                node.forEach { add(it) }
                builder.clearGroup()
            }
            is VectorPath -> {
                val parts = mutableListOf<MutableList<PathNode>>()
                node.pathData.forEach {
                    if (it is PathNode.MoveTo || parts.isEmpty()) parts.add(mutableListOf())
                    parts.last().add(it)
                }
                builder.addPath(
                    pathData = keep.toList().flatMap { parts.getOrNull(it).orEmpty() },
                    pathFillType = PathFillType.EvenOdd,
                    fill = SolidColor(Color.Black)
                )
            }
        }
    }
    root.forEach { add(it) }
    return builder.build()
}

private fun glyphFor(art: Int): Glyph? = when (art) {
    R.drawable.ic3d_folder, R.drawable.ic3d_folder_open -> Glyph(MiuixIcons.FolderFill, amber)
    R.drawable.ic3d_home -> Glyph(MiuixIcons.Home, blue)
    R.drawable.ic3d_gear -> Glyph(MiuixIcons.Settings.solid(0, 2), gray)
    R.drawable.ic3d_picture -> Glyph(MiuixIcons.Photos, green)
    R.drawable.ic3d_video -> Glyph(MiuixIcons.Play.solid(0), red)
    R.drawable.ic3d_movie -> Glyph(MiuixIcons.Play.solid(0), orange)
    R.drawable.ic3d_audio, R.drawable.ic3d_music -> Glyph(MiuixIcons.Music.solid(0), purple)
    R.drawable.ic3d_document, R.drawable.ic3d_word -> Glyph(MiuixIcons.NotesFill, blue)
    R.drawable.ic3d_file -> Glyph(MiuixIcons.File.solid(0, 1, 3, 4), gray)
    R.drawable.ic3d_pdf -> Glyph(MiuixIcons.NotesFill, red)
    R.drawable.ic3d_excel -> Glyph(MiuixIcons.NotesFill, green)
    R.drawable.ic3d_slides -> Glyph(MiuixIcons.NotesFill, orange)
    R.drawable.ic3d_sheet -> Glyph(MiuixIcons.NotesFill, teal)
    R.drawable.ic3d_text, R.drawable.ic3d_code -> Glyph(MiuixIcons.NotesFill, gray)
    R.drawable.ic3d_markdown -> Glyph(MiuixIcons.NotesFill, purple)
    R.drawable.ic3d_ebook -> Glyph(MiuixIcons.NotesFill, amber)
    R.drawable.ic3d_app -> Glyph(MiuixIcons.All, green)
    R.drawable.ic3d_archive -> Glyph(MiuixIcons.Carrier, orange)
    R.drawable.ic3d_download -> Glyph(MiuixIcons.FileDownloads, blue)
    R.drawable.ic3d_camera -> Glyph(MiuixIcons.Photos, teal)
    R.drawable.ic3d_delete -> Glyph(MiuixIcons.Delete.solid(0, 2, 3), red)
    R.drawable.ic3d_large -> Glyph(MiuixIcons.TopDownloads, orange)
    R.drawable.ic3d_star -> Glyph(MiuixIcons.FavoritesFill, red)
    R.drawable.ic3d_theme -> Glyph(MiuixIcons.Theme.solid(0), purple)
    R.drawable.ic3d_broom -> Glyph(MiuixIcons.Theme.solid(0), teal)
    R.drawable.ic3d_lock -> Glyph(MiuixIcons.Lock.solid(0, 2), orange)
    R.drawable.ic3d_info -> Glyph(MiuixIcons.Info.solid(0, 2, 3), blue)
    R.drawable.ic3d_storage -> Glyph(MiuixIcons.BankCards, blue)
    R.drawable.ic3d_grid -> Glyph(MiuixIcons.All, blue)
    R.drawable.ic3d_list -> Glyph(MiuixIcons.ListView, blue, badge = true)
    R.drawable.ic3d_reset -> Glyph(MiuixIcons.Reset, teal, badge = true)
    R.drawable.ic3d_copy -> Glyph(MiuixIcons.Copy, blue, badge = true)
    R.drawable.ic3d_move -> Glyph(MiuixIcons.MoveFile, green, badge = true)
    R.drawable.ic3d_more, R.drawable.ic3d_options -> Glyph(MiuixIcons.More, blue, badge = true)
    R.drawable.ic3d_search -> Glyph(MiuixIcons.Search, blue, badge = true)
    R.drawable.ic3d_refresh -> Glyph(MiuixIcons.Refresh, blue, badge = true)
    R.drawable.ic3d_back -> Glyph(MiuixIcons.Back, blue, badge = true)
    R.drawable.ic3d_close -> Glyph(MiuixIcons.Close, red, badge = true)
    R.drawable.ic3d_select -> Glyph(MiuixIcons.SelectAll, green, badge = true)
    else -> null
}

@Composable
fun AppIcon(art: Int, modifier: Modifier = Modifier, description: String? = null, tint: Color = Color.Unspecified) {
    val glyph = if (LocalIcons3d.current) null else remember(art) { glyphFor(art) }
    if (glyph == null) {
        Image(painterResource(art), description, modifier)
        return
    }
    val color = if (tint == Color.Unspecified) glyph.color else tint
    if (!glyph.badge) {
        Image(glyph.vector, description, modifier, colorFilter = ColorFilter.tint(color))
        return
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(color, CircleShape), contentAlignment = Alignment.Center) {
            Image(
                glyph.vector,
                description,
                Modifier.fillMaxSize(0.68f).aspectRatio(1f),
                colorFilter = ColorFilter.tint(if (color.red + color.green + color.blue > 2.4f) Color.Black else Color.White)
            )
        }
    }
}
