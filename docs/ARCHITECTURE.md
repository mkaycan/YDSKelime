# YDS Kelime — Mimari ve veri modeli (uygulama 4.8, Room v7)

## Katmanlar (MVVM)

```
Listeler/*.pdf (+ Drive YDS PDF'leri) ─► tools/extract_words.py ─► data/merged_words.json + merge_report.json
data/gen, data/gloss, data/pos_overrides.txt, data/prep_conj_usage.txt, data/synonyms.txt, data/yds_exam_bank.json, data/grammar_cards.json ─► tools/build_words.py (glosses, interlinear, grammar, pronounce, rank, pos, usage, synonyms, yds_exam, grammar_cards) ─► assets/words.json + assets/yds_exam.json + assets/grammar_cards.json

assets/words.json ─► WordImporter ─► ContentSync ─► Room (AppDatabase v7)
assets/yds_exam.json ─► YdsExamImporter (IO önbellekli) ─► Repository
assets/grammar_cards.json ─► GrammarImporter (IO önbellekli) ─► Repository
                                                       │
                      Repository (tek giriş noktası) ◄─┘
                               │
  domain/ (saf Kotlin, birim testli)
    Grouping       : verilen sırayı çalışma boyutunda (10/15/20/25/30) gruplara böler
    StudyRules     : günlük kilit, 3 çalışma kilidi, öğrenilmedi kuralı, yanlış cevap listesi, ardışık sınav döngüsü
    TypingRules    : yazma sınavı; kabul edilen yazımlar, ipucu maskesi, ipucu eşiği
    QuizGenerator  : 3 çoktan seçmeli tür + yazma türleri; tek geçişli Top-K çeldirici seçimi (eş anlamlılar hariç) ve tur bazlı karıştırma
    QuizRun        : quiz akışı; zorunlu tekrarda yanlışları farklı soru türüyle sona ekler
    YdsExam        : tamamen bağımsız 5 şıklı (A-E) çevrimdışı YDS deneme üretici (tekrarsız seçim, tükenme bildirimi, yeniden çözme)
    GrammarTopic   : 6 bölümlü çevrimdışı gramer kartı modeli (`GrammarEntry` tekil bağlaç/edat tanımları, kademeli orta/YDS örnekleri) + `GrammarMatcher` kelime-kartı eşleştirici
    WordKeys       : kelime eşleşmesi (küçük harf + kırpma), cümlede kelimeyi bulma
    WordSearch     : Kelime Bul araması ve süzgeçleri
    ReminderRules  : hatırlatma saatleri, bir sonraki tetik zamanı
                               │
  reminder/Reminders.kt : AlarmManager, bildirim, ReminderReceiver
                               │
  ui/ (Jetpack Compose + ViewModel)
    Home · Session(kart/quiz/sonuç) · ReviewHub · Review(3 sekme) · ExamsHub · YdsExam · YdsExamReview · Grammar(liste/detay) · WordTypeStudy · WordCard · GeneralReview
    TypingExam · AddWord · MyStudies · Find · ReminderQuestion · Stats · Settings       Speaker (çevrimdışı TextToSpeech)
    theme/ActionColors.kt : menü renklerinin tek kaynağı
    theme/Motion.kt       : 300 ms geçişler; cihazda animasyonlar kapalıysa hepsi anlıktır
```

Bağımlılık enjeksiyonu yok: `YdsApp.repository`, `YdsApp.settings` (DataStore) ve `YdsApp.reminders`. INTERNET izni yoktur. İzinler yalnızca
hatırlatma içindir: `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`. Görsel seçimi izin gerektirmeyen sistem fotoğraf seçicisiyle yapılır.

## Veri modeli (Room v7)

