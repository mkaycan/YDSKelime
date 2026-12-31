package com.ydskelime.app.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.SettingsStore
import com.ydskelime.app.data.ThemeMode
import com.ydskelime.app.data.TranslationViewMode
import com.ydskelime.app.data.sync.CloudSyncManager
import com.ydskelime.app.data.sync.SyncUiState
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.GuestQuotaState
import com.ydskelime.app.reminder.Reminders
import com.ydskelime.app.ui.theme.ActionColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val RESET_WORD = "SIFIRLA"

private val ThemeMode.label: String
    get() = when (this) {
        ThemeMode.LIGHT -> "Aydınlık"
        ThemeMode.DARK -> "Karanlık"
        ThemeMode.SYSTEM -> "Sistem"
    }

private val TranslationViewMode.label: String
    get() = when (this) {
        TranslationViewMode.INTERLINEAR -> "İnterlineer (Satır Altı Bire Bir Dizilim)"
        TranslationViewMode.NORMAL -> "Normal Cümle Çevirisi"
    }

private enum class ResetStep { EXPLAIN, TYPE }

@Composable
fun SettingsScreen(
    repo: Repository,
    settings: SettingsStore,
    reminders: Reminders,
    onBack: () -> Unit,
    onReset: () -> Unit,
    onFind: () -> Unit,
    onAddWord: () -> Unit,
    cloudSync: CloudSyncManager? = null,
    onOpenAuth: () -> Unit = {},
    onOpenProfile: (() -> Unit)? = null,
) {
    val mode by remember { settings.theme }.collectAsState(null, Dispatchers.Main.immediate)
    val translationView by remember { settings.translationView }.collectAsState(null, Dispatchers.Main.immediate)
    val size by remember { settings.studySize }.collectAsState(null, Dispatchers.Main.immediate)
    var reset by remember { mutableStateOf<ResetStep?>(null) }
    var deleteMine by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var syncBusy by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        syncBusy = true
        scope.launch {
            val ok = runCatching {
                val json = repo.exportBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: error("Dosya yazılamadı")
                }
            }.isSuccess
            syncBusy = false
            Toast.makeText(
                context,
                if (ok) "JSON yedeği kaydedildi. Web uygulamasında 'Eski Verileri Aktar' ile yükleyebilirsin."
                else "Yedek dosyası kaydedilemedi.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        syncBusy = true
        scope.launch {
            val res = runCatching {
                val json = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Dosya okunamadı")
                }
                repo.importBackupJson(json)
            }
            syncBusy = false
            val msg = res.fold(
                onSuccess = { s ->
                    "Eşitleme tamam: ${s.progressMerged} ilerleme, ${s.userWordsAdded} yeni kelime, ${s.studiesAdded} özel çalışma."
                },
                onFailure = { "Yedek okunamadı: ${it.localizedMessage ?: "geçersiz dosya"}" },
            )
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    val syncState by (cloudSync?.uiState?.collectAsState(SyncUiState(), Dispatchers.Main.immediate)
        ?: remember { mutableStateOf(SyncUiState()) })
    val isGuest = cloudSync != null && syncState.isGuest
    val settingsUnlocked = !isGuest

    Scaffold(topBar = {
        if (onOpenProfile != null) RootTabTopBar("Ayarlar", onOpenProfile)
        else TopBar("Ayarlar", onBack)
    }) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            Column(
                Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (isGuest) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                GuestQuotaState.GUEST_SETTINGS_BANNER,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            ActionButton(
                                ActionColor.NEW_STUDY,
                                "Giriş Yap / Google ile Devam Et",
                                rememberVectorPainter(Icons.Filled.Add),
                                onOpenAuth,
                            )
                        }
                    }
                }
                if (cloudSync != null) {
                    val lastSyncLabel = remember(syncState.lastSyncedAt) {
                        if (syncState.lastSyncedAt > 0L) {
                            SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr", "TR")).format(Date(syncState.lastSyncedAt))
                        } else {
                            "Henüz eşitlenmedi"
                        }
                    }
                    AppCard {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Hesap ve Bulut Senkronizasyonu", style = MaterialTheme.typography.titleMedium)
                            if (syncState.signedIn) {
                                syncState.displayName?.let { name ->
                                    Text(name, style = MaterialTheme.typography.titleSmall)
                                }
                                Text(
                                    "Aktif hesap: ${syncState.email.orEmpty()}",
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    "Son senkronizasyon: $lastSyncLabel",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (!syncState.isOnline) {
                                    Text(
                                        "Çevrimdışı mod — bağlantı gelince eşitlenecek",
                                        color = MaterialTheme.colorScheme.tertiary,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                syncState.lastError?.let { err ->
                                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                                }
                                ActionButton(
                                    ActionColor.REVIEW,
                                    if (syncState.syncing) "Eşitleniyor…" else "Şimdi Senkronize Et",
                                    rememberVectorPainter(Icons.Filled.Refresh),
                                    { cloudSync.triggerBackgroundSync() },
                                    enabled = !syncState.syncing,
                                )
                                OutlinedButton(
                                    onClick = { cloudSync.signOut() },
                                    enabled = !syncState.syncing,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) {
                                    Text("Çıkış Yap")
                                }
                            } else {
                                Text(
                                    "Şu an Misafir (Sınırlı Erişim) modundasın. Giriş yaparak tüm ayarları açabilir ve ilerlemeni bulutla eşitleyebilirsin.",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    "Bulut senkronizasyonu: ${GuestQuotaState.REGISTERED_ONLY_MESSAGE}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                ActionButton(
                                    ActionColor.NEW_STUDY,
                                    "Giriş Yap / Kayıt Ol",
                                    rememberVectorPainter(Icons.Filled.Add),
                                    onOpenAuth,
                                )
                            }
                        }
                    }
                }
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Kelime Yönetimi", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (isGuest) "Misafir modunda yalnızca Kelime Bul araması açıktır."
                            else "Tüm havuzda arama yapabilir, seçtiklerinle çalışma başlatabilir ya da kendi kelimelerini ekleyebilirsin.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        ActionButton(ActionColor.FIND, "Kelime Bul", rememberVectorPainter(Icons.Filled.Search), onFind)
                        ActionButton(
                            ActionColor.ADD_WORD,
                            "Kelime Ekle",
                            rememberVectorPainter(Icons.Filled.Add),
                            onAddWord,
                            enabled = settingsUnlocked,
                        )
                        if (isGuest) {
                            Text(
                                "Kelime Ekle: ${GuestQuotaState.REGISTERED_ONLY_MESSAGE}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                AppCard {
                    Column(Modifier.padding(16.dp).selectableGroup()) {
                        Text("Tema", style = MaterialTheme.typography.titleMedium)
                        if (isGuest) {
                            Text(
                                GuestQuotaState.REGISTERED_ONLY_MESSAGE,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        ThemeMode.entries.forEach { m ->
                            RadioRow(
                                m.label,
                                m == mode,
                                { scope.launch(Dispatchers.Main) { settings.setTheme(m) } },
                                enabled = settingsUnlocked,
                            )
                        }
                    }
                }
                AppCard {
                    Column(Modifier.padding(16.dp).selectableGroup()) {
                        Text("Cümle Çeviri Görünümü", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (isGuest) GuestQuotaState.REGISTERED_ONLY_MESSAGE
                            else "Kelime kartlarındaki örnek cümlelerin nasıl gösterileceğini seç. Değişiklik anında uygulanır.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isGuest) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        TranslationViewMode.entries.forEach { v ->
                            RadioRow(
                                v.label,
                                v == translationView,
                                { scope.launch(Dispatchers.Main) { settings.setTranslationView(v) } },
                                enabled = settingsUnlocked,
                            )
                        }
                    }
                }
                AppCard {
                    Column(Modifier.padding(16.dp).selectableGroup()) {
                        Text("Bir çalışmadaki kelime sayısı", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (isGuest) GuestQuotaState.REGISTERED_ONLY_MESSAGE
                            else "Çalışma sonrası quiz 30 sorudan oluşur (TR→EN, EN→TR, Yazdırma). Değişiklik yeni başlayacak çalışmalarda geçerli olur.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isGuest) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        Grouping.SIZES.forEach { n ->
                            RadioRow(
                                "$n kelime", n == size,
                                {
                                    scope.launch(Dispatchers.Main) {
                                        withContext(NonCancellable) { settings.setStudySize(n); repo.applyStudySize() }
                                    }
                                },
                                tag = if (n == Grouping.DEFAULT_SIZE) "Tavsiye edilen" else null,
                                enabled = settingsUnlocked,
                            )
                        }
                    }
                }
                ReminderCard(reminders, enabled = settingsUnlocked)
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Web / Bulut ile Eşitle (JSON)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (isGuest) GuestQuotaState.REGISTERED_ONLY_MESSAGE
                            else "İlerlemeni ve özel kelimelerini JSON olarak dışa aktarıp Web (Supabase) uygulamasına yükleyebilir ya da Web'den aldığın yedeği buraya aktarabilirsin.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isGuest) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        ActionButton(
                            ActionColor.REVIEW,
                            if (syncBusy) "İşleniyor…" else "JSON Yedek Dışa Aktar",
                            rememberVectorPainter(Icons.Filled.Add),
                            { exportLauncher.launch("yds_kelime_yedek.json") },
                            enabled = settingsUnlocked && !syncBusy,
                        )
                        ActionButton(
                            ActionColor.GENERAL_REVIEW,
                            if (syncBusy) "İşleniyor…" else "Web / JSON Yedeğini İçe Aktar",
                            rememberVectorPainter(Icons.Filled.Refresh),
                            { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            enabled = settingsUnlocked && !syncBusy,
                        )
                    }
                }
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (reset == ResetStep.TYPE && settingsUnlocked) TypeToReset(
                            deleteMine, running, onDismiss = { reset = null },
                            onConfirm = {
                                running = true
                                scope.launch(Dispatchers.Main) {
                                    withContext(NonCancellable) {
                                        reminders.reset()
                                        repo.resetProgress(deleteMine)
                                        cloudSync?.resetCloudProgress()
                                    }
                                    Toast.makeText(context, "Çalışmalar sıfırlandı.", Toast.LENGTH_SHORT).show()
                                    onReset()
                                }
                            },
                        ) else {
                            Text("Baştan başla", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (isGuest) GuestQuotaState.REGISTERED_ONLY_MESSAGE
                                else "Bütün ilerlemeni siler. Kelime havuzu silinmez.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isGuest) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                            ActionButton(
                                ActionColor.WRONG, "Çalışmaları sıfırla", rememberVectorPainter(Icons.Filled.Refresh),
                                { deleteMine = false; reset = ResetStep.EXPLAIN },
                                enabled = settingsUnlocked,
                            )
                        }
                    }
                }
            }
        }
    }

    if (reset == ResetStep.EXPLAIN) ExplainReset(
        deleteMine, onDeleteMine = { deleteMine = it },
        onNext = { reset = ResetStep.TYPE }, onDismiss = { reset = null },
    )
}

