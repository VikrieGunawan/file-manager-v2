package com.file.manager.v2.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.file.manager.v2.data.ListItem
import com.file.manager.v2.data.MdBlock
import com.file.manager.v2.data.Span
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MarkdownStyle(
    val text: Color,
    val muted: Color,
    val border: Color,
    val codeBackground: Color,
    val inlineCode: Color,
    val link: Color,
    val dark: Boolean,
    val open: (String) -> Unit
)

@Composable
fun markdownStyle(): MarkdownStyle {
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val handler = LocalUriHandler.current
    val open: (String) -> Unit = { url ->
        if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mailto:")) {
            runCatching { handler.openUri(url) }
        }
    }
    return if (dark) {
        MarkdownStyle(
            Color(0xFFF0F6FC), Color(0xFF9198A1), Color(0xFF3D444D), Color(0xFF151B23),
            Color(0x33656C76), Color(0xFF4493F8), true, open
        )
    } else {
        MarkdownStyle(
            Color(0xFF1F2328), Color(0xFF59636E), Color(0xFFD1D9E0), Color(0xFFF6F8FA),
            Color(0x1F818B98), Color(0xFF0969DA), false, open
        )
    }
}

fun LazyListScope.markdown(blocks: List<MdBlock>, base: File?, style: MarkdownStyle) {
    items(blocks.size) { index ->
        Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp)) {
            BlockView(blocks[index], base, style, 0)
        }
    }
}

private fun annotate(spans: List<Span>, style: MarkdownStyle, size: TextUnit): AnnotatedString = buildAnnotatedString {
    spans.forEach { span ->
        val look = SpanStyle(
            fontWeight = if (span.bold) FontWeight.Bold else null,
            fontStyle = if (span.italic) FontStyle.Italic else null,
            textDecoration = if (span.strike) TextDecoration.LineThrough else null,
            fontFamily = if (span.code) FontFamily.Monospace else null,
            background = if (span.code) style.inlineCode else Color.Unspecified,
            fontSize = if (span.code) size * 0.88f else TextUnit.Unspecified
        )
        val shown = if (span.image != null) span.text.ifEmpty { "image" } else span.text
        val link = span.link ?: span.image?.takeIf { it.contains("://") }
        if (link != null) {
            withLink(
                LinkAnnotation.Clickable(
                    tag = link,
                    styles = TextLinkStyles(SpanStyle(color = style.link)),
                    linkInteractionListener = { style.open(link) }
                )
            ) { withStyle(look) { append(shown) } }
        } else {
            withStyle(look) { append(shown) }
        }
    }
}

@Composable
private fun Rich(
    spans: List<Span>,
    style: MarkdownStyle,
    size: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    weight: FontWeight? = null,
    align: TextAlign = TextAlign.Start
) {
    BasicText(
        text = annotate(spans, style, size),
        modifier = modifier,
        style = TextStyle(color = color, fontSize = size, lineHeight = size * 1.5f, fontWeight = weight, textAlign = align)
    )
}

private fun plain(spans: List<Span>): String = spans.joinToString("") { it.text }

@Composable
private fun MdImage(url: String, alt: String, base: File?, style: MarkdownStyle) {
    val bitmap by produceState<ImageBitmap?>(null, url, base) {
        value = withContext(Dispatchers.IO) { load(base, url) }
    }
    val image = bitmap
    if (image == null) {
        BasicText(alt.ifEmpty { url }, style = TextStyle(color = style.link, fontSize = 14.sp))
    } else {
        val natural = with(LocalDensity.current) { image.width.toDp() }
        Image(image, alt, Modifier.widthIn(max = natural), contentScale = ContentScale.Fit)
    }
}

private fun load(base: File?, url: String): ImageBitmap? {
    if (base == null || url.contains("://") || url.startsWith("data:")) return null
    val path = android.net.Uri.decode(url.substringBefore('#').substringBefore('?'))
    val file = if (path.startsWith("/")) File(path) else File(base.parentFile, path)
    if (!file.isFile || file.length() > 40L * 1024 * 1024) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 1600) sample *= 2
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }.getOrNull()
}