| Tablo | Alanlar (kalın: v2+ yeni) |
|---|---|
| `words` | id, word, turkish, pronunciation, exampleEn, exampleTr, answerForm, imageFile, emoji, needsReview, groupIndex, position, studied, inReviewList, timesCorrect, timesWrong, **exampleGlosses, grammarNote, isFavorite, isStuck, isUser**; v3: **frequencyRank**; v4: **partOfSpeech**; v5: **usageFunction, usageReason**; v7: **synonyms** |
| `app_state` (tek satır) | nextGroup, studiesSinceReview, pendingGroups, completedStudies, totalAnswered, totalCorrect, groupCount, **contentVersion, lastDailyReview, pendingUserWords** |
| `quiz_results` | id, kind, finishedAt, correct, wrong, wrongWordIds |
| **`user_studies`** | id, name, createdAt |
| **`user_study_words`** | studyId + wordId (anahtar), position, done |
| **`yds_exams`** (v6) | id, createdAt (indeks), sizeName, totalQuestions, correctCount, wrongCount, blankCount, scorePercent, sourceExamId |
| **`yds_exam_questions`** (v6) | examId + position (anahtar; indeks: examId, bankGroupId), itemId, bankGroupId, section, prompt, optionsJson, correctIndex, selectedIndex (`-1` = boş), explanation, passageTitle, passageText, wordId, askedAt |

