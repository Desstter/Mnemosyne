package com.mnemosyne.sync.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.mnemosyne.core.domain.agent.ProactiveMessage

/**
 * Posts the proactive agent's message as a system notification. Tapping it opens
 * the app on the Insights tab (where the world model lives). On Android 13+ the
 * post silently no-ops without POST_NOTIFICATIONS, so this never crashes when the
 * permission was not granted.
 */
internal object ProactiveNotifier {

    /** Intent extra read by MainActivity to deep-link to a destination route. */
    const val EXTRA_OPEN_ROUTE = "mnemosyne_open_route"

    /** Route to open when the notification is tapped (MnemosyneDestination.Insights). */
    private const val INSIGHTS_ROUTE = "insights"

    private const val CHANNEL_ID = "proactive_agent"
    private const val NOTIFICATION_ID = 4201

    fun post(context: Context, message: ProactiveMessage) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(manager)

        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply {
                putExtra(EXTRA_OPEN_ROUTE, INSIGHTS_ROUTE)
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent ?: Intent(),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(message.title)
            .setContentText(message.body)
            .setStyle(Notification.BigTextStyle().bigText(message.body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun ensureChannel(manager: NotificationManager) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Agente proactivo",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Conexiones, predicciones y cambios que Mnemosyne te empuja."
        }
        manager.createNotificationChannel(channel)
    }
}
