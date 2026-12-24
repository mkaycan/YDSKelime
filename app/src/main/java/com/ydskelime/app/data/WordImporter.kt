package com.ydskelime.app.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import com.ydskelime.app.domain.Glosses
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.WordKeys
import java.io.Reader
import java.io.StringReader

/** assets/words.json içeriğini akış tabanlı (düşük bellekli) ayrıştırır. Kullanıcı ilerlemesi alanları sonradan atanır. */
object WordImporter {
    /** words.json, yds_exam.json veya grammar_cards.json içeriği değiştiğinde artırılır; kurulu uygulamalar bir sonraki açılışta eşitlenir. */
    const val CONTENT_VERSION = 10

    data class Raw(
        val id: Int, val word: String, val turkish: String, val pronunciation: String = "",
        val exampleEn: String = "", val exampleTr: String = "", val answerForm: String = word,
        val imageFile: String? = null, val emoji: String? = null, val needsReview: Boolean = false,
        val glosses: String = "", val grammarNote: String = "", val frequencyRank: Int = 0,
        val partOfSpeech: String = "", val usageFunction: String = "", val usageReason: String = "",
        val synonyms: String = "",
    )

    fun parse(json: String): List<Raw> = parse(StringReader(json))

    fun parseAsset(context: Context): List<Raw> =
        context.assets.open("words.json").bufferedReader(Charsets.UTF_8).use(::parse)

    fun parse(reader: Reader): List<Raw> {
        val list = ArrayList<Raw>(2900)
        JsonReader(reader).use { jr ->
            jr.beginArray()
            while (jr.hasNext()) list.add(readWord(jr))
            jr.endArray()
        }
        return list
    }

    private fun readWord(jr: JsonReader): Raw {
        var id = 0
        var word = ""
        var turkish = ""
        var pronunciation = ""
        var exampleEn = ""
        var exampleTr = ""
        var answerForm: String? = null
        var imageFile: String? = null
        var emoji: String? = null
        var needsReview = false
        var glosses = ""
        var grammarNote = ""
        var frequencyRank = 0
        var partOfSpeech = ""
        var usageFunction = ""
        var usageReason = ""
        var synonyms = ""

        jr.beginObject()
        while (jr.hasNext()) {
            when (jr.nextName()) {
                "id" -> id = jr.nextInt()
                "word" -> word = nextStringOrEmpty(jr)
                "turkish" -> turkish = nextStringOrEmpty(jr)
                "pronunciation_tr" -> pronunciation = nextStringOrEmpty(jr)
                "example_en" -> exampleEn = nextStringOrEmpty(jr)
                "example_tr" -> exampleTr = nextStringOrEmpty(jr)
                "answer_form" -> answerForm = nextStringOrNull(jr)
                "image_file" -> imageFile = nextStringOrNull(jr)
                "emoji" -> emoji = nextStringOrNull(jr)
                "needs_review" -> needsReview = if (jr.peek() == JsonToken.NULL) { jr.nextNull(); false } else jr.nextBoolean()
                "example_glosses" -> glosses = readGlosses(jr)
                "grammar_note" -> grammarNote = nextStringOrEmpty(jr)
                "frequency_rank" -> frequencyRank = if (jr.peek() == JsonToken.NULL) { jr.nextNull(); 0 } else jr.nextInt()
                "part_of_speech" -> partOfSpeech = nextStringOrEmpty(jr)
                "usage_function" -> usageFunction = nextStringOrEmpty(jr)
                "usage_reason" -> usageReason = nextStringOrEmpty(jr)
                "synonyms" -> synonyms = nextStringOrEmpty(jr)
                else -> jr.skipValue()
            }
        }
        jr.endObject()
        return Raw(
            id = id,
            word = word,
            turkish = turkish,
            pronunciation = pronunciation,
            exampleEn = exampleEn,
            exampleTr = exampleTr,
            answerForm = answerForm ?: word,
            imageFile = imageFile,
            emoji = emoji,
            needsReview = needsReview,
            glosses = glosses,
            grammarNote = grammarNote,
            frequencyRank = frequencyRank,
            partOfSpeech = partOfSpeech,
            usageFunction = usageFunction,
            usageReason = usageReason,
            synonyms = synonyms,
        )
    }

    private fun readGlosses(jr: JsonReader): String {
        if (jr.peek() == JsonToken.NULL) {
            jr.nextNull()
            return ""
        }
        val pairs = ArrayList<Pair<String, String>>()
        jr.beginArray()
        while (jr.hasNext()) {
            jr.beginArray()
            val en = if (jr.hasNext()) nextStringOrEmpty(jr) else ""
            val tr = if (jr.hasNext()) nextStringOrEmpty(jr) else ""
            while (jr.hasNext()) jr.skipValue()
            jr.endArray()
            pairs.add(en to tr)
        }
        jr.endArray()
        return Glosses.encode(pairs)
    }

