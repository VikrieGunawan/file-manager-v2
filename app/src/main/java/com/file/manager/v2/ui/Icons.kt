package com.file.manager.v2.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article as ArticleGlyph
import androidx.compose.material.icons.automirrored.rounded.MenuBook as MenuBookGlyph
import androidx.compose.material.icons.automirrored.rounded.TextSnippet as TextSnippetGlyph
import androidx.compose.material.icons.rounded.AdminPanelSettings as AdminPanelSettingsGlyph
import androidx.compose.material.icons.rounded.Unarchive as UnarchiveGlyph
import androidx.compose.material.icons.rounded.Android as AndroidGlyph
import androidx.compose.material.icons.rounded.CleaningServices as CleaningServicesGlyph
import androidx.compose.material.icons.rounded.Description as DescriptionGlyph
import androidx.compose.material.icons.rounded.EditNote as EditNoteGlyph
import androidx.compose.material.icons.rounded.FolderZip as FolderZipGlyph
import androidx.compose.material.icons.rounded.GridOn as GridOnGlyph
import androidx.compose.material.icons.rounded.Handyman as HandymanGlyph
import androidx.compose.material.icons.rounded.PhotoCamera as PhotoCameraGlyph
import androidx.compose.material.icons.rounded.PictureAsPdf as PictureAsPdfGlyph
import androidx.compose.material.icons.rounded.PieChart as PieChartGlyph
import androidx.compose.material.icons.rounded.Save as SaveGlyph
import androidx.compose.material.icons.rounded.SdCard as SdCardGlyph
import androidx.compose.material.icons.rounded.Slideshow as SlideshowGlyph
import androidx.compose.material.icons.automirrored.rounded.StickyNote2 as StickyNote2Glyph
import androidx.compose.material.icons.rounded.Storage as StorageGlyph
import androidx.compose.material.icons.rounded.TableChart as TableChartGlyph
import androidx.compose.material.icons.rounded.Terminal as TerminalGlyph
import androidx.compose.material.icons.rounded.Usb as UsbGlyph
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
import top.yukonga.miuix.kmp.icon.extended.Photos
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Reset
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.SelectAll
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Theme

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
    R.drawable.ic3d_document -> Glyph(Icons.Rounded.DescriptionGlyph, blue)
    R.drawable.ic3d_word -> Glyph(Icons.AutoMirrored.Rounded.ArticleGlyph, blue)
    R.drawable.ic3d_file -> Glyph(MiuixIcons.File.solid(0, 1, 3, 4), gray)
    R.drawable.ic3d_pdf -> Glyph(Icons.Rounded.PictureAsPdfGlyph, red)
    R.drawable.ic3d_excel -> Glyph(Icons.Rounded.TableChartGlyph, green)
    R.drawable.ic3d_slides -> Glyph(Icons.Rounded.SlideshowGlyph, orange)
    R.drawable.ic3d_sheet -> Glyph(Icons.Rounded.GridOnGlyph, teal)
    R.drawable.ic3d_text -> Glyph(Icons.AutoMirrored.Rounded.TextSnippetGlyph, gray)
    R.drawable.ic3d_code -> Glyph(Icons.Rounded.TerminalGlyph, gray)
    R.drawable.ic3d_markdown -> Glyph(Icons.AutoMirrored.Rounded.StickyNote2Glyph, purple)
    R.drawable.ic3d_ebook -> Glyph(Icons.AutoMirrored.Rounded.MenuBookGlyph, amber)
    R.drawable.ic3d_app -> Glyph(Icons.Rounded.AndroidGlyph, green)
    R.drawable.ic3d_archive -> Glyph(Icons.Rounded.FolderZipGlyph, orange)
    R.drawable.ic3d_download -> Glyph(MiuixIcons.FileDownloads, blue)
    R.drawable.ic3d_camera -> Glyph(Icons.Rounded.PhotoCameraGlyph, teal)
    R.drawable.ic3d_delete -> Glyph(MiuixIcons.Delete.solid(0, 2, 3), red)
    R.drawable.ic3d_large -> Glyph(Icons.Rounded.PieChartGlyph, orange)
    R.drawable.ic3d_star -> Glyph(MiuixIcons.FavoritesFill, red)
    R.drawable.ic3d_theme -> Glyph(MiuixIcons.Theme.solid(0), purple)
    R.drawable.ic3d_broom -> Glyph(Icons.Rounded.CleaningServicesGlyph, teal)
    R.drawable.ic3d_tools -> Glyph(Icons.Rounded.HandymanGlyph, blue)
    R.drawable.ic3d_access -> Glyph(Icons.Rounded.AdminPanelSettingsGlyph, teal)
    R.drawable.ic3d_edit -> Glyph(Icons.Rounded.EditNoteGlyph, blue)
    R.drawable.ic3d_extract -> Glyph(Icons.Rounded.UnarchiveGlyph, orange)
    R.drawable.ic3d_lock -> Glyph(MiuixIcons.Lock.solid(0, 2), orange)
    R.drawable.ic3d_info -> Glyph(MiuixIcons.Info.solid(0, 2, 3), blue)
    R.drawable.ic3d_storage -> Glyph(Icons.Rounded.SaveGlyph, blue)
    R.drawable.ic3d_internal -> Glyph(Icons.Rounded.StorageGlyph, blue)
    R.drawable.ic3d_usb -> Glyph(Icons.Rounded.UsbGlyph, teal)
    R.drawable.ic3d_sdcard -> Glyph(Icons.Rounded.SdCardGlyph, amber)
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
