package com.file.manager.v2.access

import android.content.Intent
import android.os.IBinder
import com.topjohnwu.superuser.ipc.RootService
import com.topjohnwu.superuser.nio.FileSystemManager

class RootFiles : RootService() {
    override fun onBind(intent: Intent): IBinder = FileSystemManager.getService()
}
