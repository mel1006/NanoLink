package com.example.nanolink

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import com.example.nanolink.canvas.CanvasLanAccess
import com.example.nanolink.domain.DashboardModel
import com.example.nanolink.domain.DashboardState
import com.example.nanolink.domain.DiscoveredController
import com.example.nanolink.domain.SyncSettings
import com.example.nanolink.ui.NanoLinkScreen
import com.example.nanolink.ui.theme.NanoLinkTheme
import kotlinx.coroutines.flow.StateFlow

class MainActivity : ComponentActivity() {
    private val nanoLink: NanoLinkApplication get() = application as NanoLinkApplication
    private val dashboard: DashboardController get() = nanoLink.dashboard
    private val lanPermission: ActivityResultLauncher<String> =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            getPreferences(MODE_PRIVATE).edit { putBoolean(LAN_REQUESTED, true) }
            refresh()
        }
    private val alarmDisplayReceiver: BroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            dashboard.refresh()
        }
    }

    private val model: DashboardModel = object : DashboardModel {
        override val state: StateFlow<DashboardState> get() = dashboard.state

        override fun updateSettings(update: (SyncSettings) -> SyncSettings) = dashboard.updateSettings(update)
        override fun pair(host: String) = dashboard.pair(host)
        override fun discover() = dashboard.discover()
        override fun selectDiscovered(controller: DiscoveredController) = dashboard.selectDiscovered(controller)
        override fun testLight() = dashboard.testLight()
        override fun openExactAlarmAccess() = startActivity(nanoLink.alarmSync.exactAlarmAccessIntent())
        override fun requestLocalNetworkAccess() {
            if (CanvasLanAccess.isGranted(this@MainActivity)) return
            val permission = CanvasLanAccess.PERMISSION
            val previouslyRequested = getPreferences(MODE_PRIVATE).getBoolean(LAN_REQUESTED, false)
            if (previouslyRequested && !shouldShowRequestPermissionRationale(permission)) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            } else {
                lanPermission.launch(permission)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NanoLinkTheme {
                NanoLinkScreen(model)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(
            alarmDisplayReceiver,
            IntentFilter().apply {
                addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
                addAction(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
            RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onStop() {
        unregisterReceiver(alarmDisplayReceiver)
        super.onStop()
    }

    private fun refresh() {
        dashboard.refresh()
        nanoLink.alarmSync.requestReconcile()
    }

    private companion object {
        const val LAN_REQUESTED = "lan_permission_requested"
    }
}
