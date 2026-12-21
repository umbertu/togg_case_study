package com.togg.trux.launcher

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout

class TruXLauncherActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setPadding(48, 48, 48, 48)
        }

        layout.addView(commandButton("Vehicle Monitor") {
            startActivity(packageManager.getLaunchIntentForPackage(LauncherPolicy.VEHICLE_MONITOR_PACKAGE))
        })
        layout.addView(commandButton("Open apps") {
            startActivity(android.content.Intent(android.content.Intent.ACTION_ALL_APPS))
        })

        setContentView(layout)
    }

    private fun commandButton(label: String, action: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
    }
}
