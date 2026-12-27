package io.github.homesmartmesh.homeconsole

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Silent names this channel and tags each notification with its chat. */
private const val AnswersChannel = "answers"
private const val ChatExtra = "conversation"
private val ChatId = Regex("[0-9a-f]{12}")

/** Notifications about finished answers. Silent sends them through Firebase, so they arrive without the VPN. */
internal object Answers {
    /** The chat on the screen, which needs no notification. */
    @Volatile var visible: String? = null

    /** False in a build without the owner's google-services.json. */
    fun available(context: Context) = FirebaseApp.getApps(context).isNotEmpty()

    fun allowed(context: Context) =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Android shows a notification of a closed app only on a channel that exists already. */
    fun prepare(context: Context) = manager(context).createNotificationChannel(
        NotificationChannel(AnswersChannel, "Answers of the agents", NotificationManager.IMPORTANCE_HIGH),
    )

    /** Where Firebase reaches this phone, or null. */
    suspend fun token(context: Context): String? {
        if (!available(context)) return null
        return suspendCancellableCoroutine { waiting ->
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                waiting.resume(if (task.isSuccessful) task.result else null)
            }
        }
    }

    /** The chat of a tapped notification. Firebase puts the data of a message into the start of the app. */
    fun chat(intent: Intent?): String? = intent
        ?.takeIf { it.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 }
        ?.getStringExtra(ChatExtra)?.takeIf(ChatId::matches)

    fun show(context: Context, chat: String, title: String, text: String) {
        val open = Intent(context, MainActivity::class.java).putExtra(ChatExtra, chat)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        manager(context).notify(chat, 0, NotificationCompat.Builder(context, AnswersChannel)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, chat.hashCode(), open,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build())
    }

    fun clear(context: Context, chat: String) = manager(context).cancel(chat, 0)

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
}

/** Firebase shows a notification by itself while the app is closed, and asks this service while it is open. */
class AnswerService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val chat = message.data[ChatExtra]?.takeIf(ChatId::matches) ?: return
        val notification = message.notification ?: return
        if (chat != Answers.visible) Answers.show(this, chat, notification.title.orEmpty(), notification.body.orEmpty())
    }
}
