package com.file.manager.v2.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import me.zhanghai.android.libarchive.ArchiveException

data class ArchiveItem(
    val path: String,
    val size: Long,
    val modified: Long,
    val directory: Boolean,
    val encrypted: Boolean
) {
    val name: String
        get() = path.substringAfterLast('/')
    val parent: String
        get() = path.substringBeforeLast('/', "")
}

data class ArchiveInfo(val items: List<ArchiveItem>, val format: String, val encrypted: Boolean, val parts: Int)

data class ExtractCount(val files: Int, val skipped: Int)

enum class Conflict(val label: String) {
    Rename("Keep both"),
    Overwrite("Overwrite"),
    Skip("Skip")
}

object Archives {
    private class State {
        var encrypted = false
    }

    private const val BLOCK = 64L * 1024
    private const val LIMIT = 200_000
    private val single = setOf("gz", "bz2", "xz", "zst", "lz4", "lzma", "z")
    private val containers = setOf(
        "zip", "zipx", "rar", "7z", "tar", "tgz", "tbz", "tbz2", "txz", "tzst",
        "iso", "cab", "cpio", "ar", "deb", "rpm", "lha", "lzh"
    )
    private val packages = setOf("jar", "aar", "apk", "apks", "xapk", "cbz", "cbr", "cb7")
    private val split = Regex("(?i).+\\.(zip|7z|rar|tar)\\.001")
    private val partRar = Regex("(?i)(.*\\.part)(\\d+)(\\.rar)")

    fun supports(file: File): Boolean {
        val extension = file.extension.lowercase()
        return extension in containers || extension in single || split.matches(file.name)
    }

    fun browsable(file: File): Boolean = supports(file) || file.extension.lowercase() in packages

    fun baseName(file: File): String {
        var name = file.name.replace(Regex("(?i)\\.001$"), "")
        name = name.substringBeforeLast('.', name)
        name = name.replace(Regex("(?i)\\.(tar|part\\d+)$"), "")
        return name.ifEmpty { "Extracted" }
    }

    fun parts(file: File): List<File> {
        val parent = file.parentFile ?: return listOf(file)
        fun sequence(first: Int, name: (Int) -> String) =
            generateSequence(first) { it + 1 }.map { File(parent, name(it)) }.takeWhile { it.isFile }.toList()

        val numbered = partRar.matchEntire(file.name)
        val found = when {
            numbered != null -> {
                val (prefix, digits, suffix) = numbered.destructured
                sequence(1) { prefix + it.toString().padStart(digits.length, '0') + suffix }
            }
            split.matches(file.name) -> sequence(1) { file.nameWithoutExtension + "." + it.toString().padStart(3, '0') }
            file.extension.equals("rar", ignoreCase = true) ->
                listOf(file) + sequence(0) { file.nameWithoutExtension + ".r" + it.toString().padStart(2, '0') }
            else -> emptyList()
        }
        return found.ifEmpty { listOf(file) }
    }

    fun read(file: File, password: String, progress: (Int, String) -> Unit = { _, _ -> }, check: () -> Unit): ArchiveInfo = reading(file, password) { archive, state ->
        val items = ArrayList<ArchiveItem>()
        var entry = Archive.readNextHeader(archive)
        while (entry != 0L) {
            check()
            item(file, entry)?.let {
                items.add(it)
                if (items.size and 127 == 0) progress(items.size, it.path)
                if (it.encrypted) state.encrypted = true
            }
            if (items.size > LIMIT) throw IOException("Archive has too many entries")
            entry = Archive.readNextHeader(archive)
        }
        val format = Archive.formatName(archive)?.toString(Charsets.UTF_8).orEmpty()
        val encrypted = state.encrypted || Archive.readHasEncryptedEntries(archive) == 1
        ArchiveInfo(items, format, encrypted, parts(file).size)
    }