* `inReviewList` = **Yanlış Cevap Tekrarları** (v1'deki "Tekrar Listesi"nin ta kendisi; ikinci liste yok).
* Kullanıcı kelimeleri `words` tablosundadır: `isUser = 1`, `id >= 1_000_000`, `groupIndex = -1`.
* `exampleGlosses`: cümledeki sırayla, satır başına `İngilizce parça=karşılık` (satır altı çeviri sütunları).
* `frequencyRank`: tahmini sıklık sırası (1 = en sık, kullanıcı kelimesinde 0). Yöntem: `docs/RAPOR.md`.
* `partOfSpeech`: sözcük türü kodu (`noun`, `verb`, `adj`, `adv`, `prep`, `conj`, `phrasal`; kullanıcı kelimesinde `""`). Üretim: `tools/pos.py` + `data/pos_overrides.txt`.
* `usageFunction`, `usageReason`: yalnızca edat, bağlaç ve örnek cümlesinde edat/bağlaç işleviyle kullanılan kelimeler için (72 kayıt) kullanım durumu ve tercih edilme gerekçesi. Üretim: `tools/usage.py` + `data/prep_conj_usage.txt`. Mevcut `grammarNote` alanına dokunulmaz; kart ekranında onun altında ayrı kutuda gösterilir.
* `synonyms`: virgülle ayrılmış İngilizce eş anlamlı listesi (2.704/2.886 kelime). Üretim: `tools/synonyms.py` + `data/synonyms.txt`. Hem çalışma kartının arka yüzünde hem de tam kelime kartında `"Eş Anlamlılar"` kutusu olarak gösterilir; `QuizGenerator` eş anlamlıları çeldirici listesinden çıkarır.

### Ayarlar (DataStore "ayarlar")

| Anahtar | Anlamı | Sıfırlamada |
|---|---|---|
| `theme` | LIGHT / DARK / SYSTEM | kalır |
| `translation_view` | INTERLINEAR / NORMAL (cümle çeviri görünümü) | kalır |
| `study_size` | bir çalışmadaki kelime sayısı (10) | 10 |
| `reminder_times` | "08:30,20:00", en fazla 3 | silinir |
| `reminders_on` | bildirimler açık mı | kapanır |
| `reminder_asked` | saat sorusu cevaplandı mı | yeniden sorulur |
| `recent_exam_words` | ardışık sınavlarda yakın zamanda sorulan kelime kimlikleri | silinir |
| `recent_yds_items` | ardışık YDS denemelerinde yakın zamanda sorulan banka öğesi/paragraf kimlikleri | silinir |

### Geçişler (v1 → v2 → v3 → v4 → v5 → v6 → v7)

`MIGRATION_1_2` yalnızca `ALTER TABLE … ADD COLUMN` ve `CREATE TABLE` çalıştırır; veri silinmez,
yıkıcı geçiş (destructive) kullanılmaz. Geçişten sonra `contentVersion` eski kaldığı için
`ContentSync` çalışır: ilerleme korunur, havuz kelimelerinin yazımı, karşılığı, `partOfSpeech`, `synonyms` ve (örnek cümle aynıysa) `usageFunction`/`usageReason` alanları `words.json`'dan güncellenir, öbür alanların yalnızca boşları dolar, yeni kelimeler eklenir ve
**yalnızca çalışılmamış** kelimeler `frequencyRank` sırasıyla `nextGroup`'tan itibaren çalışma boyutuna göre gruplanır.
Tamamlanmış grupların numaraları ve içerikleri değişmez. `MIGRATION_2_3` `frequencyRank`, `MIGRATION_3_4` `partOfSpeech`, `MIGRATION_4_5` `usageFunction`/`usageReason` sütunlarını; `MIGRATION_5_6` geçmiş YDS denemelerini saklayan `yds_exams` ve `yds_exam_questions` tablolarını (indeksleriyle); `MIGRATION_6_7` ise `words.synonyms` sütununu (`TEXT NOT NULL DEFAULT ''`) ekler.

## Kurallar

* **Çalışma boyutu:** Ayarlar'dan 10–30. Değişince `Repository.aligned` yalnızca çalışılmamış havuz kelimelerini yeniden gruplar.
  Süren çalışma başladığı kelimelerle biter: sonuç grup numarasına göre değil, oturumun kelimelerine (`studiedIds`) göre yazılır.
* **Kelime Bul ve Kelime Ekle:** Ayarlar ekranındaki "Kelime Yönetimi" bölümündedir. Kelime Bul'dan seçilenler "Benim Çalışmam" sayfası olur (`createUserStudy`) ve `USER_STUDY` oturumuyla çalışma boyutunda gruplar
  hâlinde çalışılır. Böyle çalışılan havuz kelimesi sıradaki gruplardan çıkar (`groupIndex = -1`), ikinci kez "yeni" gelmez.
* **Türüne Göre Çalış:** `WordTypeStudyScreen` 7 sözcük türünü (İsim, Fiil, Sıfat, Zarf, Edat, Bağlaç, Deyim / Kalıp) listeler; `TYPE_STUDY` oturumuyla seçilen türdeki çalışılmamış kelimeler `frequencyRank` sırasıyla çalışma boyutunda çalışılır, sıradaki normal gruplardan çıkarılır ve 3 çalışma kilidine sayılır.
* **Tekrar Merkezi:** Ana ekrandaki tek "Tekrar" düğmesi `ReviewHubScreen` ekranını açar; Genel Tekrar, Yanlış Cevap Tekrarları, Takılanlar, Favoriler ve aktifse günlük/zorunlu tekrar tek ekranda listelenir.
* **Sınavlar Merkezi, Bağımsız 5 Şıklı YDS Deneme Sınavı ve Geçmiş Arşivi:** Ana ekrandaki "Sınavlar" düğmesi `ExamsHubScreen` ekranını açar. Burada:
  1. **YDS Deneme Sınavı (`YdsExamScreen`):** En az 5 kelime çalışıldığında açılır; 5 bölümün tamamı (Boşluk Doldurma, Edat/Bağlaç, EN↔TR Çeviri, En Yakın Anlamlı Cümle, Paragraf Anlama) çalışma kartları ve quizlerdeki örnek cümlelerden **tamamen bağımsız** olan `data/yds_exam_bank.json` → `assets/yds_exam.json` (145 soru) havuzundan üretilir. Her yeni sınavda `yds_exam_questions` üzerindeki indeksli `GROUP BY bankGroupId` sorgusuyla daha önce çözülmemiş sorular öncelikli seçilir; yeni sorular tükendiğinde veya seçilen boyuta yetmediğinde kullanıcı açıkça bilgilendirilir ve en eski/en az çözülenlerden dengeli devam seçeneği sunulur. Boş bırakma (`selectedIndex = -1`) desteklenir; biten her sınav tek transaction içinde `yds_exams` ve `yds_exam_questions` tablolarına kaydedilir.
  2. **Geçmiş Deneme Sınavları (`YdsExamReviewScreen`):** Kayıtlı tüm denemeler tarih, soru sayısı, doğru/yanlış/boş ve puan `%` ile listelenir; kullanıcı eski bir sınavı açıp tüm soru/cevap/açıklamaları filtreleyerek inceleyebilir veya aynı sınavı şıkları karıştırılmış olarak yeniden çözebilir.
  3. **Cümle Tamamlama Sınavı (`QuizKind.SENTENCE_COMPLETION`):** Çalışılmış ve örnek cümlesi bulunan kelimelerden yalnızca boşluk doldurma (`FILL_BLANK`) soruları üretir (20 / 50 / tümü).
  4. **Yazma Sınavı** ve **Tamamlanan Çalışma Sınavları (`QuizKind.STUDY_RETAKE`):** Önceki çalışma sınavları yeni çalışma kilit ve grup sayaçlarını bozmadan tekrar çözülebilir.
* **Kelime Kartı, Eş Anlamlılar, Tıklanabilir "Gramer" Bağlantısı ve Cümle Çeviri Görünümü:** `WordCard.kt` içinde örnek cümle görünümü Ayarlar'dan (`SettingsStore.translationView` → `LocalTranslationView`) anlık seçilebilir: **İnterlineer** modda `"Satır Altı Bire Bir Dizilim (İnterlineer)"` başlığı altında `remember` önbellekli yuvarlatılmış iki satırlı kutucuklar (`FlowRow`, hedef kelime mavi vurgulu) ve akıcı çeviri; **Normal** modda ise hedef kelimesi vurgulu normal İngilizce örnek cümle ve hemen altında normal Türkçe çeviri gösterilir. Kelimenin eş anlamlıları varsa hem çalışma kartı arka yüzünde hem de tam kelime kartında düzenli `"Eş Anlamlılar"` `Surface` kutusu (`FlowRow` etiketleriyle) gösterilir. Cümle dilbilgisi kutusu **"Gramer"** başlığıyla tıklanabilir (`Surface(onClick)`): `GrammarMatcher.matchTopicId(word)` ile eşleşen ilgili gramer konusunun kartını doğrudan açar (`"Konu kartını aç →"`), kesin eşleşme yoksa genel Gramer listesine güvenli biçimde yönlendirir (`"Gramer listesine git →"`), yönlendirme kapalıysa nedenini açıkça yazar. Tüm Room/JSON/soru üretimi işlemleri `Dispatchers.IO` / `Dispatchers.Default` üzerinde yürür (`WordImporter.parseAsset` akış tabanlı `JsonReader` kullanır); çalışma kartları gösterilirken 30 soruluk çalışma quizi arka planda önceden hazırlanır.
* **Gramer Bölümü (`GrammarScreen.kt`, `assets/grammar_cards.json`):** Ana ekrandaki **"Gramer"** düğmesi (`ActionColor.GRAMMAR`) 12 ana başlık altına bölünmüş **42 bağımsız alt başlıklı YDS gramer kartını** yatay kaydırılabilir `LazyRow` ana başlık filtreleri ve `Dispatchers.Default` üzerinde çalışan anlık arama (konu, açıklama ve tekil bağlaç/edat adı dahil) ile listeler (`LazyColumn` + `key`). Her detay kartı zorunlu **6 bölüm sırasıyla** açılır:
  1. **Hafızada Kalıcı Özet**
  2. **Hızlı Formüller ve Kalıplar** (özetin hemen altında)
  3. **Detaylı Konu Anlatımı ve Önemli Vurgular** (+ Conjunctions ve Prepositions kartlarında **87 tekil bağlaç/edat tanımı** — 52 bağlaç, 35 edat/kalıp — her biri anlam/işlev, yapı ve özgün örnek cümleyle)
  4. **Orta Seviye Örnek Cümleler** (84 özgün örnek)
  5. **YDS Formatında Örnek Cümleler** (84 özgün YDS örneği)
  6. **Taktikler ve ÖSYM Tuzakları** (açık ve koyu temada yüksek kontrastlı amber/altın vurgulu kutu; tüm cümleler ve açıklamalar `words.json` ile sıfır çakışmalı özgün içeriktir).
* **Çalışma Sonrası 30 Soruluk Quiz ve Sınav Tekrarı Önleme:** N kart → **toplam 30 soru** (`QuizGenerator.STUDY_QUIZ_SIZE = 30`), yalnızca 3 soru türünden dengeli dağılımla (**10 TR→EN + 10 EN→TR + 10 Yazdırma**; cümle tamamlama soruları Sınavlar bölümüne taşınmıştır). Çalışılan kelime sayısı 30'un altındaysa mevcut kelimelerden farklı soru türleriyle 30 soru tamamlanır; aynı kelime art arda gelmez. Zorunlu tekrarda yanlış kelime farklı soru türüyle sona eklenir. Ardışık Genel Tekrar, Cümle Tamamlama Sınavı, Yazma Sınavı ve Günlük Hızlı Tekrar oturumlarında `recent_exam_words` ile havuz tüketilene kadar aynı kelimeler tekrarlanmaz.
* **Yazdırma ve 3 İpucu Kuralı:** Yazım tam doğru olmalı (büyük/küçük harf ve baş/son boşluk önemsiz). `TypingRules.MAX_HINTS = 3`: 1. ipucu kelimenin **ilk harfini**, 2. ve 3. ipucu açılmamış harflerden **rastgele** birer harf daha açar; kalan hak ekranda (`İpucu (x/3)`) gösterilir. 3 ipucu hakkı dolduktan sonra yeni ipucu istendiğinde soru otomatik olarak **yanlış** sayılır, doğru cevap ekranda gösterilir ve sonraki soruya geçiş açılır.
* **Öğrenilmedi:** Kelimenin sorularından biri yanlışsa → Yanlış Cevap Tekrarları.
* **Yanlış Cevap Tekrarları:** tekrar türü quizlerde (günlük, zorunlu, genel, liste, yazma sınavı) doğru
  bilinen kelime çıkar; hiç doğru bilinmeyen yanlış kelime girer.
* **Günlük hızlı tekrar:** Günün ilk açılışında çalışılmış kelime varsa, rastgele 10 (azsa hepsi) kelimelik
  çoktan seçmeli tekrar bitmeden yeni çalışma kilitlidir. İlk açılışta çalışılmış kelime yoksa o gün istenmez.
* **3 çalışma kilidi:** normal ve kullanıcı çalışmaları birlikte sayılır. Art arda 3 çalışmadan sonra
  bu çalışmaların gerçekte kapsadığı kelimeler için (sabit 30 değil) zorunlu tekrar gerekir.
* **Öncelik:** günlük hızlı tekrar → zorunlu tekrar → yeni çalışma.

* **Ses:** normal yazma sorusunda cevaptan önce kendiliğinden çalmaz, düğmeyle dinlenebilir. "Dinle ve yaz"da soru açılınca çalar, düğmeyle
  tekrarlanır. İki türde de cevaptan sonra doğru kelime okunur. Motor hata verir ya da susarsa sıradaki
  ses denenir, motor bir kez yeniden başlatılır; yine olmazsa nedeni (`SpeechProblem`) uyarıyla ve "Dinle ve yaz" kartında gösterilir.
* **Sıfırlama:** `Repository.resetProgress`. İlerleme, sonuçlar, listeler ve sayaçlar silinir; havuz sıklık sırasıyla
  yeniden gruplanır. Kullanıcı kelimeleri ve çalışma sayfaları yalnızca istenirse silinir. Tema seçimi korunur.
  `Reminders.reset` alarmları iptal eder ve saat sorusunu yeniden açar; soru ana ekrana dönünce gelir.
* **Hatırlatma:** alarm tek seferliktir; çalınca bildirim gösterilir ve ertesi gün kurulur. Yeniden başlatma, uygulama güncellemesi,
  saat/saat dilimi değişimi ve her uygulama açılışında `Reminders.sync` alarmları yeniden kurar. Kesin alarm izni yoksa
  `setAndAllowWhileIdle` kullanılır (gecikebilir) ve bu, ekranda yazar.

## Testler

`gradlew testDebugUnitTest` (cihaz gerekmez; Robolectric Android'i JVM'de taklit eder) ve `python tools/test_merge.py`, `python tools/test_content.py`.

* `MigrationTest`: `app/schemas/.../1.json`'dan kurulan gerçek v1 veritabanını açar, ilerlemenin korunduğunu denetler.
* `Migration2To3Test`: aynı denetim, `2.json`'dan kurulan v2 veritabanıyla.
* `Migration3To4Test`: aynı denetim, `3.json`'dan kurulan v3 veritabanıyla (`partOfSpeech` dolumu).
* `Migration4To5Test`: aynı denetim, `4.json`'dan kurulan v4 veritabanıyla (`usageFunction`/`usageReason` dolumu ve mevcut `grammarNote` korunması).
* `Migration5To6Test`: `5.json`'dan kurulan v5 veritabanından `MIGRATION_5_6` geçişini, ilerleme korunmasını, geçmiş YDS denemelerinin kaydını/okumasını/yeniden çözümünü ve `yds_exam.json` ile `words.json` arasında sıfır cümle çakışmasını doğrular.
* `Migration6To7Test`: `6.json`'dan kurulan v6 veritabanından `MIGRATION_6_7` geçişini, ilerleme korunmasını, `CONTENT_VERSION 10` ile `synonyms` dolumunu ve 126 yeni Drive kelimesinin eklenmesini, 42 alt başlıklı `grammarTopics()` (6 bölüm + 87 tekil bağlaç/edat tanımı), tüm 2.886 havuz kelimesinde `GrammarMatcher` geçerliliğini ve `QuizGenerator`'ın eş anlamlıları çeldirici olarak seçmemesini doğrular.
* `GrammarMatcherTest`: 12 ana gramer kategorisinden notların doğru kart kimliğine eşlenmesini, edat/bağlaç sözcük türü yedeğini ve eşleşmeyen/boş notlarda güvenli `null` dönüşünü doğrular.
* `YdsExamTest`: 5 bağımsız bölümde 5 şıklı üretim, her seferinde tekrarsız yeni soru seçimi, tükenme bildirimi, en eski/en az çözülenlerden dengeli devam, yeniden çözme ve boş bırakma hesaplamaları.
* `ResetTest`: sıfırlamada neyin silinip neyin kaldığı; tema seçiminin kalıcılığı.
* `StudySizeTest`: boyut değişimi, değişken boyda kilit, Kelime Bul seçimiyle çalışma, tamamlanan çalışma sınavı tekrarı (`STUDY_RETAKE`).
* `YdsExamTest`: 5 şıklı (A-E) YDS deneme sınavı üretimi (5 bölümün tamamı, 5 benzersiz şık, ardışık deneme tekrarsızlığı, 5 kelime eşiği).
* `RemindersTest`: alarm kurma/iptal, alıcılar, izin yokken davranış (gerçek `YdsApp` ve manifest ile).
* `ScreensTest`: ana akışları ekranda dolaşır, görüntüleri `app/build/screens` klasörüne yazar.
* Room akışları ekranlarda `Dispatchers.Main.immediate` ile toplanır; aksi hâlde testte güncelleme kaçabiliyor.
* Robolectric'te pencere (Dialog) içindeki metin alanı testi kilitliyor; bu yüzden "SIFIRLA" yazma adımı ekranın içindedir.
