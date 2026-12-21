package com.togg.trux.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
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
            showAppChooser()
        })

        setContentView(layout)
    }

    private fun showAppChooser() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val applications = packageManager.queryIntentActivities(intent, 0)
            .sortedBy { it.loadLabel(packageManager).toString() }
        val labels = applications.map { it.loadLabel(packageManager).toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Applications")
            .setItems(labels) { _, selected ->
                val activity = applications[selected].activityInfo
                startActivity(Intent(Intent.ACTION_MAIN).apply {
                    component = ComponentName(activity.packageName, activity.name)
                    addCategory(Intent.CATEGORY_LAUNCHER)
                })
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun commandButton(label: String, action: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
    }
}
