package com.file.manager.v2.access

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.topjohnwu.superuser.Shell
import com.topjohnwu.superuser.ipc.RootService
import com.topjohnwu.superuser.nio.ExtendedFile
import com.topjohnwu.superuser.nio.FileSystemManager
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files as NioFiles
import rikka.shizuku.Shizuku

data class AccessState(
    val root: Boolean = false,
    val rootPending: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizuku: Boolean = false
)

object Access {
    private const val REQUEST = 4021

    private val protectedPath =
        Regex("(?i)^(/storage/(emulated/\\d+|self/primary|[^/]+)|/sdcard|/data/media/\\d+)/Android/(data|obb)(/.*)?$")
    private val storagePath = Regex("^/storage/(emulated/\\d+|(?!emulated(/|$)|self(/|$))[^/]+)(/.*)?$")

    @Volatile
    private var rootFiles: FileSystemManager? = null

    @Volatile
    private var shizukuFiles: FileSystemManager? = null

    @Volatile
    var rootBrowsing = false

    private var own = emptyList<String>()
    private var rootPending = false
    private var shizukuBinding = false
    private var started = false
    private var listener: () -> Unit = {}
    private var rootResult: ((Boolean) -> Unit)? = null
    private lateinit var application: Context

    private val rootConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            rootFiles = runCatching { FileSystemManager.getRemote(service) }.getOrNull()
            finishRoot(rootFiles != null)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            rootFiles = null
            listener()
        }
    }

    private val shizukuConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            shizukuBinding = false
            shizukuFiles = runCatching {
                FileSystemManager.getRemote(IShizukuFiles.Stub.asInterface(service).fileSystem())
            }.getOrNull()
            listener()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            shizukuBinding = false
            shizukuFiles = null
            listener()
        }
    }

    fun start(context: Context, onChange: () -> Unit) {
        application = context.applicationContext
        listener = onChange
        own = listOf(application.applicationInfo.dataDir, "/data/data/${application.packageName}")
        if (started) return
        started = true
        runCatching {
            Shell.setDefaultBuilder(Shell.Builder.create().setFlags(Shell.FLAG_MOUNT_MASTER).setTimeout(30))
        }
        Shizuku.addBinderReceivedListenerSticky {
            connectShizuku()
            listener()
        }
        Shizuku.addBinderDeadListener {
            shizukuBinding = false
            shizukuFiles = null
            listener()
        }
        Shizuku.addRequestPermissionResultListener { code, result ->
            if (code == REQUEST && result == PackageManager.PERMISSION_GRANTED) connectShizuku()
            listener()
        }
    }

    fun state() = AccessState(
        root = rootFiles != null,
        rootPending = rootPending,
        shizukuRunning = shizukuRunning(),
        shizuku = shizukuFiles != null
    )

    fun connectRoot(result: (Boolean) -> Unit) {
        if (rootFiles != null) {
            result(true)
            return
        }
        if (rootPending) return
        rootPending = true
        rootResult = result
        listener()
        Shell.getShell { shell ->
            if (shell.isRoot) {
                runCatching { RootService.bind(Intent(application, RootFiles::class.java), rootConnection) }
                    .onFailure { finishRoot(false) }
            } else {
                runCatching { shell.close() }
                finishRoot(false)
            }
        }
    }

    fun requestShizuku(): String? {
        if (!shizukuRunning()) return "Shizuku is not running"
        return runCatching {
            when {
                Shizuku.isPreV11() || Shizuku.getVersion() < 10 -> "Please update Shizuku"
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> {
                    connectShizuku()
                    null
                }
                Shizuku.shouldShowRequestPermissionRationale() -> "Allow this app inside Shizuku"
                else -> {
                    Shizuku.requestPermission(REQUEST)
                    null
                }
            }
        }.getOrElse { "Cannot connect to Shizuku" }
    }

    fun connectShizuku() {
        if (shizukuFiles != null || shizukuBinding || !shizukuRunning()) return
        runCatching {
            if (Shizuku.isPreV11() || Shizuku.getVersion() < 10) return
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return
            val component = ComponentName(application.packageName, ShizukuFiles::class.java.name)
            val version = application.packageManager.getPackageInfo(application.packageName, 0).longVersionCode.toInt()
            val arguments = Shizuku.UserServiceArgs(component)
                .daemon(false)
                .processNameSuffix("files")
                .version(version)
            shizukuBinding = true
            Shizuku.bindUserService(arguments, shizukuConnection)
        }.onFailure { shizukuBinding = false }
    }

    fun isProtected(file: File): Boolean = protectedPath.matches(file.absolutePath)

    fun isElevated(file: File): Boolean = manager(file) != null

    fun isSpecial(file: File): Boolean = isProtected(file) || isElevated(file)

    fun resolve(file: File): File {
        val manager = manager(file)
        return when {
            manager != null -> manager.getFile(file.absolutePath)
            file is ExtendedFile -> File(file.absolutePath)
            else -> file
        }
    }

    fun isLink(file: File): Boolean = if (file is ExtendedFile) {
        file.isSymlink
    } else {
        runCatching { NioFiles.isSymbolicLink(file.toPath()) }.getOrDefault(false)
    }

    fun input(file: File): InputStream {
        val target = resolve(file)
        return if (target is ExtendedFile) target.newInputStream() else FileInputStream(target)
    }

    fun output(file: File): OutputStream {
        val target = resolve(file)
        return if (target is ExtendedFile) target.newOutputStream(false) else FileOutputStream(target)
    }

    private fun manager(file: File): FileSystemManager? {
        val path = file.absolutePath
        return when {
            protectedPath.matches(path) -> rootFiles ?: shizukuFiles
            !rootBrowsing || storagePath.matches(path) -> null
            own.any { path == it || path.startsWith("$it/") } -> null
            else -> rootFiles
        }
    }

    private fun shizukuRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    private fun finishRoot(success: Boolean) {
        rootPending = false
        val result = rootResult
        rootResult = null
        result?.invoke(success)
        listener()
    }
}