    fun extract(
        file: File,
        destination: File?,
        password: String,
        selected: Set<String>,
        conflict: Conflict,
        check: () -> Unit,
        progress: (String, Long) -> Unit
    ): ExtractCount = reading(file, password) { archive, state ->
        if (destination != null && !destination.isDirectory && !destination.mkdirs()) {
            throw IOException("Cannot create ${destination.name}")
        }
        val sources = parts(file).map { it.canonicalPath }.toSet()
        val buffer = ByteBuffer.allocateDirect(BLOCK.toInt())
        var files = 0
        var skipped = 0
        var done = 0L
        var entry = Archive.readNextHeader(archive)
        while (entry != 0L) {
            check()
            val item = item(file, entry)
            if (item?.encrypted == true) state.encrypted = true
            if (item == null) {
                skipped++
            } else if (included(item.path, selected)) {
                var target = destination?.let { File(it, item.path) }
                if (target != null && !Files.isInside(target, destination!!)) {
                    skipped++
                } else if (item.directory) {
                    if (target != null && !target.isDirectory && !target.mkdirs()) {
                        throw IOException("Cannot create ${item.name}")
                    }
                } else if (target != null && target.exists() && conflict == Conflict.Skip) {
                    skipped++
                } else {
                    val parent = target?.parentFile
                    if (parent != null && !parent.isDirectory && !parent.mkdirs()) {
                        throw IOException("Cannot create ${parent.name}")
                    }
                    if (target != null && target.exists() &&
                        (conflict == Conflict.Rename || target.isDirectory || target.canonicalPath in sources)
                    ) {
                        target = Files.unique(parent!!, target.name)
                    }
                    val temp = parent?.let { File.createTempFile(".extract", null, it) }
                    try {
                        val output = temp?.let { FileOutputStream(it) }
                        output.use { stream ->
                            while (true) {
                                check()
                                buffer.clear()
                                Archive.readData(archive, buffer)
                                if (buffer.position() == 0) break
                                done += buffer.position()
                                buffer.flip()
                                if (stream != null) while (buffer.hasRemaining()) stream.channel.write(buffer)
                                progress(item.path, done)
                            }
                        }
                        if (temp != null && target != null) {
                            if (!temp.renameTo(target)) throw IOException("Cannot write ${target.name}")
                            if (item.modified > 0) target.setLastModified(item.modified)
                        }
                        files++
                    } finally {
                        temp?.delete()
                    }
                }
            }
            entry = Archive.readNextHeader(archive)
        }
        ExtractCount(files, skipped)
    }

    fun entry(cache: File, source: File, item: ArchiveItem, password: String, check: () -> Unit): File {
        val key = (source.absolutePath + source.lastModified()).hashCode().toUInt()
        val folder = File(cache, "shared/archive-$key")
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Cannot prepare ${item.name}")
        if (item.size > folder.usableSpace) throw IOException("Not enough free space")
        val count = extract(source, folder, password, setOf(item.path), Conflict.Overwrite, check) { _, _ -> }
        val target = File(folder, item.path)
        if (count.files == 0 || !target.isFile) throw IOException("Cannot open ${item.name}")
        return target
    }

    fun included(path: String, selected: Set<String>): Boolean =
        selected.isEmpty() || generateSequence(path) { it.substringBeforeLast('/', "").ifEmpty { null } }
            .any { it in selected }

    fun tree(items: List<ArchiveItem>): Map<String, List<ArchiveItem>> {
        val nodes = LinkedHashMap<String, ArchiveItem>()
        val sizes = HashMap<String, Long>()
        items.forEach { item ->
            if (!item.directory || item.path !in nodes) nodes[item.path] = item
            var parent = item.parent
            while (parent.isNotEmpty()) {
                if (parent !in nodes) nodes[parent] = ArchiveItem(parent, 0L, 0L, true, false)
                sizes[parent] = (sizes[parent] ?: 0L) + item.size
                parent = parent.substringBeforeLast('/', "")
            }
        }
        return nodes.values
            .map { if (it.directory) it.copy(size = sizes[it.path] ?: 0L) else it }
            .groupBy { it.parent }
            .mapValues { group -> group.value.sortedWith(compareBy({ !it.directory }, { it.name.lowercase() })) }
    }

