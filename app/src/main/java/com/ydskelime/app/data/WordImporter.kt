package com.ydskelime.app.data

import android.content.Context
import com.ydskelime.app.domain.Glosses
import com.ydskelime.app.domain.Grouping
import com.ydskelime.app.domain.WordKeys
import org.json.JSONArray
import org.json.JSONObject

/** assets/words.json içeriğini ayrıştırır. Kullanıcı ilerlemesi alanları sonradan atanır. */
object WordImporter {
    /** words.json, yds_exam.json veya grammar_cards.json içeriği değiştiğinde artırılır; kurulu uygulamalar bir sonraki açılışta eşitlenir. */
    const val CONTENT_VERSION = 8

    data class Raw(
        val id: Int, val word: String, val turkish: String, val pronunciation: String = "",
        val exampleEn: String = "", val exampleTr: String = "", val answerForm: String = word,
        val imageFile: String? = null, val emoji: String? = null, val needsReview: Boolean = false,
        val glosses: String = "", val grammarNote: String = "", val frequencyRank: Int = 0,
        val partOfSpeech: String = "", val usageFunction: String = "", val usageReason: String = "",
        val synonyms: String = "",
    )

    fun parse(json: String): List<Raw> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Raw(
                id = o.getInt("id"),
                word = o.getString("word"),
                turkish = o.getString("turkish"),
                pronunciation = text(o, "pronunciation_tr"),
                exampleEn = o.getString("example_en"),
                exampleTr = o.getString("example_tr"),
                answerForm = o.optString("answer_form", o.getString("word")),
                imageFile = if (o.isNull("image_file")) null else o.getString("image_file"),
                emoji = if (o.isNull("emoji")) null else o.getString("emoji"),
                needsReview = o.optBoolean("needs_review", false),
                glosses = o.optJSONArray("example_glosses")?.let { g ->
                    Glosses.encode((0 until g.length()).map { g.getJSONArray(it).run { getString(0) to getString(1) } })
                } ?: "",
                grammarNote = text(o, "grammar_note"),
                frequencyRank = o.optInt("frequency_rank", 0),
                partOfSpeech = text(o, "part_of_speech"),
                usageFunction = text(o, "usage_function"),
                usageReason = text(o, "usage_reason"),
                synonyms = text(o, "synonyms"),
            )
        }
    }

    private fun text(o: JSONObject, key: String) = if (o.isNull(key)) "" else o.getString(key)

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
