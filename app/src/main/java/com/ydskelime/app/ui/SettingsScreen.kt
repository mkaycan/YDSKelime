package com.ydskelime.app.ui

import android.widget.Toast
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
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.reminder.Reminders
import com.ydskelime.app.ui.theme.ActionColor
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
) {
    val mode by remember { settings.theme }.collectAsState(null, Dispatchers.Main.immediate)
    val size by remember { settings.studySize }.collectAsState(null, Dispatchers.Main.immediate)
    var reset by remember { mutableStateOf<ResetStep?>(null) }
    var deleteMine by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    Scaffold(topBar = { TopBar("Ayarlar", onBack) }) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            Column(
                Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Kelime Yönetimi", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Tüm havuzda arama yapabilir, seçtiklerinle çalışma başlatabilir ya da kendi kelimelerini ekleyebilirsin.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        ActionButton(ActionColor.FIND, "Kelime Bul", rememberVectorPainter(Icons.Filled.Search), onFind)
                        ActionButton(ActionColor.ADD_WORD, "Kelime Ekle", rememberVectorPainter(Icons.Filled.Add), onAddWord)
                    }
                }
                AppCard {
                    Column(Modifier.padding(16.dp).selectableGroup()) {
                        Text("Tema", style = MaterialTheme.typography.titleMedium)
                        ThemeMode.entries.forEach { m ->
                            RadioRow(m.label, m == mode, { scope.launch(Dispatchers.Main) { settings.setTheme(m) } })
                        }
                    }
                }
                AppCard {
                    Column(Modifier.padding(16.dp).selectableGroup()) {
                        Text("Bir çalışmadaki kelime sayısı", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Quiz de aynı kelimeleri sorar. Değişiklik yeni başlayacak çalışmalarda geçerli olur.",
                            style = MaterialTheme.typography.bodyMedium,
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
                            )
                        }
                    }
                }
                ReminderCard(reminders)
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (reset == ResetStep.TYPE) TypeToReset(
                            deleteMine, running, onDismiss = { reset = null },
                            onConfirm = {
                                running = true
                                scope.launch(Dispatchers.Main) {
                                    withContext(NonCancellable) {
                                        reminders.reset()
                                        repo.resetProgress(deleteMine)
                                    }
                                    Toast.makeText(context, "Çalışmalar sıfırlandı.", Toast.LENGTH_SHORT).show()
                                    onReset()
                                }
                            },
                        ) else {
                            Text("Baştan başla", style = MaterialTheme.typography.titleMedium)
                            Text("Bütün ilerlemeni siler. Kelime havuzu silinmez.", style = MaterialTheme.typography.bodyMedium)
                            ActionButton(
                                ActionColor.WRONG, "Çalışmaları sıfırla", rememberVectorPainter(Icons.Filled.Refresh),
                                { deleteMine = false; reset = ResetStep.EXPLAIN },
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
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit, tag: String? = null) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    RadioButton(selected = selected, onClick = null)
    Text(label, style = MaterialTheme.typography.bodyLarge)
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
            onClick = onConfirm, enabled = !running && text.trim() == RESET_WORD,
            colors = ButtonDefaults.buttonColors(ActionColor.WRONG.container, ActionColor.WRONG.content),
            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) { Text(if (running) "Sıfırlanıyor…" else "Sıfırla") }
    }
}