    private fun item(file: File, entry: Long): ArchiveItem? {
        val type = ArchiveEntry.filetype(entry)
        if (type == ArchiveEntry.AE_IFLNK || ArchiveEntry.hardlink(entry) != null) return null
        var name = ArchiveEntry.pathnameUtf8(entry)
            ?: ArchiveEntry.pathname(entry)?.toString(Charsets.UTF_8)
            ?: return null
        if (name == "data" && file.extension.lowercase() in single) name = file.nameWithoutExtension
        val segments = name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.isEmpty() || segments.any { it == ".." }) return null
        return ArchiveItem(
            path = segments.joinToString("/"),
            size = if (ArchiveEntry.sizeIsSet(entry)) ArchiveEntry.size(entry) else 0L,
            modified = if (ArchiveEntry.mtimeIsSet(entry)) ArchiveEntry.mtime(entry) * 1000 else 0L,
            directory = type == ArchiveEntry.AE_IFDIR,
            encrypted = ArchiveEntry.isEncrypted(entry)
        )
    }

    fun totalSize(file: File): Long = parts(file).sumOf { it.length() }

    fun consumed(file: File): Long {
        val list = parts(file)
        val paths = list.map { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
        val descriptors = File("/proc/self/fd").listFiles() ?: return 0L
        var best = 0L
        for (descriptor in descriptors) {
            val index = paths.indexOf(runCatching { descriptor.canonicalPath }.getOrNull())
            if (index < 0) continue
            val position = runCatching {
                File("/proc/self/fdinfo/${descriptor.name}").useLines { lines ->
                    lines.firstOrNull { it.startsWith("pos:") }?.substringAfter(':')?.trim()?.toLong()
                }
            }.getOrNull() ?: continue
            best = maxOf(best, list.take(index).sumOf { it.length() } + position)
        }
        return best
    }

    fun acceptsPassword(file: File): Boolean =
        file.name.contains(".zip", ignoreCase = true) || file.extension.lowercase() in packages + "zipx"

    private fun <T> reading(file: File, password: String, block: (Long, State) -> T): T {
        var archive = 0L
        val state = State()
        try {
            archive = Archive.readNew()
            Archive.setCharset(archive, "UTF-8".toByteArray())
            Archive.readSupportFilterAll(archive)
            supportFormats(archive)
            if (file.extension.lowercase() in single) Archive.readSupportFormatRaw(archive)
            if (password.isNotEmpty()) Archive.readAddPassphrase(archive, password.toByteArray())
            val files = parts(file).map { it.absolutePath.toByteArray() }
            if (files.size > 1) {
                Archive.readOpenFileNames(archive, files.toTypedArray(), BLOCK)
            } else {
                Archive.readOpenFileName(archive, files.first(), BLOCK)
            }
            return block(archive, state)
        } catch (error: ArchiveException) {
            throw IOException(explain(file, password, error.message.orEmpty(), state.encrypted), error)
        } finally {
            if (archive != 0L) Archive.readFree(archive)
        }
    }

    private fun supportFormats(archive: Long) {
        listOf<(Long) -> Unit>(
            Archive::readSupportFormat7zip,
            Archive::readSupportFormatAr,
            Archive::readSupportFormatCab,
            Archive::readSupportFormatCpio,
            Archive::readSupportFormatIso9660,
            Archive::readSupportFormatLha,
            Archive::readSupportFormatRar,
            Archive::readSupportFormatRar5,
            Archive::readSupportFormatTar,
            Archive::readSupportFormatZip
        ).forEach { support -> runCatching { support(archive) } }
    }

    private fun explain(file: File, password: String, reason: String, encrypted: Boolean): String {
        val locked = listOf("passphrase", "encrypt", "decrypt").any { reason.contains(it, ignoreCase = true) }
        val capable = acceptsPassword(file)
        return when {
            !capable && (locked || encrypted) -> "Encrypted RAR and 7z archives are not supported"
            capable && locked && password.isEmpty() -> "This archive needs a password"
            capable && locked -> "Wrong password"
            capable && encrypted && password.isNotEmpty() -> "Extraction failed, check the password. $reason"
            !capable -> "Cannot read this archive, it may be encrypted or damaged. $reason"
            else -> reason.ifEmpty { "Archive is damaged or unsupported" }
        }
    }
}
