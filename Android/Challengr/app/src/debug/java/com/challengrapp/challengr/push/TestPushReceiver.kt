package com.challengrapp.challengr.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Mitteilung ohne Firebase auslösen (nur Debug-Build), Werte wie `PushService.fcmMessage`:
 * `adb shell am broadcast -n com.challengrapp.challengr/.push.TestPushReceiver --es kind GIFT --es title …`
 */
class TestPushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Push.init(context)
        val extras = intent.extras ?: return
        Push.show(extras.keySet().associateWith { extras.getString(it).orEmpty() })
    }
}
