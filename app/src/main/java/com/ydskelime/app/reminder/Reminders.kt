package com.ydskelime.app.reminder

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ydskelime.app.MainActivity
import com.ydskelime.app.R
import com.ydskelime.app.YdsApp
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.domain.ReminderSettings
import com.ydskelime.app.domain.ReminderTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Günlük çalışma hatırlatmaları. Saatler [SettingsStore]'da durur; burada AlarmManager alarmına ve bildirime dönüşür.
 * Alarm tek seferliktir: çalınca [ReminderReceiver] bildirimi gösterir ve ertesi günü kurar.
 */
class Reminders(
    private val context: Context,
    private val settings: SettingsStore,
    private val now: () -> Long = System::currentTimeMillis,
) {
    val flow: Flow<ReminderSettings> = settings.reminders
    private val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Ayarı kaydeder ve alarmları hemen yeniden kurar. Ekran kapansa da yarıda kalmaz. */
    suspend fun update(change: (ReminderSettings) -> ReminderSettings) = withContext(NonCancellable) {
        settings.updateReminders(change)
        sync()
    }

    /** "Çalışmaları sıfırla": alarmlar iptal, ayarlar varsayılana, saat sorusu yeniden. */
    suspend fun reset() = withContext(NonCancellable) {
        settings.resetStudySettings()
        sync()
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    /** Kayıtlı saatlerle alarmları eşitler: eskiler iptal edilir, açık olanlar bir sonraki zamanlarına kurulur. */
    suspend fun sync() = lock.withLock {
        val times = settings.reminders.first().active
        repeat(ReminderSettings.MAX) { slot -> alarms.cancel(alarmIntent(slot)) }
        times.forEachIndexed { slot, t -> setAlarm(t.nextTrigger(now()), alarmIntent(slot, t)) }
    }

    /** Android 12+ kesin alarm izni yoksa false; alarm o zaman kesin olmayan zamanlamayla kurulur. */
    fun canBeExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    /** Bildirim izni var, uygulama bildirimleri ve kanal açık. */
    fun canNotify(): Boolean {
        val manager = NotificationManagerCompat.from(context)
        val channel = manager.getNotificationChannelCompat(CHANNEL_ID)
        return hasPermission() && manager.areNotificationsEnabled() && channel?.importance != NotificationManagerCompat.IMPORTANCE_NONE
    }

    private fun hasPermission() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(
        context, Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED

    private fun setAlarm(at: Long, intent: PendingIntent) {
        if (canBeExact()) try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
            return
        } catch (e: SecurityException) {
            Log.w(TAG, "Kesin alarm izni kaldırılmış", e)
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }

    /** Ek bilgiler eşleşmeye katılmaz; aynı [slot] her zaman aynı alarmdır. */
    private fun alarmIntent(slot: Int, time: ReminderTime? = null): PendingIntent = PendingIntent.getBroadcast(
        context, slot,
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND).putExtra(EXTRA_TIME, time?.toString()),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Alarm çaldı: saat hâlâ geçerliyse bildirimi gösterir. */
    suspend fun onAlarm(time: ReminderTime?) {
        if (time in settings.reminders.first().active) show()
    }

    @SuppressLint("MissingPermission")   // hasPermission() denetler
    private fun show() {
        if (!hasPermission()) return
        createChannel(context)
        // Simgeden açmakla aynı: uygulama açıksa süren çalışma olduğu gibi öne gelir.
        val open = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(TEXT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val CHANNEL_ID = "gunluk_calisma"
        const val CHANNEL_NAME = "Günlük çalışma hatırlatması"
        const val TEXT = "Hadi bakalım YDS için İngilizce zamanı"
        const val ACTION_REMIND = "com.ydskelime.app.HATIRLAT"
        const val EXTRA_TIME = "saat"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "Reminders"
        private val lock = Mutex()

        fun createChannel(context: Context) = NotificationManagerCompat.from(context).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(CHANNEL_NAME).build(),
        )
    }
}

/**
 * Alarmı bildirime çevirir; alarmları silen ya da kaydıran olaylardan (yeniden başlatma, uygulama güncellemesi,
 * saat/saat dilimi değişimi, kesin alarm izni) sonra yeniden kurar.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action !in HANDLED) return
        val reminders = (context.applicationContext as YdsApp).reminders
        val pending: PendingResult? = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                if (action == Reminders.ACTION_REMIND)
                    reminders.onAlarm(intent.getStringExtra(Reminders.EXTRA_TIME)?.let(ReminderTime::parse))
                reminders.sync()
            } finally {
                pending?.finish()
            }
        }
    }

    private companion object {
        val HANDLED = setOf(
            Reminders.ACTION_REMIND, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
