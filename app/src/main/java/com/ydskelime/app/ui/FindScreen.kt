package com.ydskelime.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.Repository
import com.ydskelime.app.data.StudyStatus
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.StudyGate
import com.ydskelime.app.domain.Word
import com.ydskelime.app.domain.WordFilter
import com.ydskelime.app.domain.WordSearch
import com.ydskelime.app.ui.theme.ActionColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val filterSaver = Saver<WordFilter, List<Any>>(
    save = { listOf(it.studied?.toString().orEmpty(), it.favorite, it.stuck, it.wrong) },
    restore = {
        WordFilter((it[0] as String).toBooleanStrictOrNull(), it[1] as Boolean, it[2] as Boolean, it[3] as Boolean)
    },
)
private val idsSaver = Saver<Set<Int>, IntArray>(save = { it.toIntArray() }, restore = { it.toSet() })

/** "Kelime Bul": bütün havuzda arama, süzme ve seçilenlerle çalışma başlatma. */
@Composable
fun FindScreen(repo: Repository, onBack: () -> Unit, onOpenCard: (Int) -> Unit, onStudy: (Long) -> Unit) {
    val words by remember { repo.allWordsFlow() }.collectAsState(null, Dispatchers.Main.immediate)
    val status by remember { repo.statusFlow() }.collectAsState(StudyStatus(), Dispatchers.Main.immediate)
    val size by repo.studySize.collectAsState(Grouping.DEFAULT_SIZE, Dispatchers.Main.immediate)
    // Kelime kartına gidip dönünce arama, süzgeç ve seçim yerinde kalır.
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable(stateSaver = filterSaver) { mutableStateOf(WordFilter()) }
    var picked by rememberSaveable(stateSaver = idsSaver) { mutableStateOf(emptySet()) }
    var limitWarning by remember { mutableStateOf(false) }
    var searched by rememberSaveable { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current

    Scaffold(topBar = { TopBar("Kelime Bul", onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("İngilizce veya Türkçe ara") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Aramayı temizle") }
                },
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            )
            FilterRow(filter) { filter = it }
            val all = words ?: return@Column
            val index = remember(all) { WordSearch(all) }
            val found = remember(index, query, filter) { index.find(query, filter) }
            // Yeni aramada liste başa döner; karttan dönüşte yerinde kalır.
            LaunchedEffect(query, filter) {
                val key = "$query|$filter"
                if (searched.isNotEmpty() && searched != key) listState.scrollToItem(0)
                searched = key
            }
            if (found.isEmpty()) Text(
                "Aramana uyan kelime bulunamadı. Yazımı kontrol et ya da filtreleri kaldır.",
                Modifier.weight(1f).fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center,
            ) else {
                Text("${found.size} kelime bulundu", style = MaterialTheme.typography.labelLarge)
                LazyColumn(Modifier.weight(1f), state = listState) {
                    items(found, key = { it.id }) { w ->
                        PickWordRow(
                            w, w.id in picked,
                            onToggle = {
                                focus.clearFocus()   // klavye kapanır, başlatma düğmesi görünür
                                if (w.id in picked) {
                                    picked = picked - w.id
                                    limitWarning = false
                                } else if (picked.size >= size) {
                                    limitWarning = true
                                } else {
                                    picked = picked + w.id
                                }
                            },
                            onClick = { onOpenCard(w.id) }, clickLabel = "Kartı aç",
                        )
                    }
                }
            }
            SelectionBar(
                picked.size, size, status.userGate, enabled = !creating, limitHit = limitWarning || picked.size >= size,
                onClear = { picked = emptySet(); limitWarning = false },
                onStart = {
                    creating = true
                    scope.launch(Dispatchers.Main) {
                        repo.createUserStudy("Seçtiğim ${picked.size} kelime", picked.toList())?.let(onStudy)
                    }
                },
            )
        }
    }
}

@Composable
private fun FilterRow(f: WordFilter, onChange: (WordFilter) -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    @Composable
    fun chip(label: String, on: Boolean, next: WordFilter) = FilterChip(
        selected = on, onClick = { onChange(next) }, label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = ActionColor.FIND.container, selectedLabelColor = ActionColor.FIND.content,
        ),
    )
    chip("Çalışıldı", f.studied == true, f.copy(studied = if (f.studied == true) null else true))
    chip("Çalışılmadı", f.studied == false, f.copy(studied = if (f.studied == false) null else false))
    chip("Favori", f.favorite, f.copy(favorite = !f.favorite))
    chip("Takılan", f.stuck, f.copy(stuck = !f.stuck))
    chip("Yanlış cevap", f.wrong, f.copy(wrong = !f.wrong))
}

/** Seçili sayısı ve başlatma düğmesi. Düğme kapalıysa nedeni üstünde yazar. */
@Composable
private fun SelectionBar(
    count: Int, size: Int, gate: StudyGate, enabled: Boolean, limitHit: Boolean = false,
    onClear: () -> Unit, onStart: () -> Unit,
) = Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Seçilen: $count / $size kelime", Modifier.weight(1f).padding(vertical = 12.dp), fontWeight = FontWeight.Bold)
        if (count > 0) TextButton(onClick = onClear) { Text("Seçimi temizle") }
    }
    if (WindowInsets.ime.getBottom(LocalDensity.current) > 0) return@Column   // yazarken yer sonuç listesine kalsın
    val locked = gate != StudyGate.OPEN
    val info = when {
        gate == StudyGate.DAILY_REVIEW -> "Çalışma kilitli: önce ana menüden günlük hızlı tekrarı bitir."
        locked -> "Çalışma kilitli: önce ana menüden zorunlu tekrarı bitir."
        count == 0 -> "Çalışmak istediğin kelimelerin kutusunu işaretle (en fazla $size kelime)."
        limitHit -> "Ayarlarda belirlenen kelime sınırına ($size) ulaştınız. Sınırı Ayarlar'dan değiştirebilirsiniz."
        else -> null
    }
    if (info != null) Text(
        info,
        style = MaterialTheme.typography.bodySmall,
        color = if (limitHit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ActionButton(
        ActionColor.NEW_STUDY, "Seçilenlerle çalışma başlat",
        rememberVectorPainter(if (locked) Icons.Filled.Lock else Icons.Filled.PlayArrow),
        onStart, enabled = enabled && !locked && count > 0,
    )
}

/** Seçim kutulu kelime satırı. Kutu yalnızca seçer; satırın kalanına dokunmak [onClick]'i çalıştırır. */
@Composable
fun PickWordRow(w: Word, picked: Boolean, onToggle: () -> Unit, onClick: () -> Unit, clickLabel: String) = Row(
    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
) {
    Checkbox(picked, { onToggle() }, Modifier.semantics { contentDescription = "${w.word} kelimesini seç" })
    Column(Modifier.weight(1f).clickable(onClickLabel = clickLabel, onClick = onClick).padding(vertical = 8.dp)) {
        Text(w.word, fontWeight = FontWeight.Bold)
        Text(w.turkish, style = MaterialTheme.typography.bodySmall)
    }
}
