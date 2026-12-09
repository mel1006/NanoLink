package com.example.nanolink.canvas

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

object CanvasLanAccess {
    const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

    fun isGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 37 ||
            context.applicationInfo.targetSdkVersion < 37 ||
            context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
}
