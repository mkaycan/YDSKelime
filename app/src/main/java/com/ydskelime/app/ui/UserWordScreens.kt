package com.ydskelime.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.SaveResult
import com.ydskelime.app.data.StudyStatus
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.QuizKind
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.Word
import com.ydskelime.app.domain.YdsExamSize
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.correctGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ Kelime Ekle / Düzenle

data class WordForm(
    val word: String = "",
    val turkish: String = "",
    val reading: String = "",
    val example: String = "",
    val image: String? = null,
    val error: String? = null,
    val info: String? = null,
    val saved: Boolean = false,
)

class WordFormViewModel(private val repo: Repository, val editId: Int?) : ViewModel() {
    private val _form = MutableStateFlow(WordForm())
    val form: StateFlow<WordForm> = _form
    val userWords = repo.userWordsFlow()
    private var storedImage: String? = null
    private var saving = false

    init {
        if (editId != null) viewModelScope.launch {
            repo.wordFlow(editId).first()?.let {
                storedImage = it.imageFile
                _form.value = WordForm(it.word, it.turkish, it.pronunciation, it.exampleEn, it.imageFile)
            }
        }
    }

    fun edit(change: (WordForm) -> WordForm) {
        _form.value = change(_form.value).copy(error = null, info = null)
    }

    fun pickImage(uri: Uri) = viewModelScope.launch {
        val path = repo.importImage(uri)
        if (path == null) _form.value = _form.value.copy(error = "Görsel okunamadı, başka bir görsel seç.")
        else setImage(path)
    }

    fun setImage(path: String?) {
        discardUnsaved()
        edit { it.copy(image = path) }
    }

    private fun discardUnsaved() {
        _form.value.image?.takeIf { it != storedImage }?.let(repo::deleteImage)
    }

    fun save() {
        if (saving) return
        saving = true
        val f = _form.value
        viewModelScope.launch {
            when (val r = repo.saveUserWord(editId, f.word, f.turkish, f.example, f.image, f.reading)) {
                SaveResult.MissingFields ->
                    _form.value = f.copy(error = "İngilizce kelime ve Türkçe karşılık zorunlu.", info = null)
                is SaveResult.Duplicate -> _form.value = f.copy(
                    error = "\"${r.existing.word}\" zaten listede: ${r.existing.turkish}. Yeniden eklenmedi.", info = null,
                )
                is SaveResult.Saved -> {
                    storedImage = f.image
                    _form.value = if (editId != null) f.copy(error = null, saved = true)
                    else WordForm(info = "\"${f.word.trim()}\" eklendi.").also { storedImage = null }
                }
            }
            saving = false
        }
    }

    fun delete(id: Int) = viewModelScope.launch { repo.deleteUserWord(id) }

    override fun onCleared() = discardUnsaved()
}