@Composable
private fun BlockView(block: MdBlock, base: File?, style: MarkdownStyle, depth: Int) {
    when (block) {
        is MdBlock.Heading -> {
            val size = when (block.level) {
                1 -> 28.sp
                2 -> 22.sp
                3 -> 19.sp
                4 -> 17.sp
                5 -> 15.sp
                else -> 14.sp
            }
            Column(Modifier.padding(top = if (depth == 0) 10.dp else 0.dp)) {
                Rich(block.spans, style, size, if (block.level == 6) style.muted else style.text, weight = FontWeight.Bold)
                if (block.level <= 2) {
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(1.dp).background(style.border))
                }
            }
        }
        is MdBlock.Paragraph -> {
            val visible = block.spans.filter { it.image != null || it.text.isNotBlank() }
            if (visible.isNotEmpty() && visible.all { it.image != null }) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    visible.forEach { MdImage(it.image.orEmpty(), it.text, base, style) }
                }
            } else {
                Rich(block.spans, style, 15.sp, style.text)
            }
        }
        is MdBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(style.border))
            Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                block.blocks.forEach { BlockView(it, base, muted(style), depth + 1) }
            }
        }
        is MdBlock.Alert -> {
            val tint = alertColor(block.kind, style.dark)
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(4.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(tint))
                Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicText(
                        block.kind.lowercase().replaceFirstChar { it.uppercase() },
                        style = TextStyle(color = tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    )
                    block.blocks.forEach { BlockView(it, base, style, depth + 1) }
                }
            }
        }
        is MdBlock.Items -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            block.items.forEachIndexed { index, item -> ItemView(block, index, item, base, style, depth) }
        }
        is MdBlock.Code -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(style.codeBackground)) {
            BasicText(
                block.text,
                Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                style = TextStyle(
                    color = style.text,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    fontFamily = FontFamily.Monospace
                ),
                softWrap = false
            )
        }
        is MdBlock.Table -> TableView(block, style)
        MdBlock.Rule -> Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(2.dp).background(style.border))
    }
}

private fun muted(style: MarkdownStyle): MarkdownStyle = MarkdownStyle(
    style.muted, style.muted, style.border, style.codeBackground, style.inlineCode, style.link, style.dark, style.open
)

private fun alertColor(kind: String, dark: Boolean): Color = when (kind) {
    "TIP" -> if (dark) Color(0xFF3FB950) else Color(0xFF1A7F37)
    "IMPORTANT" -> if (dark) Color(0xFFAB7DF8) else Color(0xFF8250DF)
    "WARNING" -> if (dark) Color(0xFFD29922) else Color(0xFF9A6700)
    "CAUTION" -> if (dark) Color(0xFFF85149) else Color(0xFFD1242F)
    else -> if (dark) Color(0xFF4493F8) else Color(0xFF0969DA)
}

@Composable
private fun ItemView(list: MdBlock.Items, index: Int, item: ListItem, base: File?, style: MarkdownStyle, depth: Int) {
    Row {
        Box(Modifier.width(if (list.ordered) 30.dp else 24.dp).padding(top = 1.dp), contentAlignment = Alignment.TopStart) {
            when {
                item.checked != null -> {
                    val shape = RoundedCornerShape(3.dp)
                    Box(
                        Modifier.padding(top = 3.dp).size(15.dp).clip(shape)
                            .background(if (item.checked) style.link else Color.Transparent)
                            .border(1.dp, if (item.checked) style.link else style.muted, shape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item.checked) BasicText("✓", style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    }
                }
                list.ordered -> BasicText(
                    "${list.start + index}.",
                    style = TextStyle(color = style.text, fontSize = 15.sp, lineHeight = 22.sp)
                )
                else -> BasicText(
                    when (depth % 3) {
                        0 -> "•"
                        1 -> "◦"
                        else -> "▪"
                    },
                    style = TextStyle(color = style.text, fontSize = 15.sp, lineHeight = 22.sp)
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item.blocks.forEach { BlockView(it, base, style, depth + 1) }
        }
    }
}

@Composable
private fun TableView(table: MdBlock.Table, style: MarkdownStyle) {
    val widths = table.header.indices.map { column ->
        val longest = (listOf(plain(table.header[column])) + table.rows.map { plain(it[column]) }).maxOf { it.length }
        (longest.coerceIn(3, 40) * 8 + 24).dp
    }
    val shape = RoundedCornerShape(6.dp)
    Column(Modifier.horizontalScroll(rememberScrollState()).clip(shape).border(1.dp, style.border, shape)) {
        (listOf(table.header) + table.rows).forEachIndexed { rowIndex, row ->
            Row(Modifier.height(IntrinsicSize.Min)) {
                row.forEachIndexed { column, spans ->
                    val align = when (table.align[column]) {
                        1 -> TextAlign.Center
                        2 -> TextAlign.End
                        else -> TextAlign.Start
                    }
                    Box(
                        Modifier.width(widths[column]).fillMaxHeight()
                            .background(if (rowIndex == 0 || rowIndex % 2 == 0) style.codeBackground else Color.Transparent)
                            .border(0.5.dp, style.border)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Rich(
                            spans, style, 14.sp, style.text,
                            Modifier.fillMaxWidth(),
                            if (rowIndex == 0) FontWeight.Bold else null,
                            align
                        )
                    }
                }
            }
        }
    }
}
