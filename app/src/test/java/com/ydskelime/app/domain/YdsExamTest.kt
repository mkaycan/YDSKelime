package com.ydskelime.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class YdsExamTest {

    private fun samplePool(): List<Word> {
        val base = listOf(
            Word(1, "abundant", "bol, bereketli", "", "Cheap consumer goods are abundant in this region.", "Bu bölgede ucuz tüketici malları boldur.", "abundant", partOfSpeech = "adj"),
            Word(2, "abolish", "yürürlükten kaldırmak", "", "The parliament voted to abolish the outdated law.", "Meclis eski yasayı yürürlükten kaldırmak için oy verdi.", "abolish", partOfSpeech = "verb"),
            Word(3, "accelerate", "hızlandırmak", "", "New policies will accelerate economic growth.", "Yeni politikalar ekonomik büyümeyi hızlandıracaktır.", "accelerate", partOfSpeech = "verb"),
            Word(4, "accurate", "doğru, kesin", "", "The report provides an accurate summary of events.", "Rapor olayların doğru bir özetini sunar.", "accurate", partOfSpeech = "adj"),
            Word(5, "achieve", "başarmak", "", "She worked hard to achieve her academic goals.", "Akademik hedeflerine ulaşmak için çok çalıştı.", "achieve", partOfSpeech = "verb"),
            Word(6, "adapt", "uyum sağlamak", "", "Animals must adapt to sudden climate changes.", "Hayvanlar ani iklim değişikliklerine uyum sağlamalıdır.", "adapt", partOfSpeech = "verb"),
            Word(7, "adequate", "yeterli", "", "Every school needs adequate funding for science labs.", "Her okulun fen laboratuvarları için yeterli bütçeye ihtiyacı vardır.", "adequate", partOfSpeech = "adj"),
            Word(8, "decline", "azalmak, reddetmek", "", "Sales began to decline after the price increase.", "Fiyat artışından sonra satışlar azalmaya başladı.", "decline", partOfSpeech = "verb"),
            Word(9, "enhance", "artırmak, geliştirmek", "", "Regular reading can enhance your vocabulary.", "Düzenli okuma kelime dağarcığını geliştirebilir.", "enhance", partOfSpeech = "verb"),
            Word(10, "despite", "-e rağmen", "", "Despite the heavy rain, the match continued.", "Şiddetli yağmura rağmen maç devam etti.", "Despite", partOfSpeech = "prep", usageFunction = "Zıtlık edatı", usageReason = "Ardından isim öbeği geldiği için despite seçilmiştir."),
            Word(11, "although", "-e rağmen, gerçi", "", "Although the task was difficult, they finished on time.", "Görev zor olmasına rağmen zamanında bitirdiler.", "Although", partOfSpeech = "conj", usageFunction = "Zıtlık bağlacı", usageReason = "Ardından tam cümle geldiği için although kullanılmıştır."),
            Word(12, "whereas", "oysa, halbuki", "", "Cities grow rapidly whereas rural areas lose population.", "Şehirler hızla büyürken kırsal alanlar nüfus kaybediyor.", "whereas", partOfSpeech = "conj", usageFunction = "Karşıtlık bağlacı", usageReason = "İki zıt durumu doğrudan kıyasladığı için whereas tercih edilir."),
            Word(13, "throughout", "boyunca, her yerinde", "", "The festival attracted visitors throughout the country.", "Festival ülke genelinden ziyaretçi çekti.", "throughout", partOfSpeech = "prep"),
            Word(14, "unless", "-medikçe, -madıkça", "", "We cannot proceed unless the board approves the budget.", "Kurul bütçeyi onaylamadıkça ilerleyemeyiz.", "unless", partOfSpeech = "conj"),
            Word(15, "provided", "şartıyla", "", "You may borrow the book provided you return it Friday.", "Cuma günü iade etmen şartıyla kitabı ödünç alabilirsin.", "provided", partOfSpeech = "conj"),
            Word(16, "beneath", "altında", "", "Ancient coins were discovered beneath the old temple.", "Eski tapınağın altında antik sikkeler bulundu.", "beneath", partOfSpeech = "prep"),
            Word(17, "within", "içinde", "", "Applicants will receive a reply within two weeks.", "Başvuranlar iki hafta içinde yanıt alacaktır.", "within", partOfSpeech = "prep"),
            Word(18, "beyond", "ötesinde", "", "The results went far beyond our initial expectations.", "Sonuçlar başlangıçtaki beklentilerimizin çok ötesine geçti.", "beyond", partOfSpeech = "prep"),
        )
        return base
    }

    private fun sampleBank(): YdsBank {
        val pc = (1..6).map { i ->
            YdsBankItem(
                id = "pc0$i",
                prompt = "Sample prep/conj question $i _____ the evidence.",
                options = listOf("despite", "although", "because", "unless", "whereas"),
                correctIndex = 0,
                explanation = "Açıklama pc0$i",
                wordIds = listOf(if (i <= 2) 10 else 1),
            )
        }
        val rs = (1..8).map { i ->
            YdsBankItem(
                id = "rs0$i",
                prompt = "Restatement stem sentence $i.",
                options = listOf("Opt A $i", "Opt B $i", "Opt C $i", "Opt D $i", "Opt E $i"),
                correctIndex = i % 5,
                explanation = "Açıklama rs0$i",
                wordIds = listOf(if (i <= 3) i else 18),
            )
        }
        val pg = (1..3).map { p ->
            YdsPassage(
                id = "pg0$p",
                title = "Passage $p",
                text = "Academic passage text $p discussing research findings.",
                wordIds = listOf(p, p + 1),
                questions = (1..3).map { q ->
                    YdsBankItem(
                        id = "pg0${p}_q$q",
                        prompt = "According to passage $p, question $q?",
                        options = listOf("PA $p$q", "PB $p$q", "PC $p$q", "PD $p$q", "PE $p$q"),
                        correctIndex = q % 5,
                        explanation = "Paragraf $p soru $q açıklaması.",
                    )
                },
            )
        }
        return YdsBank(pc, rs, pg)
    }

    @Test fun `en az 5 calisilmis kelime yoksa bos liste doner`() {
        val pool = samplePool()
        val gen = YdsExamGenerator(pool, sampleBank(), Random(1))
        assertTrue(gen.generate(pool.take(4), YdsExamSize.MINI).isEmpty())
    }

    @Test fun `deneme sinavi 5 bolumu de icerir ve her sorunun 5 farkli sikki vardir`() {
        val pool = samplePool()
        val studied = pool.take(12)
        val gen = YdsExamGenerator(pool, sampleBank(), Random(42))
        val qs = gen.generate(studied, YdsExamSize.MINI)

        assertEquals(YdsExamSize.MINI.approxTotal, qs.size)
        assertEquals(YdsSection.entries.toSet(), qs.map { it.section }.toSet())
        assertEquals("Aynı sınavda yinelenen soru kimliği olmamalı", qs.size, qs.map { it.id }.toSet().size)

        for (q in qs) {
            assertEquals("Tam 5 şık olmalı: ${q.id}", 5, q.options.size)
            assertEquals("5 şık birbirinden farklı olmalı: ${q.id}", 5, q.options.map { it.lowercase() }.toSet().size)
            assertTrue("correctIndex 0..4 aralığında olmalı: ${q.id}", q.correctIndex in 0..4)
            assertTrue("Açıklama dolu olmalı: ${q.id}", q.explanation.isNotBlank())
        }
        // Paragraf soruları kendi paragraf metnini taşır
        val passageQs = qs.filter { it.section == YdsSection.PASSAGE }
        assertEquals(3, passageQs.size)
        assertTrue(passageQs.all { !it.passageText.isNullOrBlank() && !it.passageTitle.isNullOrBlank() })
    }

    @Test fun `ardisik denemelerde yakin zamanda sorulan banka ogeleri tekrarlanmaz`() {
        val pool = samplePool()
        val bank = sampleBank()
        val studied = pool.take(12)
        val gen = YdsExamGenerator(pool, bank, Random(7))

        val first = gen.generate(studied, YdsExamSize.MINI)
        val firstBankIds = first.mapNotNull { it.bankItemId }.toSet()
        val recent = YdsExamGenerator.nextRecentBankIds(emptySet(), firstBankIds, bank.allBankIds())

        val second = gen.generate(studied, YdsExamSize.MINI, recentBankIds = recent)
        val secondRestatements = second.filter { it.section == YdsSection.RESTATEMENT }.mapNotNull { it.bankItemId }.toSet()
        val firstRestatements = first.filter { it.section == YdsSection.RESTATEMENT }.mapNotNull { it.bankItemId }.toSet()
        assertTrue("Ardışık denemede yakın anlam soruları tekrar etmemeli", (firstRestatements intersect secondRestatements).isEmpty())

        val firstPassages = first.filter { it.section == YdsSection.PASSAGE }.mapNotNull { it.bankItemId }.toSet()
        val secondPassages = second.filter { it.section == YdsSection.PASSAGE }.mapNotNull { it.bankItemId }.toSet()
        assertTrue("Ardışık denemede aynı paragraf hemen tekrar etmemeli", (firstPassages intersect secondPassages).isEmpty())
    }

    @Test fun `tum banka tuketilince nextRecentBankIds donguyu sifirlar`() {
        val all = setOf("a", "b", "c")
        val after1 = YdsExamGenerator.nextRecentBankIds(emptySet(), listOf("a", "b"), all)
        assertEquals(setOf("a", "b"), after1)
        val after2 = YdsExamGenerator.nextRecentBankIds(after1, listOf("c"), all)
        assertEquals(setOf("c"), after2)
    }
}
