package app.pulse.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Brings the always-on watch link back after the phone restarts, the app is updated, or a Bluetooth device (the watch)
 * connects to the phone while the app's service is not running, for example because the system stopped it.
 */
internal class LiveLinkBootReceiver : BroadcastReceiver() {
    private companion object {
        val STARTERS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in STARTERS) return
        val pending = goAsync()
        val entry = EntryPointAccessors.fromApplication(context.applicationContext, SyncEntryPoint::class.java)
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val preferences = entry.preferences().preferences.first()
                if (preferences.forwardNotifications || preferences.autoSync) applyLiveLink(context.applicationContext, true)
            } finally {
                pending.finish()
            }
        }
    }
}
