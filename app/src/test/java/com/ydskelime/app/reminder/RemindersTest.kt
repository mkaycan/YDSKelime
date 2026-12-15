package com.ydskelime.app.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.ydskelime.app.MainActivity
import com.ydskelime.app.YdsApp
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.ReminderSettings
import com.ydskelime.app.domain.ReminderTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.util.Calendar

/** Gerçek uygulama sınıfı ve manifest ile: alarm kurma, çalma, yeniden kurma ve iptal. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = YdsApp::class)
class RemindersTest {
    private val app: YdsApp = ApplicationProvider.getApplicationContext()
    private val alarms = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
    private val notifications = shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
    private val morning = ReminderTime(8, 30)
    private val evening = ReminderTime(20, 0)

    @Before fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun scheduled() = alarms.scheduledAlarms.map { a ->
        assertTrue("geçmişe kurulmaz", a.triggerAtMs > System.currentTimeMillis())
        Calendar.getInstance().apply { timeInMillis = a.triggerAtMs }
            .let { ReminderTime(it[Calendar.HOUR_OF_DAY], it[Calendar.MINUTE]) }
    }.sorted()

    /** Yayını manifestteki alıcıya gönderir ve arka plandaki işini bekler. */
    private fun send(intent: Intent, until: () -> Boolean) {
        ReminderReceiver().onReceive(app, intent)
        val end = System.currentTimeMillis() + 5_000
        while (!until() && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue(until())
    }

    private fun set(vararg t: ReminderTime) = runBlocking { app.reminders.update { ReminderSettings(t.toList(), true) } }

    @Test fun `degisiklikler alarmlara hemen yansir`() = runBlocking {
        set(morning, evening)
        assertEquals(listOf(morning, evening), scheduled())
        app.reminders.update { it.replace(morning, ReminderTime(9, 15)) }
        assertEquals(listOf(ReminderTime(9, 15), evening), scheduled())
        app.reminders.update { it.remove(evening) }
        assertEquals(listOf(ReminderTime(9, 15)), scheduled())
        app.reminders.update { it.turn(false) }
        assertTrue(scheduled().isEmpty())
        app.reminders.update { it.turn(true) }
        assertEquals(listOf(ReminderTime(9, 15)), scheduled())
    }

    @Test fun `alarm calinca bildirim gelir, dokununca uygulama acilir ve ertesi gun kurulur`() {
        set(evening)
        val alarm = alarms.scheduledAlarms.single()
        val intent = shadowOf(alarm.operation).savedIntent
        assertEquals(ReminderReceiver::class.java.name, intent.component!!.className)
        (app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(alarm.operation!!)
        send(intent) { alarms.scheduledAlarms.isNotEmpty() && notifications.allNotifications.isNotEmpty() }
        val n = notifications.allNotifications.single()
        assertEquals("YDS Kelime", n.extras.getString("android.title"))
        assertEquals("Hadi bakalım YDS için İngilizce zamanı", n.extras.getString("android.text"))
        assertEquals(MainActivity::class.java.name, shadowOf(n.contentIntent).savedIntent.component!!.className)
        val channel = (app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).getNotificationChannel(n.channelId)
        assertEquals("Günlük çalışma hatırlatması", channel.name)
        assertEquals(listOf(evening), scheduled())
    }

    @Test fun `silinmis saatin gecikmis alarmi bildirim gostermez`() {
        set(morning)
        runBlocking { app.reminders.onAlarm(evening) }
        assertTrue(notifications.allNotifications.isEmpty())
    }

    @Test fun `yeniden baslatma ve guncelleme alicisi alarmlari geri kurar`() {
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) {
            val found = app.packageManager.queryBroadcastReceivers(Intent(action).setPackage(app.packageName), 0)
            assertTrue(action, found.any { it.activityInfo.name == ReminderReceiver::class.java.name })
            set(morning, evening)
            val manager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarms.scheduledAlarms.toList().forEach { manager.cancel(it.operation!!) }   // telefon kapandı
            assertTrue(alarms.scheduledAlarms.isEmpty())
            send(Intent(action)) { alarms.scheduledAlarms.size == 2 }
            assertEquals(listOf(morning, evening), scheduled())
        }
    }

    @Test fun `kesin alarm izni yoksa kesin olmayan alarm kurulur`() {
        set(morning)
        assertTrue(app.reminders.canBeExact())
        assertEquals(0L, alarms.scheduledAlarms.single().windowLengthMs)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        runBlocking { app.reminders.sync() }
        assertFalse(app.reminders.canBeExact())
        assertTrue("kesin değil", alarms.scheduledAlarms.single().windowLengthMs != 0L)
        assertEquals(listOf(morning), scheduled())
    }

    @Test fun `bildirim izni yoksa cokmez`() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        set(morning)
        runBlocking { app.reminders.onAlarm(morning) }
        assertTrue(notifications.allNotifications.isEmpty())
    }

    @Test @Config(sdk = [24]) fun `android 7'de de kurulur ve bildirir`() {
        set(morning)
        assertEquals(listOf(morning), scheduled())
        runBlocking { app.reminders.onAlarm(morning) }
        assertNotNull(notifications.allNotifications.singleOrNull())
    }

    @Test fun `sifirlama alarmlari iptal eder, saat sorusunu acar, kelime sayisini 10'a dondurur`() = runBlocking {
        assertFalse("ilk açılışta sorulur", app.settings.reminderAsked.first())
        set(morning, evening)
        app.settings.setStudySize(25)
        assertTrue(app.settings.reminderAsked.first())
        assertEquals(25, app.settings.studySize.first())
        app.reminders.reset()
        assertTrue(alarms.scheduledAlarms.isEmpty())
        assertFalse(app.settings.reminderAsked.first())
        assertEquals(ReminderSettings(), app.settings.reminders.first())
        assertEquals(Grouping.DEFAULT_SIZE, app.settings.studySize.first())
    }

    @Test fun `daha sonra denirse soru kapanir, bildirim kapali kalir`() = runBlocking {
        app.reminders.update { ReminderSettings() }
        assertTrue(app.settings.reminderAsked.first())
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }
}
