package com.ydskelime.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ydskelime.app.domain.ReminderSettings
import com.ydskelime.app.domain.ReminderTime
import com.ydskelime.app.reminder.Reminders
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.correctGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Telefonun bildirim ve kesin alarm izinlerinin ekrandaki hâli. */
private class ReminderAccess(val canNotify: Boolean, val canBeExact: Boolean, val ask: () -> Unit)

/** [onAnswer] izin sorusu kapanınca (ya da sormaya gerek yoksa hemen) çağrılır. Ayarlardan dönüşte yenilenir. */
@Composable
private fun rememberReminderAccess(reminders: Reminders, onAnswer: () -> Unit = {}): ReminderAccess {
    var refresh by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh++
        onAnswer()
    }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    return remember(refresh) {
        val notify = reminders.canNotify()
        ReminderAccess(notify, reminders.canBeExact()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !reminders.canNotify())
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else onAnswer()
        }
    }
}

private fun Context.openFirst(vararg intents: Intent) {
    intents.any { runCatching { startActivity(it) }.isSuccess }
}

private fun Context.openNotificationSettings() {
    val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) openFirst(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName), details,
    ) else openFirst(details)
}

private fun Context.openExactAlarmSettings() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        openFirst(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
}

/** Hatırlatmanın gelmesini engelleyen ya da geciktiren durumlar ve çözümleri. */
@Composable
private fun ReminderNotices(access: ReminderAccess) {
    val context = LocalContext.current
    if (!access.canNotify) {
        Text(
            "Bildirim izni kapalı olduğu için hatırlatma gelmez. Açmak için: Ayarlar > Uygulamalar > YDS Kelime > Bildirimler.",
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(onClick = { context.openNotificationSettings() }) { Text("Bildirim ayarlarını aç") }
    }
    if (!access.canBeExact) {
        Text(
            "Kesin alarm izni kapalı: hatırlatma seçtiğin saatten bir saate kadar geç gelebilir.",
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(onClick = { context.openExactAlarmSettings() }) { Text("Tam saatinde gelmesine izin ver") }
    }
}

/** Seçili saatler; düzenle, sil ve (en fazla 3 olacak şekilde) ekle. */
@Composable
private fun ReminderTimes(
    r: ReminderSettings, onAdd: (ReminderTime) -> Unit, onReplace: (ReminderTime, ReminderTime) -> Unit,
    onRemove: (ReminderTime) -> Unit,
) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ReminderTime?>(null) }
    r.times.forEach { t ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(t.toString(), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = { editing = t }) { Icon(Icons.Filled.Edit, "$t saatini düzenle") }
            IconButton(onClick = { onRemove(t) }) { Icon(Icons.Filled.Delete, "$t saatini sil") }
        }
    }
    if (r.canAdd) OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Icon(Icons.Filled.Add, contentDescription = null)
        Text(if (r.times.isEmpty()) "  Saat seç" else "  Saat ekle")
    } else Text("En fazla ${ReminderSettings.MAX} saat seçebilirsin.", style = MaterialTheme.typography.bodySmall)

    if (adding) TimeDialog(ReminderTime(20, 0), taken = r.times, onDismiss = { adding = false }) { onAdd(it) }
    editing?.let { old ->
        TimeDialog(old, taken = r.times - old, onDismiss = { editing = null }) { onReplace(old, it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(
    initial: ReminderTime, taken: List<ReminderTime>, onDismiss: () -> Unit, onPick: (ReminderTime) -> Unit,
) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    val picked = ReminderTime(state.hour, state.minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Çalışma saati") },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TimePicker(state)
                if (picked in taken) Text("Bu saat zaten seçili.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(picked); onDismiss() }, enabled = picked !in taken) { Text("Tamam") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

private val timesSaver = Saver<ReminderSettings, String>(
    save = { it.encodeTimes() }, restore = { ReminderSettings(ReminderSettings.decodeTimes(it), enabled = true) },
)

/** İlk açılışta ve sıfırlamadan sonra sorulan çalışma saati. "Daha sonra" (ya da geri) bildirimleri kapalı bırakır. */
@Composable
fun ReminderQuestionScreen(reminders: Reminders, onDone: () -> Unit) {
    var draft by rememberSaveable(stateSaver = timesSaver) { mutableStateOf(ReminderSettings(enabled = true)) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val access = rememberReminderAccess(reminders) {
        // Söylenecek bir şey yoksa ana ekrana dönülür.
        if (reminders.canNotify() && reminders.canBeExact()) onDone() else saved = true
    }
    val later: () -> Unit = {
        if (saved) onDone()
        else scope.launch(Dispatchers.Main) {
            reminders.update { ReminderSettings() }
            onDone()
        }
    }
    BackHandler(onBack = later)
    Scaffold(topBar = { TopBar("Çalışma Saati") }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (saved) {
                Text(
                    "Hatırlatma saatlerin kaydedildi: ${draft.times.joinToString(", ")}",
                    style = MaterialTheme.typography.titleMedium, color = correctGreen,
                )
                ReminderNotices(access)
                ActionButton(ActionColor.NEW_STUDY, "Tamam", rememberVectorPainter(Icons.Filled.Check), onDone)
                return@Column
            }
            Text("Günün hangi saatinde çalışmak istersin?", style = MaterialTheme.typography.headlineSmall)
            Text("Seçtiğin saatlerde her gün hatırlatma gelir. En fazla ${ReminderSettings.MAX} saat seçebilirsin; sonra Ayarlar'dan değiştirebilirsin.")
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReminderTimes(
                        draft, onAdd = { draft = draft.add(it) }, onReplace = { a, b -> draft = draft.replace(a, b) },
                        onRemove = { draft = draft.remove(it) },
                    )
                }
            }
            if (draft.times.isNotEmpty()) ActionButton(
                ActionColor.NEW_STUDY, "Hatırlatmaları kur", rememberVectorPainter(Icons.Filled.Notifications),
                {
                    scope.launch(Dispatchers.Main) {
                        reminders.update { ReminderSettings(draft.times, enabled = true) }
                        access.ask()
                    }
                },
            )
            TextButton(onClick = later, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Daha sonra") }
        }
    }
}

/** Ayarlar'daki "Hatırlatma saatleri" bölümü. Her değişiklik alarmlara hemen yansır. */
@Composable
fun ReminderCard(reminders: Reminders, enabled: Boolean = true) {
    val r by remember { reminders.flow }.collectAsState(ReminderSettings(), Dispatchers.Main.immediate)
    val access = rememberReminderAccess(reminders)
    val scope = rememberCoroutineScope()
    fun change(ask: Boolean, f: (ReminderSettings) -> ReminderSettings) {
        if (!enabled) return
        scope.launch(Dispatchers.Main) {
            reminders.update(f)
            if (ask) access.ask()
        }
    }
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Hatırlatma saatleri", style = MaterialTheme.typography.titleMedium)
            if (!enabled) {
                Text(
                    com.ydskelime.app.domain.GuestQuotaState.REGISTERED_ONLY_MESSAGE,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                if (r.times.isEmpty()) Text("Saat seçilmedi, bildirimler kapalı.", style = MaterialTheme.typography.bodyMedium)
                else Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                        r.enabled, role = Role.Switch, onValueChange = { on -> change(ask = on) { it.turn(on) } },
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (r.enabled) "Bildirimler açık" else "Bildirimler kapalı", Modifier.weight(1f))
                    Switch(r.enabled, onCheckedChange = null)
                }
                ReminderTimes(
                    r, onAdd = { t -> change(ask = true) { it.add(t) } },
                    onReplace = { a, b -> change(ask = false) { it.replace(a, b) } },
                    onRemove = { t -> change(ask = false) { it.remove(t) } },
                )
                if (r.enabled) ReminderNotices(access)
                Text(
                    "Pil tasarrufu açıkken ya da telefon uygulamayı kısıtlarsa hatırlatma gecikebilir veya gelmeyebilir. " +
                        "Böyle olursa telefonun ayarlarında YDS Kelime'nin pil kullanımını \"Kısıtlanmamış\" yap.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
