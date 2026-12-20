package com.togg.trux.launcher

object LauncherPolicy {

    const val VEHICLE_MONITOR_PACKAGE = "com.togg.trux.vehicle"

    fun supportedCategories(): Set<String> {
        return setOf("android.intent.category.HOME", "android.intent.category.DEFAULT")
    }
}
