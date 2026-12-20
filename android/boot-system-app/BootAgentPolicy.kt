package com.togg.trux.boot

object BootAgentPolicy {

    fun shouldStart(action: String?): Boolean {
        return action == "android.intent.action.BOOT_COMPLETED" ||
            action == "android.intent.action.LOCKED_BOOT_COMPLETED"
    }
}
