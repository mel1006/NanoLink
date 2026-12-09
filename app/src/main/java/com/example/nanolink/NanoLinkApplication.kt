package com.example.nanolink

import android.app.Application
import com.example.nanolink.alarm.AndroidAlarmSource
import com.example.nanolink.canvas.CanvasLanAccess
import com.example.nanolink.canvas.NanoleafCanvasController
import com.example.nanolink.data.DataStoreAppStore
import com.example.nanolink.sync.AndroidAlarmSync

class NanoLinkApplication : Application() {
    lateinit var alarmSync: AndroidAlarmSync
        private set

    internal lateinit var dashboard: DashboardController
        private set

    override fun onCreate() {
        super.onCreate()
        val store = DataStoreAppStore(this)
        val alarms = AndroidAlarmSource(this)
        val canvas = NanoleafCanvasController(this)
        alarmSync = AndroidAlarmSync(this, store, alarms, canvas)
        dashboard = DashboardController(store, alarms, canvas, alarmSync) {
            CanvasLanAccess.isGranted(this)
        }
        alarmSync.start()
    }
}
