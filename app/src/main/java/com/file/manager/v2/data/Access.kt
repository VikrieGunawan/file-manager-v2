package com.file.manager.v2.data

import android.content.pm.PackageManager
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import rikka.shizuku.Shizuku

object Access {
    data class Entry(val name: String, val directory: Boolean, val size: Long, val modified: Long)

    @Volatile var rootAvailable = false
        internal set

    @Volatile var shizukuAvailable = false
        internal set

    fun shizukuRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun shizukuGranted(): Boolean = shizukuRunning() &&
        runCatching { Shizuku.checkSelfPermission() }.getOrNull() == PackageManager.PERMISSION_GRANTED

    fun requestShizuku() {
        if (shizukuRunning() && !shizukuGranted()) runCatching { Shizuku.requestPermission(7) }
    }

    /** Android/data and Android/obb of any storage are hidden from normal apps since Android 11. */
    fun isRestrictedArea(file: File): Boolean {
        val path = file.absolutePath
        val index = path.lastIndexOf("/Android/")
        if (index < 0) return false
        val rest = path.substring(index + 9)
        return rest == "data" || rest == "obb" || rest.startsWith("data/") || rest.startsWith("obb/")
    }

    /** Whether the file can be reached through Shizuku (restricted folders only) or root (any path). */
    fun supports(file: File): Boolean = rootAvailable || (shizukuAvailable && isRestrictedArea(file))

    fun probeRoot(): Boolean = runCatching {
        execute("id", root = true, timeout = 8000).toString(Charsets.UTF_8).contains("uid=0")
    }.getOrDefault(false)

    private fun execute(command: String, root: Boolean, input: ByteArray? = null, timeout: Long = 20_000): ByteArray {
        val process = if (root) {
            ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        } else {
            Shizuku.newProcess(arrayOf("sh", "-c", "$command 2>&1"), null, null)
        }
        val output = ByteArrayOutputStream()
        thread(isDaemon = true) { runCatching { process.errorStream.readBytes() } }
        val reader = thread(isDaemon = true) {
            runCatching {
                process.inputStream.use { stream ->
                    val buffer = ByteArray(16384)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                    }
                }
            }
        }
        try {
            process.outputStream.use { stream -> if (input != null) stream.write(input) }
            try {
                if (!process.waitFor(timeout, TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly()
                    throw IOException("Privileged operation timed out")
                }
            } catch (interrupted: InterruptedException) {
                process.destroyForcibly()
                throw IOException("Privileged operation interrupted")
            }
            reader.join(3000)
            val bytes = output.toByteArray()
            val code = runCatching { process.exitValue() }.getOrDefault(-1)
            if (code != 0) {
                throw IOException(
                    bytes.toString(Charsets.UTF_8).trim().take(160).ifEmpty { "Privileged operation failed" }
                )
            }
            return bytes
        } finally {
            runCatching { process.destroy() }
        }
    }

    private fun run(command: String, input: ByteArray? = null, timeout: Long = 20_000): ByteArray =
        execute(command, root = rootAvailable, input = input, timeout = timeout)

    private fun guarded(file: File) {
        if (!supports(file)) throw IOException("No Shizuku or root access")
    }

    private fun quote(value: String) = "'" + value.replace("'", "'\\''") + "'"

    private fun parseEntry(line: String): Entry? {
        val first = line.indexOf('|')
        if (first < 1) return null
        val second = line.indexOf('|', first + 1)
        if (second < 0) return null
        val third = line.indexOf('|', second + 1)
        if (third < 0) return null
        return runCatching {
            Entry(
                name = line.substring(third + 1).substringAfterLast('/'),
                directory = line.substring(0, first).contains("directory", ignoreCase = true),
                size = line.substring(first + 1, second).toLong(),
                modified = line.substring(second + 1, third).toLong() * 1000L
            )
        }.getOrNull()
    }

    fun stat(file: File): Entry? {
        guarded(file)
        val path = quote(file.absolutePath)
        // stat -L gagal pada symlink rusak; fallback tanpa dereference.
        val line = run("stat -Lc '%F|%s|%Y|%n' -- $path 2>/dev/null || stat -c '%F|%s|%Y|%n' -- $path")
            .toString(Charsets.UTF_8)
            .lineSequence()
            .firstOrNull()
        return line?.let(::parseEntry)
    }

    fun list(directory: File): List<Entry> {
        guarded(directory)
        // Skrip per-entry: satu entry gagal (mis. symlink rusak) hanya dilewati,
        // seluruh daftar tetap terbaca dan find selalu berakhir sukses.
        return run(
            "find ${quote(directory.absolutePath)} -mindepth 1 -maxdepth 1 -exec sh -c " +
                "'for f in \"\$@\"; do stat -Lc \"%F|%s|%Y|%n\" -- \"\$f\" 2>/dev/null || " +
                "stat -c \"%F|%s|%Y|%n\" -- \"\$f\" 2>/dev/null || true; done' sh {} +"
        ).toString(Charsets.UTF_8).lineSequence()
            .mapNotNull(::parseEntry)
            .filter { it.name != "." && it.name != ".." }
            .toList()
    }

    fun delete(file: File) {
        guarded(file)
        run("rm -rf -- ${quote(file.absolutePath)}")
    }

    fun mkdir(file: File) {
        guarded(file)
        run("mkdir -- ${quote(file.absolutePath)}")
    }

    fun create(file: File) {
        guarded(file)
        run("touch -- ${quote(file.absolutePath)}")
    }

    fun move(source: File, target: File) {
        guarded(source)
        run("mv -f -- ${quote(source.absolutePath)} ${quote(target.absolutePath)}")
    }

    fun copy(source: File, target: File) {
        guarded(source)
        run("cp -Rf -- ${quote(source.absolutePath)} ${quote(target.absolutePath)}")
    }

    fun read(file: File, limit: Long): ByteArray {
        guarded(file)
        return run("cat -- ${quote(file.absolutePath)} | head -c $limit")
    }

    fun write(file: File, content: ByteArray) {
        guarded(file)
        val target = quote(file.absolutePath)
        val temporary = quote(file.absolutePath + ".v2tmp")
        run("cat > $temporary && mv -f -- $temporary $target || { rm -f -- $temporary; false; }", input = content)
    }

    fun checksum(file: File): String {
        guarded(file)
        val hash = run("sha256sum -- ${quote(file.absolutePath)}")
            .toString(Charsets.UTF_8).trim().split(' ', limit = 2).firstOrNull()
        if (hash == null || hash.length != 64) throw IOException("Unavailable")
        return hash
    }

    fun totalSize(file: File): Long {
        guarded(file)
        return runCatching {
            run("find ${quote(file.absolutePath)} -type f -exec stat -Lc %s -- {} +")
                .toString(Charsets.UTF_8).lineSequence().mapNotNull { it.toLongOrNull() }.sum()
        }.getOrElse {
            val kilobytes = run("du -sk -- ${quote(file.absolutePath)}")
                .toString(Charsets.UTF_8).trim().lineSequence().firstOrNull()
                ?.split(Regex("\\s+"))?.firstOrNull()?.toLongOrNull()
            kilobytes?.times(1024L) ?: throw IOException("Cannot measure ${file.name}")
        }
    }

    fun shellCopy(source: File, target: File) {
        guarded(source)
        run("dd if=${quote(source.absolutePath)} of=${quote(target.absolutePath)}", timeout = 60_000)
    }
}
