# YDS Kelime — Oturum Devir Teslim Belgesi (HANDOFF)

> Her oturum sonunda (veya `git push` öncesinde) bu şablondaki alanlar güncel durumla yenilenir.

## 1. Güncel Sürüm ve Ortam Özeti
- **Son güncelleme:** 23.12.2026
- **Uygulama sürümü:** `4.7` (`versionCode 16`)
- **Room veritabanı sürümü:** `7` (`app/schemas/com.ydskelime.app.data.AppDatabase/7.json` — `MIGRATION_1_2` … `MIGRATION_6_7`; v4.7'de şema değişmedi)
- **İçerik sürümü (`WordImporter.CONTENT_VERSION`):** `9` (`assets/words.json` + bağımsız 145 soruluk `assets/yds_exam.json` + 42 alt başlıklı `assets/grammar_cards.json`)
- **Kelime havuzu:** 2.886 kelime (Drive YDS PDF'lerinden +126 yeni kelime dahil; 7 sözcük türü; `needs_review: 0`; 72 edat/bağlaç kullanım ve tercih gerekçesi kaydı; 2.704 kelimede eş anlamlı) + 145 soruluk bağımsız 5 şıklı YDS bankası + 12 ana başlık altında 42 alt başlıklı çevrimdışı Gramer kartı (98 YDS örneği, 117 sınav taktiği)
- **Git / GitHub durumu:** `https://github.com/mkaycan/YDSKelime` (`main` dalı; yerel commit'ler push onayı bekliyor)
- **Son debug APK:** `C:\Users\mkema\.gemini\antigravity\scratch\YDSKelime\app\build\outputs\apk\debug\app-debug.apk`
- **İmza anahtarı:** yerel `~/.android/debug.keystore`

## 2. Doğrulama ve Test Durumu
- **`.\gradlew.bat testDebugUnitTest lintDebug assembleDebug`:** Geçti (**132/132** Android birim/geçiş/UI testi, 27 test sınıfı, `lintDebug` temiz)
- **`python tools/test_merge.py`:** Geçti (**2/2**)
- **`python tools/test_content.py`:** Geçti (**17/17** — 42 alt başlıklı gramer kartı, eş anlamlılar ve sıfır cümle çakışması doğrulamaları dahil)
- **Görsel doğrulama:** Robolectric UI ekran görüntüleri doğrulandı (`06_yazma.png`, `47_gramer_liste.png`, `48_gramer_detay_acik.png`, `49_gramer_detay_koyu.png`, `50_normal_ceviri_karti.png`).
- **Gerçek cihaz doğrulaması:** v4.1 gerçek telefonda doğrulandı; v4.7 APK'sı gerçek cihazda test edilmeyi bekliyor.

## 3. Son Oturumda Yapılan Değişiklikler
- **v4.7 (`versionCode 16`, Room v7 değişmedi, `CONTENT_VERSION 9`):**
  - **42 Alt Başlıklı Bağımsız Gramer Kartları (`data/grammar_cards.json`, `tools/grammar_cards.py`, `GrammarScreen.kt`):** 12 ana başlık altındaki genel gramer konuları 42 bağımsız alt başlık kartına bölündü (Tenses: 8, Modals: 4, Passive & Causatives: 3, Conjunctions: 5, Prepositions: 3, Relative Clauses: 3, Noun Clauses: 3, Reduction: 3, Conditionals: 4, Gerund & Infinitive: 2, Quantifiers: 2, Inversion: 2 — toplam 98 YDS örneği, 117 sınav taktiği). Liste ekranına yatay `LazyRow` ana başlık filtre çipleri eklendi.
  - **30 Soruluk Çalışma Sonrası Quiz, 3 İpucu Kuralı ve Cümle Tamamlama Taşıması (`QuizGenerator.kt`, `TypingRules.kt`, `QuizRun.kt`, `SessionViewModel.kt`, `SessionScreen.kt`, `ExamsHubScreen.kt`):** Çalışma sonrası quizden `FILL_BLANK` tamamen çıkarılıp **Sınavlar → Cümle Tamamlama Sınavı** (`QuizKind.SENTENCE_COMPLETION`) olarak taşındı. Çalışma quizi sabit 30 soruya (10 TR→EN + 10 EN→TR + 10 Yazdırma) uyarlandı. Yazdırma sorusunda 3 ipucu hakkı (`İpucu (x/3)`: 1. ipucu ilk harf, 2. ve 3. ipucu açılmamış rastgele harfler, 3 hak dolduktan sonra yeni ipucunda otomatik yanlış + doğru cevap gösterimi) eklendi.
  - **Ayarlar'da Cümle Çeviri Görünümü (`SettingsStore.kt`, `SettingsScreen.kt`, `WordCard.kt`, `AppNav.kt`):** DataStore'da kalıcı `TranslationViewMode` (**İnterlineer** / **Normal Cümle Çevirisi**) ve `LocalTranslationView` ile hem `FlipWordCard` hem `WordCardScreen`'de anlık geçiş eklendi.
- **v4.6 (`versionCode 15`, Room v6 → v7 `MIGRATION_6_7`, `CONTENT_VERSION 8`):**
  - **Drive PDF Kelime Taraması (+126 Yeni Kelime, 2.760 → 2.886):** Google Drive `Sınav Hazırlık/YDS Hazırlık` altındaki metin okunabilir PDF'ler (38 Udemy Kelime/Phrasal PDF'i, `YDS_YOKDIL_Gramer_Kitapcigi.pdf` ve `Hafıza teknikleri ile kelimeler.pdf`) taranarak mevcut havuzda olmayan 126 YDS kelimesi (`id 2761..2886`) içerik hattından (`data/merged_words.json`, `data/gen/drive_yds.txt`, `data/pronunciation_fix.txt`, `data/gloss/interlinear.txt`, `data/pos_overrides.txt`, `data/prep_conj_usage.txt`) eklendi (`needs_review: 0`). Tarama görüntüsü içeren 11 PDF (`chars=0`) uydurulmadan raporlandı.
  - **Eş Anlamlılar (`data/synonyms.txt`, `tools/synonyms.py`, Room `words.synonyms`):** 2.704/2.886 kelimeye eş anlamlı eklendi (`Listeler/` PDF'leri + YDS akademik eş anlamlılar + WordNet POS eşleşmesi). Hem çalışma kartı arka yüzünde hem de tam kelime kartında (`WordCard.kt`) `"Eş Anlamlılar"` kutusu ve etiketleri eklendi; `QuizGenerator` eş anlamlıları çeldiricilerden çıkarır.
  - **Yeni Çevrimdışı "Gramer" Bölümü ve Vurgulu YDS Taktik Kutuları (`data/grammar_cards.json`, `tools/grammar_cards.py`, `GrammarImporter.kt`, `GrammarScreen.kt`):** Drive gramer PDF'leri ve doğrulanmış YouTube YDS kaynaklarından (Sınav Kampı — Hakkı Hoca & Ece Hoca, Akın Dil Eğitim, Modadil, Berk Hoca) derlenen 12 temel YDS gramer kartı (48 akademik YDS örneği, 50 sınav taktiği) eklendi. Ana ekrana `ActionColor.GRAMMAR` ile **Gramer** düğmesi, liste ekranına kategori filtreleri ve `Dispatchers.Default` araması (`LazyColumn` + `key`), detay ekranına ise hem açık hem koyu temada yüksek kontrastlı amber/altın zeminli **"YDS Taktiği / Sınav İpucu"** `Surface` kutusu eklendi.
  - **Testler:** `Migration6To7Test` (Room v6→v7 geçişi, ilerleme korunması, `CONTENT_VERSION 8` senkronu, `grammarTopics()`, `QuizGenerator` eş anlamlı filtresi) ve `ScreensTest` (Eş Anlamlılar + Gramer liste/filtre/vurgulu taktik kutusu açık/koyu tema) eklendi; mevcut testlerin havuz büyüklüğü beklentileri 2.886 kelime / 289 gruba güncellendi.
- **v4.4 (`versionCode 13`, Room v5 → v6 `MIGRATION_5_6`, `CONTENT_VERSION 7`):**
  - **Quiz Cümlelerinden Tamamen Bağımsız YDS Deneme Havuzu:** `data/yds_exam_bank.json` 5 bölümün tamamını kapsayacak biçimde 145 özgün soruya genişletildi (35 boşluk doldurma, 25 edat/bağlaç, 30 EN↔TR çeviri, 25 yakın anlam, 10 paragraf / 30 soru). `tools/yds_exam.py` ve `tools/test_content.py` içine `words.json` ile katı sıfır cümle çakışması denetimi eklendi.
  - **Her Seferinde Tekrarsız Yeni Soru Üretimi ve Tükenme Bildirimi:** `YdsExamGenerator` artık `words.json` örnek cümlelerini hiç kullanmadan, Room'daki indeksli `GROUP BY bankGroupId` kullanım geçmişine göre çözülmemiş soruları öncelikli seçer; tükendiğinde kullanıcıyı bilgilendirip **"En Eski / En Az Çözülenlerden Devam Et"** seçeneği sunar.
  - **Geçmiş Deneme Sınavları Arşivi (Room v6 `MIGRATION_5_6`):** `yds_exams` ve `yds_exam_questions` tabloları eklendi (mevcut tablolara dokunulmadı; `Migration5To6Test` ile doğrulandı). Sınavlar ekranında **"Geçmiş Deneme Sınavları"** listesi, **"İncele"** ekranı (`YdsExamReviewScreen` — tarih, puan/yüzde, doğru/yanlış/boş, 5 bölüm dağılımı, filtre çipleri ve tüm 5 şık + açıklama) ve **"Yeniden Çöz"** akışı eklendi; sınav sırasında **"Boş Bırak"** desteği eklendi.
- **v4.3 (`versionCode 12`, Room v5 değişmedi, `CONTENT_VERSION 6` + `assets/yds_exam.json`):**
  - **Yeni "Sınavlar" Bölümü (`ExamsHubScreen`):** Ana ekrandaki "Yazma Sınavı" karesi **"Sınavlar"** olarak güncellendi; Yazma Sınavı bu merkezin altına taşındı.
  - **5 Şıklı Çevrimdışı YDS Deneme Sınavı (`YdsExam.kt`, `YdsExamImporter.kt`, `YdsExamScreen.kt`, `data/yds_exam_bank.json`, `tools/yds_exam.py`):** Çalışılan kelimelerden (en az 5 kelime çalışıldıysa; aksi hâlde pasif olup nedeni ekranda yazar) 5 şıklı (A–E) ve 5 bölümlü (Cümlede Boşluk Doldurma, Edat/Bağlaç, EN↔TR Çeviri, En Yakın Anlamlı Cümle, Paragraf Anlama) deneme sınavı eklendi (Mini 15 / Orta 26 / Tam 41 soru; ardışık denemelerde DataStore `recent_yds_items` ile tekrarsız döngü).
  - **Tamamlanan Çalışma Sınavlarını Tekrar Çözme (`QuizKind.STUDY_RETAKE`):** Tamamlanmış hazır çalışma grupları (`completedGroupsFlow`) ve "Benim Çalışmam" sayfaları Sınavlar ekranında listelenip yeni çalışma kilit/grup sayaçlarını bozmadan tekrar çözülebilir.
  - **Kutucuklu İnterlineer Kelime Kartı (`WordCard.kt`):** `"Satır Altı Bire Bir Dizilim (İnterlineer)"` başlığı altında `remember` önbellekli, hafif yuvarlatılmış iki satırlı kutucuklar (`FlowRow`) ve hem aydınlık hem karanlık temada mavi vurgulu hedef kelime kutusu eklendi.
  - **Donma Önleme ve Performans:** Tüm Room/JSON/soru üretimi işlemleri `Dispatchers.IO` / `Dispatchers.Default` üzerinde yürür; `LazyColumn` listelerinde benzersiz `key`, `FlowRow` içinde gölgesiz hafif kutular ve yükleniyor göstergesi (`CircularProgressIndicator`) kullanılır.
  - **Testler:** `YdsExamTest` (4 test), `StudySizeTest` (`STUDY_RETAKE` testi), `ScreensTest` (Sınavlar + 5 şıklı YDS + kutucuklu interlineer açık/koyu tema) ve `test_content.py` (YDS banka doğrulama testleri) eklendi.
- **v4.2.2 (`versionCode 11`, Room v5 değişmedi, `CONTENT_VERSION 6` değişmedi):**
  - Çalışma kartlarından quize geçerken yaşanan donma/takılma kökten giderildi:
    - `QuizGenerator` içinde `Regex` derlemeleri kaldırıldı (tek geçişli `meanings()`), 2.760 adayın tam sıralaması yerine tek geçişli Top-12 seçimi (`pickDistractors`) ve üst veri önbelleği eklendi.
    - `SessionViewModel` kartlar gösterilirken (`showCards`) çalışma quizini arka planda (`async(Dispatchers.Default)`) önceden hazırlıyor; **"Quize Başla"** düğmesine basıldığında beklemeden anında ilk soruya geçiliyor.
    - `SessionScreen` yükleniyor durumuna `"Hazırlanıyor…"` metni ve çift tıklama koruması eklendi.
    - 2.760 kelimelik havuzda 30 kelimelik (120 soruluk) çalışma quizini doğrulayan birim testi eklendi (`RulesTest.kt`).
- **v4.1 (`versionCode 8`, Room v4, `CONTENT_VERSION 5`):**
  - Sınav soru tekrarı düzeltmesi (oturum içi tur bazlı karıştırma, zorunlu tekrarda farklı soru türü, ardışık sınavlar için DataStore `recent_exam_words` döngüsü).
  - Tüm tekrar seçenekleri tek **"Tekrar"** butonunda ve **`ReviewHubScreen`** ekranında toplandı.
  - Ana ekran sadeleştirildi ve `ResponsiveBox` (`max 600dp`) ile `375dp` / `1440px` ekranlarda doğrulandı.
  - 7 sözcük türü (`tools/pos.py`, `data/pos_overrides.txt`) ve **"Türüne Göre Çalış"** (`WordTypeStudyScreen`, `QuizKind.TYPE_STUDY`) eklendi.
  - **Kelime Bul** ve **Kelime Ekle** butonları **Ayarlar → Kelime Yönetimi** bölümüne taşındı.
- **v4.2 (`versionCode 9`, Room v5, `CONTENT_VERSION 6`):**
  - 71 edat/bağlaç/geçiş kaydı için cümleye özgü **Kullanım durumu** ve **Tercih edilme gerekçesi** veri hattına eklendi (`data/prep_conj_usage.txt`, katı doğrulamalı `tools/usage.py`).
  - `WordCard.kt` içinde mevcut **"Dilbilgisi"** kutusuna dokunulmadan hemen altına ayrı **"Edat Kullanımı" / "Bağlaç Kullanımı"** kutusu eklendi.

## 4. Açık Konular ve Bilinen Notlar
1. **Gerçek cihazda günlük hatırlatma bildirimleri:** Pil tasarrufu / OEM kısıtlamaları, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM` ve yeniden başlatma sonrası alarm yenileme gerçek telefonda henüz tam doğrulanmadı.
2. **Gerçek cihazda çevrimdışı TTS:** Farklı telefon/TTS motorlarında "Dinle ve yaz" otomatik okuma ve hoparlör düğmesi takibi yapılmalı.
3. **Sözlük çapraz kontrolü:** `docs/RAPOR.md` içindeki 70 düzeltilmiş Türkçe karşılık henüz basılı bir sözlükle karşılaştırılmadı.

## 5. Bir Sonraki Oturumda Yapılacak İlk Adım
- [ ] `docs/ARCHITECTURE.md` ve `docs/HANDOFF.md` dosyalarını oku, `git status` kontrol et.
- [ ] `v4.7` (`versionCode 16`, Room v7, `CONTENT_VERSION 9`) APK'sını gerçek telefonda deneyip onay sonrası `git push origin main` yap.
- [ ] Gerekirse taranmış görüntü tabanlı 11 PDF için OCR taraması veya web (`cross-platform/`) tarafına v4.6–v4.7 özelliklerinin senkronizasyonunu planla.

---

## 6. Oturum Kapanış Şablonu (Kopyala / Güncelle)
```markdown
### Oturum Özeti (GG.AA.YYYY)
- **Sürüm değişimi:** vX.Y (versionCode N) -> vX.Z (versionCode N+1)
- **Veritabanı / İçerik:** Room vA -> vB (`MIGRATION_A_B`), `CONTENT_VERSION` C -> D
- **Değişen ana dosyalar:** ...
- **Test sonuçları:** Gradle (...), `test_merge.py` (...), `test_content.py` (...)
- **Sonraki ilk adım:** ...
```