    private fun nextStringOrNull(jr: JsonReader): String? =
        if (jr.peek() == JsonToken.NULL) { jr.nextNull(); null } else jr.nextString()

    private fun nextStringOrEmpty(jr: JsonReader): String = nextStringOrNull(jr) ?: ""

    fun readAsset(context: Context): String =
        context.assets.open("words.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
}

/** words.json ile veritabanını birleştirir (ilk kurulumda ve içerik güncellemesinde). */
object ContentSync {
    data class Plan(val words: List<WordEntity>, val groupCount: Int, val added: Int)

    /**
     * - Var olan kaydın (id) bütün ilerlemesi korunur. Havuz kelimesinin yazımı ve karşılığı words.json'dan güncellenir
     *   (düzeltmeler kurulu uygulamaya böyle ulaşır); öbür alanların yalnızca boş olanları doldurulur.
     *   Kullanıcının eklediği kelimelere dokunulmaz.
     * - Yeni kelimeler eklenir; aynı yazımda bir kelime zaten varsa (ör. kullanıcının eklediği) eklenmez.
     * - Çalışılmış gruplara dokunulmaz: yalnızca çalışılmamış kelimeler + yeniler, sıklık sırasıyla
     *   [nextGroup]'tan başlayarak [size]'lık gruplara dağıtılır (sıra numarası olmayanlar sona kalır).
     */
    fun plan(existing: List<WordEntity>, raw: List<WordImporter.Raw>, nextGroup: Int, size: Int = Grouping.DEFAULT_SIZE): Plan {
        val rawById = raw.associateBy { it.id }
        val ids = existing.mapTo(HashSet()) { it.id }
        val keys = existing.mapTo(HashSet()) { WordKeys.normalize(it.word) }
        val kept = existing.filter { !it.isUser }.map { e -> rawById[e.id]?.let { complete(e, it) } ?: e }
        val added = raw.filter { it.id !in ids && WordKeys.normalize(it.word) !in keys }.map(::newEntity)

        val (studied, open) = (kept + added).partition { it.studied }
        val first = maxOf(nextGroup, (studied.maxOfOrNull { it.groupIndex } ?: -1) + 1)
        val groups = Grouping.intoGroups(byFrequency(open), size)
        val pos = Grouping.assignments(groups)
        val placed = open.map { w ->
            val (g, p) = pos.getValue(w.id)
            w.copy(groupIndex = first + g, position = p)
        }
        return Plan(studied + placed, first + groups.size, added.size)
    }

    fun byFrequency(list: List<WordEntity>): List<Int> =
        list.sortedWith(compareBy({ if (it.frequencyRank > 0) it.frequencyRank else Int.MAX_VALUE }, { it.id })).map { it.id }

    private fun newEntity(r: WordImporter.Raw) = WordEntity(
        r.id, r.word, r.turkish, r.pronunciation, r.exampleEn, r.exampleTr, r.answerForm,
        r.imageFile, r.emoji, r.needsReview, groupIndex = 0, position = 0,
        exampleGlosses = r.glosses, grammarNote = r.grammarNote, frequencyRank = r.frequencyRank,
        partOfSpeech = r.partOfSpeech, usageFunction = r.usageFunction, usageReason = r.usageReason,
        synonyms = r.synonyms,
    )

    private fun complete(e: WordEntity, r: WordImporter.Raw): WordEntity {
        // Cümle eksikse cümleye bağlı alanlar birlikte gelir; var olan cümle değiştirilmez.
        val sameSentence = e.exampleEn.isBlank() || e.exampleEn == r.exampleEn
        return e.copy(
            word = r.word,
            turkish = r.turkish,
            pronunciation = if (e.word == r.word) e.pronunciation.ifBlank { r.pronunciation } else r.pronunciation,
            exampleEn = e.exampleEn.ifBlank { r.exampleEn },
            exampleTr = e.exampleTr.ifBlank { r.exampleTr },
            answerForm = if (e.exampleEn.isBlank()) r.answerForm else e.answerForm,
            imageFile = e.imageFile ?: r.imageFile,
            emoji = e.emoji ?: r.emoji,
            needsReview = r.needsReview,
            exampleGlosses = if (sameSentence) r.glosses else e.exampleGlosses,
            grammarNote = if (sameSentence) r.grammarNote else e.grammarNote,
            frequencyRank = r.frequencyRank,
            partOfSpeech = r.partOfSpeech,
            usageFunction = if (sameSentence) r.usageFunction else e.usageFunction,
            usageReason = if (sameSentence) r.usageReason else e.usageReason,
            synonyms = r.synonyms.ifBlank { e.synonyms },
        )
    }
}
