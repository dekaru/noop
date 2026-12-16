package com.noop.journalsync

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.noop.R
import com.noop.ui.Destination
import com.noop.ui.EXTRA_OPEN_ROUTE
import com.noop.ui.appLaunchIntent

/** ZJS-2601 — pure decision (JVM-testable): notify only when a sync upserted at least one new answer. */
fun shouldNotifyNewAnswers(newAnswers: Int): Boolean = newAnswers > 0

/**
 * ZJS-2601 — ONE silent "Journal: N respuestas nuevas de Marcos" notification for a sync that
 * brought N > 0 new answers. Reuses the existing "journal" channel (IMPORTANCE_LOW: no sound,
 * no vibration, no heads-up) and a fixed notification id so a repeated sync replaces the note
 * instead of stacking duplicates. Tapping it opens the journal screen.
 */
object JournalNewAnswersNotifier {
    const val CHANNEL_ID = "journal"
    const val NOTIF_ID = 4205 // 4201 ongoing connection, 4202 illness, 4203 inactivity, 4204 pending asks

    fun shouldNotify(newAnswers: Int): Boolean = shouldNotifyNewAnswers(newAnswers)

    /** Pure text formatting: replaces the plural's positional count placeholder. */
    fun formatText(template: String, count: Int): String =
        template.replace("%1\$d", count.toString())

    /** Pure firing helper so tests can assert "N=0 no notifica / N=3 notifica una vez". */
    fun notifyIfNewAnswers(newAnswers: Int, emit: (Int) -> Unit): Boolean {
        if (!shouldNotify(newAnswers)) return false
        emit(newAnswers)
        return true
    }

    @SuppressLint("MissingPermission") // guarded by areNotificationsEnabled() + runCatching
    fun notifyNewAnswers(context: Context, newAnswers: Int) {
        if (!shouldNotify(newAnswers)) return
        runCatching {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
            ensureChannel(context)
            val openJournal = PendingIntent.getActivity(
                context, 8,
                appLaunchIntent(context).apply {
                    putExtra(EXTRA_OPEN_ROUTE, Destination.Insights.route)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val text = formatText(
                context.resources.getQuantityString(
                    R.plurals.journal_sync_new_answers_notif,
                    newAnswers,
                    newAnswers,
                ),
                newAnswers,
            )
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_heart)
                .setContentTitle(context.getString(R.string.journal_sync_pending_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(openJournal)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            NotificationManagerCompat.from(context).notify(NOTIF_ID, n)
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
            // IMPORTANCE_LOW = silent, discreet: no sound, no vibration, no heads-up.
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, "Journal",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    setSound(null, null)
                    enableVibration(false)
                    description = context.getString(R.string.journal_sync_channel_description)
                },
            )
        }
    }
}
