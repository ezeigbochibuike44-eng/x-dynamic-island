package com.xdynamicisland.app.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.xdynamicisland.app.XApp

/** Brings the island back after a restart if it was on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if ((context.applicationContext as XApp).settings.load().enabled) IslandService.send(context)
    }
}
