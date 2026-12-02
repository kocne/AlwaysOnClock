package com.example.alwaysonclock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** 태블릿을 켜면 시계를 자동으로 다시 시작 (이전에 켜 둔 경우만) */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!Prefs(context).enabled) return
        if (!Settings.canDrawOverlays(context)) return
        context.startForegroundService(Intent(context, ClockService::class.java))
    }
}
