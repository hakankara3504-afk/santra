package com.santra.skor.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.santra.domain.AlertTopics
import com.santra.domain.AlertType
import com.santra.domain.LocalAlerts
import com.santra.domain.Match
import com.santra.skor.MainActivity
import com.santra.skor.R
import com.santra.skor.data.FavoriteRepository
import com.santra.skor.data.local.NoticeDao
import com.santra.skor.data.local.NoticeEntity
import com.santra.skor.data.local.SettingsStore
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.coroutines.resume

/** `google-services.json` projeye eklenmediyse Firebase başlamaz ve bu `false` döner. */
fun firebaseReady(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

@Singleton
class Notifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notices: NoticeDao,
) {
    fun createChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(GOALS, "Goller", NotificationManager.IMPORTANCE_HIGH).apply { description = "Gol, penaltı ve kırmızı kart" },
        )
        manager.createNotificationChannel(
            NotificationChannel(MATCH, "Maç durumu", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Başlangıç, devre arası ve sonuç" },
        )
    }

    fun allowed(): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    @SuppressLint("MissingPermission") // allowed() denetliyor
    suspend fun show(type: AlertType, title: String, body: String, sport: String, matchId: String) {
        notices.add(NoticeEntity(type = type.key, title = title, body = body, sport = sport, matchId = matchId, at = System.currentTimeMillis(), seen = false))
        if (!allowed()) return
        val urgent = type == AlertType.GOAL || type == AlertType.PENALTY || type == AlertType.RED
        val tag = "$sport:$matchId"
        val open = Intent(context, MainActivity::class.java)
            .setAction("com.santra.skor.MATCH.$tag")
            .putExtra(EXTRA_SPORT, sport)
            .putExtra(EXTRA_MATCH, matchId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(context, tag.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, if (urgent) GOALS else MATCH)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand_green))
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(if (urgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        // "Maç bitti" ile "Maç sonucu" aynı kimliği kullanır: ikisi de açıksa sonuç öncekinin yerine geçer.
        val id = if (type == AlertType.END || type == AlertType.RESULT) 100 else type.ordinal
        NotificationManagerCompat.from(context).notify(tag, id, notification)
    }

    companion object {
        const val GOALS = "goals"
        const val MATCH = "match"
        const val EXTRA_SPORT = "sport"
        const val EXTRA_MATCH = "matchId"
    }
}

/** Firebase yokken, uygulama açıkken yapılan yenilemelerden bildirim üretir. */
@Singleton
class LocalAlertEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val favorites: Provider<FavoriteRepository>,
    private val notifier: Notifier,
) {
    suspend fun onMatches(before: List<Match>, after: List<Match>) {
        if (before.isEmpty() || firebaseReady(context)) return
        val targets = favorites.get().targets.first()
        for (a in LocalAlerts.diff(before, after, targets)) notifier.show(a.type, a.title, a.body, a.match.sport, a.match.id)
    }
}

/** Favoriler veya bildirim ayarları değişince FCM konu aboneliklerini eşitler. */
@Singleton
class PushSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val favorites: FavoriteRepository,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
) {
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun start() {
        if (!firebaseReady(context)) return
        scope.launch {
            favorites.targets.map { AlertTopics.topics(it) }.debounce(1_500).collectLatest { wanted ->
                val (add, remove) = AlertTopics.diff(settings.topics(), wanted)
                val messaging = FirebaseMessaging.getInstance()
                // Her adım ayrı kaydedilir; yarıda kesilirse sonraki açılışta kalan fark tamamlanır.
                for (t in remove) if (messaging.unsubscribeFromTopic(t).ok()) settings.setTopics(settings.topics() - t)
                for (t in add) if (messaging.subscribeToTopic(t).ok()) settings.setTopics(settings.topics() + t)
            }
        }
    }

    private suspend fun com.google.android.gms.tasks.Task<Void>.ok(): Boolean = suspendCancellableCoroutine { c ->
        addOnCompleteListener { if (c.isActive) c.resume(it.isSuccessful) }
    }
}

@AndroidEntryPoint
class PushService : FirebaseMessagingService() {
    @Inject lateinit var notifier: Notifier

    override fun onMessageReceived(message: RemoteMessage) {
        val d = message.data
        val type = AlertType.of(d["type"]) ?: return
        val title = d["title"] ?: return
        val sport = d["sport"] ?: return
        val matchId = d["matchId"] ?: return
        // Servis bu yöntem dönünce durdurulabilir; kayıt ve gösterim bitene kadar beklenir.
        runBlocking { notifier.show(type, title, d["body"].orEmpty(), sport, matchId) }
    }
}