@Composable
private fun RadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String? = null,
    enabled: Boolean = true,
) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    RadioButton(selected = selected, onClick = null, enabled = enabled)
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (tag != null) Surface(
        color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small,
    ) { Text(tag, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium) }
}

@Composable
private fun ExplainReset(deleteMine: Boolean, onDeleteMine: (Boolean) -> Unit, onNext: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Çalışmalar sıfırlansın mı?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Şunlar silinecek:\n• Tamamlanan çalışmalar\n• Quiz sonuçları\n" +
                        "• Yanlış, Takılan ve Favori listeleri\n• İstatistikler\n• Günlük tekrar ve kilit sayaçları\n" +
                        "• Hatırlatma saatleri (yeniden sorulur) ve kelime sayısı ayarı"
                )
                Text(
                    if (deleteMine) "Kelime havuzu silinmez."
                    else "Kelime havuzu silinmez. Kendi kelimelerin ve çalışma sayfaların kalır; " +
                        "sayfalar \"çalışılmadı\" durumuna döner."
                )
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(deleteMine, role = Role.Checkbox, onValueChange = onDeleteMine),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(checked = deleteMine, onCheckedChange = null)
                    Text("Kendi eklediğim kelimeleri de sil")
                }
                if (deleteMine) Text(
                    "Eklediğin kelimeler, görselleri ve çalışma sayfaların da silinecek.",
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = { TextButton(onClick = onNext) { Text("Devam et") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

/** Son onay. Ayarlar ekranının içinde açılır; klavye açıkken de kaydırılabilir. */
@Composable
private fun TypeToReset(deleteMine: Boolean, running: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    Text("Son onay", style = MaterialTheme.typography.titleMedium)
    Text(
        (if (deleteMine) "İlerlemen ve kendi eklediğin kelimeler silinecek. " else "İlerlemen silinecek. ") +
            "Bu işlem geri alınamaz. Onaylamak için $RESET_WORD yaz.",
        style = MaterialTheme.typography.bodyMedium,
    )
    OutlinedTextField(
        text, { text = it }, Modifier.fillMaxWidth(), singleLine = true, enabled = !running,
        label = { Text(RESET_WORD) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = onDismiss, enabled = !running, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) { Text("Vazgeç") }
        Button(
            onClick = onConfirm,
            enabled = !running && text.trim()
                .replace('İ', 'I')
                .replace('ı', 'I')
                .replace('i', 'I')
                .uppercase(Locale.ROOT) == RESET_WORD,
            colors = ButtonDefaults.buttonColors(ActionColor.WRONG.container, ActionColor.WRONG.content),
            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) { Text(if (running) "Sıfırlanıyor…" else "Sıfırla") }
    }
}
