# YDS Kelime — Oturum Devir Teslim Belgesi (HANDOFF)

> Her oturum sonunda (veya `git push` öncesinde) bu şablondaki alanlar güncel durumla yenilenir.

## 1. Güncel Sürüm ve Ortam Özeti
- **Son güncelleme:** 28.12.2026
- **Uygulama sürümü:** `5.0` (`versionCode 19`)
- **Room veritabanı sürümü:** `8` (`app/schemas/com.ydskelime.app.data.AppDatabase/8.json` — `MIGRATION_1_2` … `MIGRATION_7_8`; geriye dönük kilit oluşturmayan `lastMandatoryExamMilestone`, zengin sınav çözüm sütunları, `grammar_progress` ve `grammar_quiz_results` tabloları)
- **İçerik sürümü (`WordImporter.CONTENT_VERSION`):** `11` (`assets/words.json` + 175 soruluk `assets/yds_exam.json` + 42 alt başlıklı `assets/grammar_cards.json` + 60 soruluk `assets/grammar_quizzes.json`)
- **Kelime havuzu:** 2.886 kelime (numaralı çoklu Türkçe anlamların tamamı temiz `xxx, yyy` virgüllü biçimde; `needs_review: 0`; 72 edat/bağlaç kullanım ve tercih gerekçesi; 2.704 kelimede tıklanabilir eş anlamlı) + 175 soruluk 6 bölümlü bağımsız 5 şıklı YDS bankası (6 özgün 5 boşluklu Cloze Test paragrafı dahil) + 42 çift yüzlü Gramer kartı + 60 soruluk 5 şıklı Gramer konu quizi
- **Web / Cross-Platform (`cross-platform/`):** Android v4.8 düzeyi senkron ve `https://yds-kelime-sepia.vercel.app/` yayında; v5.0 özellikleri Android'de tamamlandı (web senkronu sonraki oturumda planlanabilir).
- **Git / GitHub durumu:** `https://github.com/mkaycan/YDSKelime` (`main` dalı; v5.0 değişiklikleri yerel commit'lerde, `git push` onay bekliyor)
- **Son debug APK:** `D:\Mustafa Kemal AYCAN\YDSKelime\app\build\outputs\apk\debug\app-debug.apk`
- **İmza anahtarı:** yerel `~/.android/debug.keystore`

## 2. Doğrulama ve Test Durumu
- **`.\gradlew.bat testDebugUnitTest lintDebug assembleDebug`:** Geçti (**146/146** Android birim/geçiş/UI testi, `lintDebug` temiz)
- **`python tools/test_merge.py`:** Geçti (**2/2**)
- **`python tools/test_content.py`:** Geçti (**19/19** — numaralı Türkçe anlam yokluğu, 6 Cloze Test paragrafı, 175 soruda zengin `sentence_tr`/`tips`/`grammar_topic_ids` ve 60 soruluk 12 kategori gramer quizi dahil)
- **Görsel doğrulama:** Yeni bilimsel açık/koyu tema, çift yüzlü gramer kartı ön/arka yüz, 5 şıklı gramer quizi, zengin YDS inceleme ekranı ve tıklanabilir eş anlamlı ekran görüntüleri (`04_ana_acik.png`, `14_ana_koyu.png`, `48_gramer_detay_acik.png`, `53_gramer_arka_ornekler.png`, `54_gramer_quiz.png`, `45_yds_inceleme.png`, `55_es_anlamli_tikla.png`) doğrulandı.
- **Gerçek cihaz / emülatör doğrulaması:** v5.0 (`versionCode 19`) henüz emülatörde / gerçek telefonda elle denenmedi; gerçek telefonda hatırlatma bildirimi ve çevrimdışı TTS takibi sürüyor.

## 3. Son Oturumda Yapılan Değişiklikler
- **v5.0 (`versionCode 19`, Room v7 → v8 `MIGRATION_7_8`, `CONTENT_VERSION 11`):**
  - **Zengin YDS Deneme İncelemesi, Cloze Test, 20/40/80 Boyutlar ve 7/14/28 Zorunlu Döngü (`data/yds_exam_bank.json`, `tools/yds_exam.py`, `YdsExam.kt`, `StudyRules.kt`, `YdsExamScreen.kt`, `YdsExamReviewScreen.kt`, `ExamsHubScreen.kt`, `HomeScreen.kt`, `SessionScreen.kt`):**
    - 145 mevcut sorunun tamamı `sentence_tr`, bölüme özel `tips` ve `grammar_topic_ids` ile zenginleştirildi; ayrıca **6 özgün 5 boşluklu Cloze Test paragrafı** (+30 soru = toplam 175 bağımsız YDS sorusu) eklendi.
    - 3 kesin sınav boyutu tanımlandı: **Mini Deneme (20 soru; 1 Cloze × 3 boşluk)**, **Orta Deneme (40 soru; 1 Cloze × 4 boşluk)**, **Tam Deneme (80 soru; 2 Cloze × 5 boşluk)**.
    - **7/14/28 zorunlu çalışma döngüsü** (`StudyGate.MANDATORY_EXAM`) eklendi: her 7 çalışmada Mini (20), 14'te Orta (40), 28'de Tam (80) zorunlu olur; kalan çalışma sayısı ana ekranda görünür; `MIGRATION_7_8` mevcut kullanıcılara geriye dönük kilit oluşturmaz (`(completedStudies / 7) * 7`).
    - Çözüm incelemesine **Tam Türkçe Çeviri**, **Püf Noktaları / Paragraf Anahtar İpuçları**, tıklanabilir **`Kelime: ... →`** ve **`Gramer: ... →`** kart bağlantıları eklendi.
  - **İlerlemeli Çift Yüzlü (Flip) Gramer Kartları ve 5 Şıklı Ana Başlık Quizleri (`data/grammar_quizzes.json`, `tools/grammar_quizzes.py`, `GrammarQuiz.kt`, `GrammarQuizImporter.kt`, `GrammarScreen.kt`, `GrammarQuizScreen.kt`, Room `grammar_progress` & `grammar_quiz_results`):**
    - 42 gramer kartı ön yüz (özet, formüller, anlatım + 87 tekil bağlaç/edat, Taktikler & ÖSYM Tuzakları) ve arka yüz (orta seviye + YDS örnek cümleleri) olarak çift yüzlü (Flip) yapıya geçirildi; hiçbir kart kilitlenmeden serbest tekrar hakkı korundu.
    - 12 ana başlık için **60 özgün 5 şıklı YDS gramer quiz sorusu** eklendi; bir ana başlığın tüm kartları tamamlanınca konu quizi açılır (kilitliyken kalan kart sayısı ve nedeni açıkça yazar).
  - **Virgüllü Çoklu Anlamlar (`tools/build_words.py`, `Models.kt`, `Entities.kt`):** Tüm 2.886 kelimede `1- xxx 2- yyy` / `1) xxx 2) yyy` biçimi temiz `xxx, yyy` formatına dönüştürüldü (`159` kayıt temizlendi + çalışma zamanı koruması).
  - **Tıklanabilir Eş Anlamlı Yönlendirmesi (`Repository.kt`, `WordCard.kt`, `SessionScreen.kt`, `AppNav.kt`):** IO önbellekli `wordIdIndex()` ile veritabanında kartı bulunan eş anlamlılar altı çizili tıklanabilir etiket (`kelime →`) hâline getirildi; bulunmayanlar sade ve güvenli kaldı.
  - **Bilimsel Ezberleme Teması (`Theme.kt`, `ActionColors.kt`, `Common.kt`):** Bilişsel yük azaltma, dual coding ve göz yorgunluğu araştırmasına göre sıcak kağıt açık yüzey (`#F7F5EF`), düşük parlaklıklı derin slate koyu yüzey (`#12151B`), odak indigo vurgu, adaçayı ikincil, amber taktik kutuları ve >= 4,5:1 WCAG AA kontrastlı tüm menü renkleri uygulandı.
  - **Testler:** `Migration7To8Test`, `MandatoryExamCycleTest`, `TurkishMeaningFormatTest`, `GrammarQuizGeneratorTest` eklendi; `YdsExamTest`, `Migration5To6Test` ve `ScreensTest` v5.0 akışlarına göre güncellendi (146/146 Android testi + 21/21 Python testi geçti).
- **v4.8 (`versionCode 18`, Room v7 değişmedi, `CONTENT_VERSION 10`):**
  - **42 Gramer Kartının Tamamen Özgün İçerik ve 6 Bölümlü Sıra ile Yenilenmesi (`data/grammar_cards.json`, `tools/grammar_cards.py`, `tools/build_words.py`, `tools/test_content.py`, `GrammarTopic.kt`, `GrammarImporter.kt`, `GrammarScreen.kt`):**
    - Tüm 42 gramer kartındaki örnek cümleler sıfırdan özgün olarak yazıldı ve `words.json` ile sıfır çakışma denetimi (`tools/grammar_cards.py`, `tools/test_content.py`) eklendi: **84 Orta Seviye Örnek Cümle** + **84 YDS Formatında Örnek Cümle** (toplam 168 kademeli özgün örnek).
    - Her karta genişletilmiş konu anlatımı ve **Önemli Vurgular** eklendi; detay ekranı zorunlu 6 bölüm sırasına geçirildi: (1) `Hafızada Kalıcı Özet`, (2) `Hızlı Formüller ve Kalıplar` (özetin hemen altında), (3) `Detaylı Konu Anlatımı ve Önemli Vurgular`, (4) `Orta Seviye Örnek Cümleler`, (5) `YDS Formatında Örnek Cümleler`, (6) `Taktikler ve ÖSYM Tuzakları` (başlık **ÖSYM** olarak düzeltildi, 86 taktik + 84 tuzak doğal ve özgün Türkçeyle yeniden yazıldı).
    - Bağlaç ve Edat kartlarına toplam **87 tekil tanım** eklendi (**52 bağlaç** + **35 edat/kalıp**); her biri anlam/işlev, yapı (`+ tam cümle`, `+ isim/V-ing` vb.) ve sesli okunabilen özgün örnek cümleyle ayrı kartlarda sunulur.
  - **Kelime Kartlarında "Dilbilgisi" → Tıklanabilir "Gramer" ve Konu Kartına Yönlendirme (`WordCard.kt`, `SessionScreen.kt`, `AppNav.kt`, `GrammarTopic.kt`):**
    - Hem çalışma kartında (`FlipWordCard`) hem tam kelime kartında (`WordCardScreen`) **"Dilbilgisi"** etiketi **"Gramer"** olarak değiştirildi ve tıklanabilir `Surface` hâline getirildi (`"Konu kartını aç →"`).
    - Saf Kotlin `GrammarMatcher.matchTopicId(word)` ilgili gramer kartı kimliğini çözerek doğrudan o gramer konusunun detay kartını açar; eşleşme yoksa genel Gramer listesine güvenli yönlenir (`"Gramer listesine git →"`), callback verilmemişse pasif nedeni ekranda açıkça yazar.
  - **Testler:** `GrammarMatcherTest` (3 birim testi), `Migration6To7Test` (42 gramer kartı + 87 tekil bağlaç/edat tanımı + 2.886 havuz kelimesinde 0 kırık gramer linki testi) ve `ScreensTest` (6 bölüm sırası, tekil bağlaç tanımı, `FlipWordCard` + `WordCardScreen` üzerinden `"Gramer"` tıklama/geri dönüş ve pasif durum testi) eklendi.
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
- [ ] v5.0 (`versionCode 19`) debug APK'yı emülatörde/gerçek telefonda test et; kullanıcı onayıyla `git push origin main` yap.
- [ ] Gerekirse v5.0 özelliklerini (Cloze Test, 20/40/80 boyut + 7/14/28 döngü, çift yüzlü gramer + 5 şıklı quiz, tıklanabilir eş anlamlı, bilimsel tema) `cross-platform/` web/Expo tarafına da senkronize et.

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
