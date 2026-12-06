package com.file.manager.v2.data

data class Span(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val strike: Boolean = false,
    val code: Boolean = false,
    val link: String? = null,
    val image: String? = null
)

data class ListItem(val blocks: List<MdBlock>, val checked: Boolean?)

sealed interface MdBlock {
    data class Heading(val level: Int, val spans: List<Span>) : MdBlock
    data class Paragraph(val spans: List<Span>) : MdBlock
    data class Quote(val blocks: List<MdBlock>) : MdBlock
    data class Alert(val kind: String, val blocks: List<MdBlock>) : MdBlock
    data class Items(val ordered: Boolean, val start: Int, val items: List<ListItem>) : MdBlock
    data class Code(val language: String, val text: String) : MdBlock
    data class Table(val header: List<List<Span>>, val align: List<Int>, val rows: List<List<List<Span>>>) : MdBlock
    data object Rule : MdBlock
}

object Markdown {
    private val extensions = setOf("md", "markdown", "mdown", "mkd", "mkdn")

    fun supports(file: java.io.File): Boolean = file.extension.lowercase() in extensions

    private val atx = Regex("^ {0,3}(#{1,6})(?:[ ]+(.*?))?(?:[ ]+#+)?[ ]*$")
    private val rule = Regex("^ {0,3}([-*_])(?:[ ]*\\1){2,}[ ]*$")
    private val fence = Regex("^( {0,3})(`{3,}|~{3,})[ ]*([^`]*)$")
    private val bullet = Regex("^( {0,3})([-*+])([ ]+|$)(.*)$")
    private val numbered = Regex("^( {0,3})(\\d{1,9})([.)])([ ]+|$)(.*)$")
    private val setextOne = Regex("^ {0,3}=+[ ]*$")
    private val setextTwo = Regex("^ {0,3}-+[ ]*$")
    private val definition = Regex("^ {0,3}\\[([^\\]]+)]:[ ]*<?([^\\s>]+)>?(?:[ ]+.*)?$")
    private val delimiter = Regex("^[ ]*\\|?[ ]*:?-+:?[ ]*(\\|[ ]*:?-+:?[ ]*)*\\|?[ ]*$")
    private val alert = Regex("^\\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)][ ]*$", RegexOption.IGNORE_CASE)
    private val task = Regex("^\\[([ xX])][ ]+(.*)$")
    private val tag = Regex("<(/?)([a-zA-Z][a-zA-Z0-9]*)([^>]*)>")
    private val comment = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)

    fun parse(source: String): List<MdBlock> {
        val text = source.replace("\r\n", "\n").replace('\r', '\n').removePrefix("\uFEFF")
        val lines = text.split('\n').map { expand(it) }.toMutableList()
        val result = mutableListOf<MdBlock>()
        if (lines.firstOrNull()?.trim() == "---") {
            val end = (1 until lines.size).firstOrNull { lines[it].trim() == "---" || lines[it].trim() == "..." }
            if (end != null && end > 1 && lines.subList(1, end).all { it.isBlank() || it.contains(':') || it.startsWith(" ") || it.startsWith("-") || it.startsWith("#") }) {
                result += MdBlock.Code("yaml", lines.subList(1, end).joinToString("\n"))
                repeat(end + 1) { lines.removeAt(0) }
            }
        }
        val refs = mutableMapOf<String, String>()
        var fenced = false
        for (line in lines) {
            if (fence.matches(line)) fenced = !fenced
            if (!fenced) definition.matchEntire(line)?.let { refs[it.groupValues[1].lowercase()] = it.groupValues[2] }
        }
        result += blocks(lines, refs, 0)
        return result
    }

    private fun expand(line: String): String {
        var index = 0
        val out = StringBuilder()
        while (index < line.length && (line[index] == ' ' || line[index] == '\t')) {
            if (line[index] == '\t') repeat(4 - out.length % 4) { out.append(' ') } else out.append(' ')
            index++
        }
        return out.append(line, index, line.length).toString()
    }

    private fun indent(line: String): Int = line.indexOfFirst { it != ' ' }.let { if (it < 0) line.length else it }

    private fun starts(line: String, afterParagraph: Boolean): Boolean {
        if (line.isBlank()) return true
        if (atx.matches(line) || rule.matches(line) || fence.matches(line)) return true
        if (line.trimStart().startsWith(">") && indent(line) < 4) return true
        if (line.trimStart().startsWith("<!--")) return true
        bullet.matchEntire(line)?.let { if (it.groupValues[4].isNotBlank() || !afterParagraph) return true }
        numbered.matchEntire(line)?.let {
            if (it.groupValues[5].isNotBlank() && (!afterParagraph || it.groupValues[2] == "1")) return true
        }
        return false
    }

    private fun blocks(lines: List<String>, refs: MutableMap<String, String>, depth: Int): List<MdBlock> {
        val out = mutableListOf<MdBlock>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.isBlank()) {
                i++
                continue
            }
            if (line.trimStart().startsWith("<!--")) {
                while (i < lines.size && !lines[i].contains("-->")) i++
                i++
                continue
            }
            val opening = fence.matchEntire(line)
            if (opening != null) {
                val marker = opening.groupValues[2]
                val shift = opening.groupValues[1].length
                val body = mutableListOf<String>()
                i++
                while (i < lines.size) {
                    val current = lines[i]
                    if (current.trim().let { it.length >= marker.length && it.all { c -> c == marker[0] } }) break
                    body += if (indent(current) >= shift) current.drop(shift) else current.trimStart()
                    i++
                }
                i++
                out += MdBlock.Code(opening.groupValues[3].trim().substringBefore(' '), body.joinToString("\n"))
                continue
            }
            if (indent(line) >= 4) {
                val body = mutableListOf<String>()
                while (i < lines.size && (lines[i].isBlank() || indent(lines[i]) >= 4)) {
                    body += lines[i].drop(4)
                    i++
                }
                while (body.isNotEmpty() && body.last().isBlank()) body.removeAt(body.size - 1)
                out += MdBlock.Code("", body.joinToString("\n"))
                continue
            }
            val heading = atx.matchEntire(line)
            if (heading != null) {
                out += MdBlock.Heading(heading.groupValues[1].length, inline(heading.groupValues[2].trim(), refs))
                i++
                continue
            }
            if (rule.matches(line)) {
                out += MdBlock.Rule
                i++
                continue
            }
            if (line.trimStart().startsWith(">")) {
                val body = mutableListOf<String>()
                while (i < lines.size && lines[i].isNotBlank() && (lines[i].trimStart().startsWith(">") || !starts(lines[i], true))) {
                    val current = lines[i].trimStart()
                    body += if (current.startsWith(">")) current.removePrefix(">").removePrefix(" ") else current
                    i++
                }
                val first = body.firstOrNull()?.trim().orEmpty()
                val kind = alert.matchEntire(first)?.groupValues?.get(1)
                if (kind != null) {
                    out += MdBlock.Alert(kind.uppercase(), blocks(body.drop(1), refs, depth + 1))
                } else {
                    out += MdBlock.Quote(blocks(body, refs, depth + 1))
                }
                continue
            }
            val itemStart = bullet.matchEntire(line) ?: numbered.matchEntire(line)
            if (itemStart != null) {
                val (block, next) = list(lines, i, refs, depth)
                out += block
                i = next
                continue
            }
            if (line.contains('|') && i + 1 < lines.size && lines[i + 1].contains('-') &&
                delimiter.matches(lines[i + 1]) && (lines[i + 1].contains('|') || cells(line).size == 1)
            ) {
                val header = cells(line)
                val separators = cells(lines[i + 1])
                if (header.size == separators.size) {
                    val align = separators.map {
                        val t = it.trim()
                        when {
                            t.startsWith(":") && t.endsWith(":") -> 1
                            t.endsWith(":") -> 2
                            else -> 0
                        }
                    }
                    val rows = mutableListOf<List<List<Span>>>()
                    i += 2
                    while (i < lines.size && lines[i].isNotBlank() && lines[i].contains('|') && !starts(lines[i], true)) {
                        val row = cells(lines[i])
                        rows += List(header.size) { column -> inline(row.getOrElse(column) { "" }.trim(), refs) }
                        i++
                    }
                    out += MdBlock.Table(header.map { inline(it.trim(), refs) }, align, rows)
                    continue
                }
            }
            val definitionMatch = definition.matchEntire(line)
            if (definitionMatch != null) {
                refs[definitionMatch.groupValues[1].lowercase()] = definitionMatch.groupValues[2]
                i++
                continue
            }
            val paragraph = mutableListOf(line.trimStart())
            i++
            var level = 0
            while (i < lines.size) {
                val next = lines[i]
                if (setextOne.matches(next)) {
                    level = 1
                    i++
                    break
                }
                if (setextTwo.matches(next)) {
                    level = 2
                    i++
                    break
                }
                if (starts(next, true)) break
                paragraph += next.trimStart()
                i++
            }
            val raw = joinParagraph(paragraph)
            if (level > 0) out += MdBlock.Heading(level, inline(raw, refs)) else out += MdBlock.Paragraph(inline(raw, refs))
        }
        return out
    }

    private fun joinParagraph(lines: List<String>): String {
        val builder = StringBuilder()
        lines.forEachIndexed { index, text ->
            val last = index == lines.size - 1
            when {
                last -> builder.append(text.trimEnd())
                text.endsWith("  ") -> builder.append(text.trimEnd()).append('\n')
                text.endsWith("\\") -> builder.append(text).append('\n')
                else -> builder.append(text.trimEnd()).append('\u0000')
            }
        }
        return builder.toString()
    }

    private fun cells(line: String): List<String> {
        var text = line.trim()
        if (text.startsWith("|")) text = text.substring(1)
        if (text.endsWith("|") && !text.endsWith("\\|")) text = text.dropLast(1)
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var index = 0
        var ticks = false
        while (index < text.length) {
            val c = text[index]
            when {
                c == '\\' && index + 1 < text.length && text[index + 1] == '|' -> {
                    current.append('|')
                    index++
                }
                c == '`' -> {
                    ticks = !ticks
                    current.append(c)
                }
                c == '|' && !ticks -> {
                    out += current.toString()
                    current.clear()
                }
                else -> current.append(c)
            }
            index++
        }
        out += current.toString()
        return out
    }

    private fun list(lines: List<String>, start: Int, refs: MutableMap<String, String>, depth: Int): Pair<MdBlock, Int> {
        val first = bullet.matchEntire(lines[start])
        val ordered = first == null
        val firstNumber = if (ordered) numbered.matchEntire(lines[start])!!.groupValues[2].toInt() else 1
        val bulletChar = first?.groupValues?.get(2)
        val delimiterChar = if (ordered) numbered.matchEntire(lines[start])!!.groupValues[3] else ""
        val items = mutableListOf<ListItem>()
        var i = start
        while (i < lines.size) {
            val line = lines[i]
            val b = if (ordered) null else bullet.matchEntire(line)
            val n = if (ordered) numbered.matchEntire(line) else null
            if (ordered && (n == null || n.groupValues[3] != delimiterChar)) break
            if (!ordered && (b == null || b.groupValues[2] != bulletChar)) break
            if (rule.matches(line)) break
            val markerIndent: Int
            val width: Int
            val content: String
            if (n != null) {
                markerIndent = n.groupValues[1].length
                val gap = n.groupValues[4].length
                width = n.groupValues[2].length + 1 + if (gap in 1..4) gap else 1
                content = if (gap > 4) " ".repeat(gap - 1) + n.groupValues[5] else n.groupValues[5]
            } else {
                b!!
                markerIndent = b.groupValues[1].length
                val gap = b.groupValues[3].length
                width = 1 + if (gap in 1..4) gap else 1
                content = if (gap > 4) " ".repeat(gap - 1) + b.groupValues[4] else b.groupValues[4]
            }
            val contentIndent = markerIndent + width
            val body = mutableListOf(content)
            i++
            while (i < lines.size) {
                val current = lines[i]
                if (current.isBlank()) {
                    var look = i + 1
                    while (look < lines.size && lines[look].isBlank()) look++
                    if (look < lines.size && indent(lines[look]) >= contentIndent) {
                        while (i < look) {
                            body += ""
                            i++
                        }
                        continue
                    }
                    break
                }
                if (indent(current) >= contentIndent) {
                    body += current.drop(contentIndent)
                    i++
                    continue
                }
                val marker = bullet.matchEntire(current) != null || numbered.matchEntire(current) != null
                if (body.last().isNotBlank() && !marker && !starts(current, true)) {
                    body += current.trim()
                    i++
                    continue
                }
                break
            }
            var checked: Boolean? = null
            val head = task.matchEntire(body[0])
            if (head != null) {
                checked = head.groupValues[1] != " "
                body[0] = head.groupValues[2]
            }
            items += ListItem(blocks(body, refs, depth + 1), checked)
            while (i < lines.size && lines[i].isBlank()) {
                var look = i
                while (look < lines.size && lines[look].isBlank()) look++
                val sibling = look < lines.size && (if (ordered) numbered.matchEntire(lines[look])?.groupValues?.get(3) == delimiterChar
                else bullet.matchEntire(lines[look])?.groupValues?.get(2) == bulletChar) && !rule.matches(lines[look])
                if (sibling) i = look else break
            }
        }
        return MdBlock.Items(ordered, firstNumber, items) to i
    }

    private val entities = mapOf(
        "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&#39;" to "'", "&apos;" to "'",
        "&nbsp;" to "\u00A0", "&copy;" to "\u00A9", "&reg;" to "\u00AE", "&trade;" to "\u2122",
        "&mdash;" to "\u2014", "&ndash;" to "\u2013", "&hellip;" to "\u2026", "&rarr;" to "\u2192", "&larr;" to "\u2190"
    )

    private fun decode(text: String): String {
        if (!text.contains('&')) return text
        var result = text
        entities.forEach { (key, value) -> result = result.replace(key, value) }
        return Regex("&#(\\d+);").replace(result) { match ->
            match.groupValues[1].toIntOrNull()?.let { runCatching { String(Character.toChars(it)) }.getOrNull() } ?: match.value
        }
    }

    private data class Style(val bold: Boolean = false, val italic: Boolean = false, val strike: Boolean = false, val link: String? = null)

    fun inline(source: String, refs: Map<String, String> = emptyMap()): List<Span> {
        val spans = mutableListOf<Span>()
        scan(comment.replace(source, ""), Style(), refs, spans)
        return merge(spans)
    }

    private fun merge(spans: List<Span>): List<Span> {
        val out = mutableListOf<Span>()
        for (span in spans) {
            val last = out.lastOrNull()
            if (last != null && last.image == null && span.image == null && last.copy(text = "") == span.copy(text = "")) {
                out[out.size - 1] = last.copy(text = last.text + span.text)
            } else if (span.text.isNotEmpty() || span.image != null) {
                out += span
            }
        }
        return out
    }

    private fun attribute(source: String, name: String): String? =
        Regex("\\b$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE).find(source)?.let {
            it.groupValues[1].ifEmpty { it.groupValues[2] }
        }

    private fun closing(source: String, from: Int, open: Char): Int {
        var depth = 0
        var index = from
        while (index < source.length) {
            val c = source[index]
            if (c == '\\') {
                index += 2
                continue
            }
            if (c == '`') {
                val run = source.drop(index).takeWhile { it == '`' }.length
                val end = source.indexOf("`".repeat(run), index + run)
                if (end > 0) {
                    index = end + run
                    continue
                }
            }
            if (c == open) depth++
            if (c == ']' && open == '[') {
                if (depth == 0) return index
                depth--
            }
            index++
        }
        return -1
    }

    private fun scan(source: String, style: Style, refs: Map<String, String>, out: MutableList<Span>) {
        val buffer = StringBuilder()
        fun flush() {
            if (buffer.isNotEmpty()) {
                out += Span(decode(buffer.toString()), style.bold, style.italic, style.strike, false, style.link)
                buffer.clear()
            }
        }
        var i = 0
        while (i < source.length) {
            val c = source[i]
            if (c == '\u0000') {
                buffer.append(' ')
                i++
                continue
            }
            if (c == '\\' && i + 1 < source.length) {
                val next = source[i + 1]
                if (next == '\n') {
                    buffer.append('\n')
                    i += 2
                    continue
                }
                if (next in "\\`*_{}[]()#+-.!|<>~\"'&") {
                    buffer.append(next)
                    i += 2
                    continue
                }
            }
            if (c == '`') {
                val run = source.drop(i).takeWhile { it == '`' }.length
                val end = source.indexOf("`".repeat(run), i + run).let {
                    var found = it
                    while (found >= 0 && found + run < source.length && source[found + run] == '`') {
                        found = source.indexOf("`".repeat(run), found + run + 1)
                    }
                    found
                }
                if (end > 0) {
                    flush()
                    var code = source.substring(i + run, end).replace('\u0000', ' ')
                    if (code.length > 2 && code.startsWith(" ") && code.endsWith(" ") && code.isNotBlank()) code = code.substring(1, code.length - 1)
                    out += Span(code, style.bold, style.italic, style.strike, true, style.link)
                    i = end + run
                    continue
                }
                buffer.append("`".repeat(run))
                i += run
                continue
            }
            if (c == '!' && source.startsWith("![", i)) {
                val close = closing(source, i + 2, '[')
                if (close > 0 && source.startsWith("](", close)) {
                    val end = source.indexOf(')', close + 2)
                    if (end > 0) {
                        flush()
                        val url = source.substring(close + 2, end).trim().substringBefore(' ').trim('<', '>')
                        out += Span(source.substring(i + 2, close), style.bold, style.italic, style.strike, false, style.link, url)
                        i = end + 1
                        continue
                    }
                }
            }
            if (c == '[') {
                val close = closing(source, i + 1, '[')
                if (close > 0) {
                    val label = source.substring(i + 1, close)
                    var url: String? = null
                    var next = close + 1
                    if (source.startsWith("(", close + 1)) {
                        var level = 0
                        var end = close + 2
                        while (end < source.length) {
                            if (source[end] == '(') level++
                            if (source[end] == ')') {
                                if (level == 0) break
                                level--
                            }
                            end++
                        }
                        if (end < source.length) {
                            url = source.substring(close + 2, end).trim().let {
                                if (it.startsWith("<")) it.substringAfter('<').substringBefore('>') else it.substringBefore(' ')
                            }
                            next = end + 1
                        }
                    } else if (source.startsWith("[", close + 1)) {
                        val end = source.indexOf(']', close + 2)
                        if (end > 0) {
                            val key = source.substring(close + 2, end).ifEmpty { label }.lowercase()
                            url = refs[key]
                            if (url != null) next = end + 1
                        }
                    } else {
                        url = refs[label.lowercase()]
                    }
                    if (url != null) {
                        flush()
                        scan(label, style.copy(link = url), refs, out)
                        i = next
                        continue
                    }
                }
            }
            if (c == '<') {
                val auto = Regex("^<((?:https?|mailto|ftp):[^>\\s]+)>").find(source.substring(i))
                if (auto != null) {
                    flush()
                    out += Span(auto.groupValues[1], style.bold, style.italic, style.strike, false, auto.groupValues[1])
                    i += auto.value.length
                    continue
                }
                val match = tag.find(source, i)
                if (match != null && match.range.first == i) {
                    val name = match.groupValues[2].lowercase()
                    val attrs = match.groupValues[3]
                    when (name) {
                        "img" -> {
                            val url = attribute(attrs, "src")
                            if (url != null) {
                                flush()
                                out += Span(attribute(attrs, "alt").orEmpty(), style.bold, style.italic, style.strike, false, style.link, url)
                            }
                        }
                        "br" -> buffer.append('\n')
                        "a" -> {
                            val href = attribute(attrs, "href")
                            val end = source.indexOf("</a>", match.range.last + 1, ignoreCase = true)
                            if (href != null && end > 0 && match.groupValues[1].isEmpty()) {
                                flush()
                                scan(source.substring(match.range.last + 1, end), style.copy(link = href), refs, out)
                                i = end + 4
                                continue
                            }
                        }
                        else -> Unit
                    }
                    if (name in setOf("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "li", "tr", "details", "summary", "table") && buffer.isNotEmpty() && !buffer.endsWith("\n")) {
                        buffer.append('\n')
                    }
                    i = match.range.last + 1
                    continue
                }
            }
            if (c == '*' || c == '_' || c == '~') {
                val run = source.drop(i).takeWhile { it == c }.length
                val before = if (i > 0) source[i - 1] else ' '
                val after = if (i + run < source.length) source[i + run] else ' '
                val canOpen = !after.isWhitespace() && after != '\u0000' && (c != '_' || !before.isLetterOrDigit())
                if (canOpen) {
                    var k = minOf(run, if (c == '~') 2 else 3)
                    if (c == '~' && run == 1 && !source.drop(i + 1).contains('~')) k = 0
                    var matched = false
                    while (k >= 1) {
                        val end = findClose(source, i + run, c, k)
                        if (end > 0) {
                            flush()
                            val prefix = run - k
                            val content = source.substring(i + run, end)
                            if (prefix > 0) buffer.append(c.toString().repeat(prefix))
                            val adjusted = when {
                                c == '~' -> style.copy(strike = true)
                                k == 1 -> style.copy(italic = true)
                                k == 2 -> style.copy(bold = true)
                                else -> style.copy(bold = true, italic = true)
                            }
                            flush()
                            scan(content, adjusted, refs, out)
                            i = end + k
                            matched = true
                            break
                        }
                        k--
                    }
                    if (matched) continue
                }
                buffer.append(c.toString().repeat(run))
                i += run
                continue
            }
            if (c == 'h' && (source.startsWith("http://", i) || source.startsWith("https://", i)) && (i == 0 || !source[i - 1].isLetterOrDigit()) && style.link == null) {
                var end = i
                while (end < source.length && !source[end].isWhitespace() && source[end] != '<' && source[end] != '\u0000') end++
                while (end > i && source[end - 1] in ".,;:!?)'\"*_~") end--
                if (end - i > 8) {
                    flush()
                    val url = source.substring(i, end)
                    out += Span(url, style.bold, style.italic, style.strike, false, url)
                    i = end
                    continue
                }
            }
            buffer.append(c)
            i++
        }
        flush()
    }

    private fun findClose(source: String, from: Int, c: Char, k: Int): Int {
        var index = from
        while (index < source.length) {
            val current = source[index]
            if (current == '\\') {
                index += 2
                continue
            }
            if (current == '`') {
                val run = source.drop(index).takeWhile { it == '`' }.length
                val end = source.indexOf("`".repeat(run), index + run)
                index = if (end > 0) end + run else index + run
                continue
            }
            if (current == c) {
                val run = source.drop(index).takeWhile { it == c }.length
                val before = if (index > from) source[index - 1] else ' '
                val after = if (index + run < source.length) source[index + run] else ' '
                val allowed = before != ' ' && before != '\n' && before != '\u0000' &&
                    (c != '_' || !after.isLetterOrDigit())
                if (run >= k && allowed) return index + run - k
                index += run
                continue
            }
            index++
        }
        return -1
    }
}
