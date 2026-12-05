package com.file.manager.v2.access

import android.os.IBinder
import com.topjohnwu.superuser.nio.FileSystemManager
import kotlin.system.exitProcess

class ShizukuFiles : IShizukuFiles.Stub() {
    override fun destroy() {
        exitProcess(0)
    }

    override fun fileSystem(): IBinder = FileSystemManager.getService()
}
