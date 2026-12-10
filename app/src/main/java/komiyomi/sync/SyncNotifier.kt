// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/sync/SyncNotifier.kt @ c66aa22
package komiyomi.sync

import android.content.Context
import androidx.core.app.NotificationCompat
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.notificationBuilder
import eu.kanade.tachiyomi.util.system.notify
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.komiyomi.KMR

/** C25: sync notifications. Reuses the backup/restore channels, like SY. */
class SyncNotifier(private val context: Context) {

    private val progressNotificationBuilder = context.notificationBuilder(
        Notifications.CHANNEL_BACKUP_RESTORE_PROGRESS,
    ) {
        setSmallIcon(R.drawable.ic_ani)
        setAutoCancel(false)
        setOngoing(true)
        setOnlyAlertOnce(true)
    }

    private val completeNotificationBuilder = context.notificationBuilder(
        Notifications.CHANNEL_BACKUP_RESTORE_COMPLETE,
    ) {
        setSmallIcon(R.drawable.ic_ani)
        setAutoCancel(false)
    }

    fun showSyncProgress(content: String = "", progress: Int = 0, maxAmount: Int = 100): NotificationCompat.Builder {
        val builder = with(progressNotificationBuilder) {
            setContentTitle(context.stringResource(KMR.strings.sync_syncing))
            setContentText(content)
            setProgress(maxAmount, progress, true)
            setOnlyAlertOnce(true)
            clearActions()
        }
        context.notify(Notifications.ID_RESTORE_PROGRESS, builder.build())
        return builder
    }

    fun showSyncError(error: String?) {
        context.cancelNotification(Notifications.ID_RESTORE_PROGRESS)
        with(completeNotificationBuilder) {
            setContentTitle(context.stringResource(KMR.strings.sync_error))
            setContentText(error)
            context.notify(Notifications.ID_RESTORE_COMPLETE, build())
        }
    }

    fun showSyncSuccess(message: String?) {
        context.cancelNotification(Notifications.ID_RESTORE_PROGRESS)
        with(completeNotificationBuilder) {
            setContentTitle(context.stringResource(KMR.strings.sync_complete))
            setContentText(message)
            context.notify(Notifications.ID_RESTORE_COMPLETE, build())
        }
    }
}