@Composable
fun AddWordScreen(
    vm: WordFormViewModel,
    onBack: () -> Unit,
    onEdit: (Int) -> Unit,
    onOpenCard: (Int) -> Unit,
) {
    val form by vm.form.collectAsStateWithLifecycle()
    val mine by vm.userWords.collectAsState(emptyList(), Dispatchers.Main.immediate)
    var deleting by remember { mutableStateOf<Word?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pickImage(uri)
    }
    if (form.saved) {
        LaunchedEffect(Unit) { onBack() }
    }
    deleting?.let { w ->
        ConfirmDelete(
            "\"${w.word}\" silinsin mi?", "Kelime; listelerden ve çalışma sayfalarından da silinir. Geri alınamaz.",
            onConfirm = { vm.delete(w.id) }, onDismiss = { deleting = null },
        )
    }
    Scaffold(topBar = { TopBar(if (vm.editId == null) "Kelime Ekle" else "Kelimeyi Düzenle", onBack) }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    form.word, { v -> vm.edit { it.copy(word = v) } }, Modifier.fillMaxWidth(),
                    label = { Text("İngilizce kelime *") }, singleLine = true,
                )
            }
            item {
                OutlinedTextField(
                    form.turkish, { v -> vm.edit { it.copy(turkish = v) } }, Modifier.fillMaxWidth(),
                    label = { Text("Türkçe karşılık *") }, singleLine = true,
                )
            }
            item {
                OutlinedTextField(
                    form.reading, { v -> vm.edit { it.copy(reading = v) } }, Modifier.fillMaxWidth(),
                    label = { Text("Türkçe okunuş (isteğe bağlı)") }, singleLine = true,
                )
            }
            item {
                OutlinedTextField(
                    form.example, { v -> vm.edit { it.copy(example = v) } }, Modifier.fillMaxWidth(),
                    label = { Text("Örnek cümle (isteğe bağlı)") }, minLines = 2,
                )
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    form.image?.let { WordVisual(Word(0, form.word, "", imageFile = it), size = 72.dp) }
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text(if (form.image == null) "Görsel seç (isteğe bağlı)" else "Değiştir") }
                    if (form.image != null) TextButton(onClick = { vm.setImage(null) }) { Text("Kaldır") }
                }
            }
            form.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            form.info?.let { item { Text(it, color = correctGreen) } }
            item {
                ActionButton(
                    ActionColor.ADD_WORD, if (vm.editId == null) "Ekle" else "Kaydet",
                    rememberVectorPainter(if (vm.editId == null) Icons.Filled.Add else Icons.Filled.Check), vm::save,
                )
            }
            if (vm.editId == null && mine.isNotEmpty()) {
                item {
                    Text("Eklediğim kelimeler (${mine.size})", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp))
                }
                items(mine, key = { it.id }) { w ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { WordRow(w, onClick = { onOpenCard(w.id) }) }
                        IconButton(onClick = { onEdit(w.id) }) { Icon(Icons.Filled.Edit, "${w.word} kelimesini düzenle") }
                        IconButton(onClick = { deleting = w }) { Icon(Icons.Filled.Delete, "${w.word} kelimesini sil") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmDelete(title: String, text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text("Sil") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

// ------------------------------------------------------------------ Benim Çalışmam

@Composable
fun MyStudiesScreen(
    repo: Repository,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onStudy: (Long) -> Unit,
    onStart: (QuizKind) -> Unit,
    onStartMandatoryExam: (YdsExamSize) -> Unit = {},
) {
    val studies by remember { repo.userStudiesFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val status by remember { repo.statusFlow() }.collectAsState(StudyStatus(), Dispatchers.Main.immediate)
    val mine by remember { repo.userWordsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val size by repo.studySize.collectAsState(Grouping.DEFAULT_SIZE, Dispatchers.Main.immediate)
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<Long?>(null) }
    var renaming by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var renameDraft by remember { mutableStateOf(TextFieldValue("")) }
    deleting?.let { id ->
        ConfirmDelete(
            "Çalışma sayfası silinsin mi?", "Yalnızca sayfa silinir; kelimelerin ve ilerlemen kalır.",
            onConfirm = { scope.launch { repo.deleteUserStudy(id) } }, onDismiss = { deleting = null },
        )
    }
    renaming?.let { (id, _) ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Çalışmayı Yeniden Adlandır") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it },
                        label = { Text("Yeni çalışma adı") },
                        singleLine = true,
                        keyboardOptions = turkishTextKeyboardOptions(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TurkishCharQuickRow(
                        onInsert = { ch -> renameDraft = insertAtSelection(renameDraft, ch) },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameDraft.text.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch { repo.renameUserStudy(id, trimmed) }
                            renaming = null
                        }
                    },
                    enabled = renameDraft.text.isNotBlank(),
                ) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text("Vazgeç") }
            },
        )
    }
    Scaffold(topBar = { TopBar("Benim Çalışmam", onBack) }) { pad ->
        val list = studies ?: return@Scaffold
        val words = mine ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                if (words.isEmpty()) Text(
                    "Çalışma sayfası açmak için Ayarlar bölümünden Kelime Ekle ile kendi kelimelerini ekleyebilir ya da Kelime Bul'dan kelime seçebilirsin."
                ) else ActionButton(
                    ActionColor.NEW_STUDY, "Yeni çalışma sayfası aç", rememberVectorPainter(Icons.Filled.Add), onCreate,
                )
            }
            val locked = status.userGate != StudyGate.OPEN
            if (locked) item { GateCard(status.userGate, status.progress, onStart, onStartMandatoryExam) }
            items(list, key = { it.id }) { s ->
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            IconButton(onClick = {
                                renameDraft = TextFieldValue(s.name, TextRange(s.name.length))
                                renaming = s.id to s.name
                            }) { Icon(Icons.Filled.Edit, "${s.name} sayfasını yeniden adlandır") }
                            IconButton(onClick = { deleting = s.id }) { Icon(Icons.Filled.Delete, "${s.name} sayfasını sil") }
                        }
                        AppProgress(if (s.total == 0) 0f else s.done.toFloat() / s.total)
                        Text("${s.done} / ${s.total} kelime çalışıldı")
                        if (s.finished) Text(if (s.total == 0) "Bu sayfada kelime kalmadı." else "Sayfa tamamlandı.", color = correctGreen)
                        else ActionButton(
                            ActionColor.NEW_STUDY, "Çalış (${minOf(size, s.total - s.done)} kelime)",
                            rememberVectorPainter(if (locked) Icons.Filled.Lock else Icons.Filled.PlayArrow),
                            { onStudy(s.id) }, enabled = !locked,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CreateStudyScreen(repo: Repository, onBack: () -> Unit) {
    val mine by remember { repo.userWordsFlow() }.collectAsState(emptyList(), Dispatchers.Main.immediate)
    val size by repo.studySize.collectAsState(Grouping.DEFAULT_SIZE, Dispatchers.Main.immediate)
    var name by remember { mutableStateOf(TextFieldValue("Benim Çalışmam", TextRange("Benim Çalışmam".length))) }
    var picked by remember { mutableStateOf(emptySet<Int>()) }
    var limitWarning by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val maxPick = minOf(size, mine.size)
    Scaffold(topBar = { TopBar("Yeni Çalışma Sayfası", onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Sayfa adı") },
                singleLine = true,
                keyboardOptions = turkishTextKeyboardOptions(),
            )
            TurkishCharQuickRow(onInsert = { ch -> name = insertAtSelection(name, ch) })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Seçilen: ${picked.size} / $size kelime", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                TextButton(onClick = {
                    limitWarning = false
                    picked = if (picked.size >= maxPick && maxPick > 0) emptySet()
                    else mine.take(size).map { it.id }.toSet()
                }) { Text(if (picked.size >= maxPick && maxPick > 0) "Temizle" else "Tümünü seç") }
            }
            if (limitWarning || picked.size >= size) {
                Text(
                    "Ayarlarda belirlenen kelime sınırına ($size) ulaştınız. Sınırı Ayarlar'dan değiştirebilirsiniz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            LazyColumn(Modifier.weight(1f)) {
                items(mine, key = { it.id }) { w ->
                    val isSelected = w.id in picked
                    val toggle = {
                        if (isSelected) {
                            picked = picked - w.id
                            limitWarning = false
                        } else if (picked.size >= size) {
                            limitWarning = true
                        } else {
                            picked = picked + w.id
                        }
                    }
                    PickWordRow(w, isSelected, toggle, toggle, clickLabel = "Seç")
                }
            }
            ActionButton(
                ActionColor.NEW_STUDY, "Sayfayı oluştur", rememberVectorPainter(Icons.Filled.Check),
                {
                    creating = true
                    scope.launch(Dispatchers.Main) { repo.createUserStudy(name.text, picked.toList()); onBack() }
                },
                enabled = picked.isNotEmpty() && !creating,
            )
        }
    }
}

