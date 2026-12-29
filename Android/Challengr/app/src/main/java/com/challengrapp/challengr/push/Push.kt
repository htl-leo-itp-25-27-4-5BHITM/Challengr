package com.challengrapp.challengr.push

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.challengrapp.challengr.BuildConfig
import com.challengrapp.challengr.MainActivity
import com.challengrapp.challengr.R
import com.challengrapp.challengr.logic.PushKind
import com.challengrapp.challengr.logic.PushText
import com.challengrapp.challengr.net.Api
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/**
 * Mitteilungen über Firebase (wie iOS `PushRegistration`): Gerät beim Server anmelden und merken, worauf getippt wurde.
 * Der Server schickt nur etwas, wenn die App zu ist; offen zeigt sie alles selbst.
 * Ohne `google-services.json` gebaut ist `available` falsch und alles hier tut nichts.
 */
object Push {
    const val PERMISSION = "android.permission.POST_NOTIFICATIONS"
    private const val CHANNEL = "spieler"
    private const val EXTRA_KIND = "push_kind"
    private const val WANTED = "notificationsEnabled"
    private const val ASKED = "notificationsAsked"
    /** Spieler, für den dieses Gerät angemeldet ist; ohne ihn zeigt die App keine Mitteilung mehr */
    private const val PLAYER = "pushPlayer"

    private lateinit var app: Context
    private val prefs by lazy { app.getSharedPreferences("app", Context.MODE_PRIVATE) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var appVisible = false
    private var deleting: Task<Void>? = null

    /** Zuletzt angetippte Mitteilung; die Karte reagiert darauf und setzt sie zurück. */
    val tapped = MutableStateFlow<PushKind?>(null)

    fun init(context: Context) {
        if (!::app.isInitialized) app = context.applicationContext
    }

    val available: Boolean get() = FirebaseApp.getApps(app).isNotEmpty()

    fun missingPermission() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    private val wanted get() = prefs.getBoolean(WANTED, true)

    fun setWanted(on: Boolean) = prefs.edit { putBoolean(WANTED, on) }

    /** Gewünscht und vom System erlaubt */
    fun active() = available && wanted && NotificationManagerCompat.from(app).areNotificationsEnabled()

    /** Von selbst nur einmal fragen; danach geht es über die Einstellungen. */
    fun shouldAsk(): Boolean {
        if (!available || !wanted || !missingPermission() || prefs.getBoolean(ASKED, false)) return false
        prefs.edit { putBoolean(ASKED, true) }
        return true
    }

    /** Bei jedem Start: Das Token kann sich ändern, und am Server gehört es immer dem zuletzt angemeldeten Spieler. */
    fun register(playerId: String) {
        if (!active()) return
        prefs.edit { putString(PLAYER, playerId) }
        // Läuft das Löschen vom Ausschalten noch, käme das alte Token und wäre gleich darauf ungültig
        (deleting ?: Tasks.forResult(null)).addOnCompleteListener {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) upload(playerId, task.result)
                else Log.w("Push", "Kein Token: ${task.exception?.message}")
            }
        }
    }

    internal fun tokenChanged(token: String) {
        prefs.getString(PLAYER, null)?.let { upload(it, token) }
    }

    @Serializable
    private data class DeviceDto(val token: String, val topic: String, val sandbox: Boolean, val platform: String)

    private fun upload(playerId: String, token: String) {
        scope.launch {
            // Inzwischen abgemeldet?
            if (prefs.getString(PLAYER, null) != playerId) return@launch
            try {
                Api.post("api/push/token", Api.json.encodeToString(DeviceDto(token, BuildConfig.APPLICATION_ID, BuildConfig.DEBUG, "android")))
            } catch (e: Exception) {
                Log.w("Push", "Anmelden fehlgeschlagen: ${e.message}") // nächster Versuch beim nächsten Start
            }
        }
    }

    /**
     * Abgemeldet oder Mitteilungen aus. Löscht das Token bei Google, der Server vergisst es beim nächsten Versuch.
     * Das braucht keinen Login mehr. Klappt es ohne Netz nicht, verwirft [show] die Nachricht.
     */
    fun unregister() {
        prefs.edit { remove(PLAYER) }
        if (available) deleting = FirebaseMessaging.getInstance().deleteToken()
    }

    fun setAppVisible(visible: Boolean) {
        appVisible = visible
        if (visible) NotificationManagerCompat.from(app).cancelAll() // die App zeigt jetzt alles selbst
    }

    fun onTapped(intent: Intent) {
        PushKind.from(intent.getStringExtra(EXTRA_KIND))?.let { tapped.value = it }
    }

    fun openSystemSettings(context: Context) {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }

    @SuppressLint("MissingPermission") // active() prüft sie
    internal fun show(data: Map<String, String>) {
        if (appVisible || !active() || prefs.getString(PLAYER, null) == null) return
        val title = PushText.of(data, "title") { id, args -> app.getString(id, *args) } ?: return
        val body = PushText.of(data, "body") { id, args -> app.getString(id, *args) }
        val manager = NotificationManagerCompat.from(app)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, app.getString(R.string.push_channel), NotificationManager.IMPORTANCE_HIGH)
        )
        val kind = data["kind"].orEmpty()
        val open = Intent(app, MainActivity::class.java).putExtra(EXTRA_KIND, kind)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // Je Art und Absender eine Mitteilung: Eine neue Anfrage ersetzt die alte
        val tag = "$kind|${data["from_id"].orEmpty()}"
        manager.notify(
            tag, 0,
            NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_push)
                .setColor(0xFFE0322B.toInt())
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(
                    PendingIntent.getActivity(app, tag.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                )
                .build(),
        )
    }
}

/** Nimmt Nachrichten von Firebase an, auch wenn die App nicht läuft. */
@SuppressLint("MissingFirebaseInstanceTokenRefresh")
class PushReceiver : FirebaseMessagingService() {
    override fun onCreate() {
        super.onCreate()
        Push.init(this)
        com.challengrapp.challengr.auth.AuthManager.init(this)
    }

    override fun onMessageReceived(message: RemoteMessage) = Push.show(message.data)

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) = Push.tokenChanged(token)
}
