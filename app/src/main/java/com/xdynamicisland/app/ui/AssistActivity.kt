package com.xdynamicisland.app.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import com.xdynamicisland.app.XApp
import com.xdynamicisland.app.overlay.IslandService

/** Opened by long-pressing Home once JARVIS is the default assist app. */
class AssistActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Settings.canDrawOverlays(this)) {
            val repo = (application as XApp).settings
            repo.save(repo.load().copy(enabled = true))
            IslandService.send(this, IslandService.ACTION_LISTEN)
        } else {
            startActivity(Intent(this, MainActivity::class.java))
        }
        finish()
    }
}