private fun turkishTextKeyboardOptions(): KeyboardOptions = KeyboardOptions(
    capitalization = KeyboardCapitalization.Sentences,
    autoCorrectEnabled = true,
    keyboardType = KeyboardType.Text,
    imeAction = ImeAction.Done,
    hintLocales = LocaleList("tr"),
)

private fun insertAtSelection(current: TextFieldValue, ch: String): TextFieldValue {
    val start = minOf(current.selection.start, current.selection.end).coerceIn(0, current.text.length)
    val end = maxOf(current.selection.start, current.selection.end).coerceIn(0, current.text.length)
    val nextText = buildString(current.text.length + ch.length) {
        append(current.text, 0, start)
        append(ch)
        append(current.text, end, current.text.length)
    }
    return TextFieldValue(nextText, TextRange(start + ch.length))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TurkishCharQuickRow(onInsert: (String) -> Unit) {
    var upper by remember { mutableStateOf(false) }
    val chars = if (upper) listOf("Ç", "Ğ", "I", "İ", "Ö", "Ş", "Ü") else listOf("ç", "ğ", "ı", "i", "ö", "ş", "ü")
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            onClick = { upper = !upper },
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Text(
                if (upper) "a" else "A",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
        chars.forEach { ch ->
            Surface(
                onClick = { onInsert(ch) },
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Text(
                    ch,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}
