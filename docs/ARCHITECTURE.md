# YDS Mind — Mimari ve veri modeli (uygulama 6.0, Room v9)

## Katmanlar (MVVM)

```
Listeler/*.pdf (+ Drive YDS PDF'leri) ─► tools/extract_words.py ─► data/merged_words.json + merge_report.json
data/gen, data/gloss, data/pos_overrides.txt, data/prep_conj_usage.txt, data/synonyms.txt, data/yds_exam_bank.json, data/grammar_cards.json, data/grammar_quizzes.json ─► tools/build_words.py (glosses, interlinear, grammar, pronounce, rank, pos, usage, synonyms, yds_exam, grammar_cards, grammar_quizzes) ─► assets/words.json + assets/yds_exam.json + assets/grammar_cards.json + assets/grammar_quizzes.json

assets/words.json ─► WordImporter ─► ContentSync ─► Room (AppDatabase v9)
assets/yds_exam.json ─► YdsExamImporter (IO önbellekli) ─► Repository ◄─► CloudSyncManager (isteğe bağlı Supabase Auth + Sync)
assets/grammar_cards.json ─► GrammarImporter (IO önbellekli) ─► Repository
assets/grammar_quizzes.json ─► GrammarQuizImporter (IO önbellekli) ─► Repository
                                                       │
                      Repository (tek giriş noktası) ◄─┘
                               │
  domain/ (saf Kotlin, birim testli)
    Grouping       : verilen sırayı çalışma boyutunda (10/15/20/25/30) gruplara böler
    StudyRules     : günlük kilit, 3 çalışma kilidi, 7/14/28 zorunlu YDS deneme döngüsü (20/40/80), öğrenilmedi kuralı, yanlış cevap listesi, ardışık sınav döngüsü
    TypingRules    : satır içi (inline) yazma sınavı; harf/ayraç yuvası hizalama (`buildInlineSlots`), kabul edilen yazımlar, 3 haklı ipucu kuralı
    QuizGenerator  : 3 çoktan seçmeli tür + yazma türleri; tek geçişli Top-K çeldirici seçimi (eş anlamlılar hariç) ve tur bazlı karıştırma
    QuizRun        : quiz akışı; zorunlu tekrarda yanlışları farklı soru türüyle sona ekler
    YdsExam        : tamamen bağımsız 5 şıklı (A-E) çevrimdışı YDS deneme üretici (6 bölüm: Cloze Test dahil, 20/40/80 soru, zengin çözüm alanları, tekrarsız seçim, tükenme bildirimi, yeniden çözme)
    GrammarTopic   : akıcı çevrimdışı gramer konu anlatım modeli (`SentenceSegment` yapılandırılmış öge etiketleri, `GrammarEntry` tekil bağlaç/edat tanımları, kademeli orta/YDS örnekleri) + `GrammarMatcher` kelime-kartı eşleştirici
    GrammarQuiz    : 42 gramer konusu için yalnızca o konuya özel 4 boşluklu kolay paragraf + tekil sorulardan oluşan konu sınavı (`generateForTopic`) ve 12 ana başlık genel sınavı (`generateForCategory`) üretici (`GrammarQuizGenerator`: 322 özgün 5 şıklı soru)
    StatsChart     : mevcut Room zaman damgalarından günlük (7 gün) ve haftalık (6 hafta) kelime/gramer hacmi ile başarı eğilimi hesaplayıcı (`StatsChartCalculator`)
    DashboardMetrics: hedef sınav geri sayımı (`DEFAULT_TARGET_EXAMS`), günlük seri & 5 özgün rozet (`İlk Adım`, `Kararlı`, `Haftalık`, `İstikrarlı`, `YDS Ustası`), günlük 3 hedef görev, deterministik Günün Kelimesi ve zaman filtreli performans özeti (`StatsTimeRange`: Bugün / 7G / 30G / Tümü)
    YdsExamDraft   : yarım kalan 20/40/80 YDS deneme sınavının DataStore/localStorage JSON taslağı (kaldığın yerden devam et)
    Models         : `TurkishMeaning.format` (numaralı çoklu anlamları `xxx, yyy` biçimine temizler) ve `QuizKind.displayTitle` / `displayLabel` (uygulama içi ve İstatistik son oturum adlarının tek kaynağı)
    WordKeys       : kelime eşleşmesi (küçük harf + kırpma), cümlede kelimeyi bulma
    WordSearch     : Kelime Bul araması ve süzgeçleri
    ReminderRules  : hatırlatma saatleri, bir sonraki tetik zamanı
    SyncMerger     : Android (Room v9) ve Web (IndexedDB) için ortak ilk-giriş birleştirme ve LWW çakışma çözücü
    GuestQuota     : Zorunlu giriş kapısı oturum durumları (`UNAUTHENTICATED`/`GUEST`/`AUTHENTICATED`) ve kalıcı 5 kategori misafir kotası (3 kelime, 3 gramer, 1×20 Mini deneme, 1 cümle tamamlama, 1 yazma/dinleme)
                               │
  reminder/Reminders.kt : AlarmManager, bildirim, ReminderReceiver
                               │
  ui/ (Jetpack Compose + ViewModel)
    MainTabs (5 sekmeli alt gezinme: Ana Sayfa · Kelimeler · Gramer · Sınavlar · Profil — yalnız 5 kök ekranda görünür)
    Home (Odak Hero Kartı, hedef sınav geri sayım/puan, seri çizelgesi, Bugünkü Görevler | Günün Kelimesi, 2×2 Kelime İstatistikleri, Kelimelerim) · WordsHub (acil tekrar, Kaldığın Yer, Kelimelerim, Türüne Göre, Benim Çalışmam, Genel Tekrar, Kelime Bul, Kelime Ekle) · ProfileHub (zaman filtreli istatistik, hızlı Karanlık Mod, bulut durumu, Kelimelerim, grafik, son oturumlar)
    Session(kart/quiz/sonuç) · ReviewHub · Review(3 sekme) · ExamsHub (yarım kalan deneme devam kartı dahil) · YdsExam (otomatik taslak kayıt/devam) · YdsExamReview · Grammar(akıcı liste + Kaldığın Yerden Devam Et) · GrammarQuiz(5 şıklı) · WordTypeStudy · WordCard · GeneralReview
    TypingExam · AddWord · MyStudies · Find · ReminderQuestion · Stats · Settings · Auth       Speaker (çevrimdışı TextToSpeech)
    theme/Theme.kt        : bilimsel ezberleme ilkelerine göre sıcak parşömen açık (#EFECE2) / derin gece arduvazı koyu (#0F141D) yüzey, tonlu TopBar, odak indigosu, adaçayı ikincil, amber taktik ve `LocalExtendedColors` (ui/theme dışında 0 sabit renk)
    theme/ActionColors.kt : menü renklerinin tek kaynağı (iki temada tüm düğmelerde >= 4,5:1 WCAG AA kontrastı)
    theme/Motion.kt       : 300 ms geçişler; cihazda animasyonlar kapalıysa hepsi anlıktır
```

Bağımlılık enjeksiyonu yok: `YdsApp.repository`, `YdsApp.settings` (DataStore), `YdsApp.reminders` ve `YdsApp.cloudSync` (isteğe bağlı Supabase senkronizasyonu).
Uygulama **çevrimdışı öncelikli (offline-first)** çalışır; kullanıcı giriş yapmadan (misafir modunda) veya internet olmadan tüm özellikleri %100 kullanabilir.
v5.2 ile birlikte yalnızca isteğe bağlı bulut kimlik doğrulama ve ilerleme senkronizasyonu için `INTERNET` ve `ACCESS_NETWORK_STATE` izinleri eklenmiştir.
Diğer izinler hatırlatma içindir: `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`. Görsel seçimi izin gerektirmeyen sistem fotoğraf seçicisiyle yapılır.

## Veri modeli (Room v9)

| Tablo | Alanlar (kalın: v2+ yeni) |
|---|---|
| `words` | id, word, turkish, pronunciation, exampleEn, exampleTr, answerForm, imageFile, emoji, needsReview, groupIndex, position, studied, inReviewList, timesCorrect, timesWrong, **exampleGlosses, grammarNote, isFavorite, isStuck, isUser**; v3: **frequencyRank**; v4: **partOfSpeech**; v5: **usageFunction, usageReason**; v7: **synonyms**; v9: **updatedAt, syncDirty** |
| `app_state` (tek satır) | nextGroup, studiesSinceReview, pendingGroups, completedStudies, totalAnswered, totalCorrect, groupCount, **contentVersion, lastDailyReview, pendingUserWords**; v8: **lastMandatoryExamMilestone**; v9: **updatedAt** |
| `quiz_results` | id, kind, finishedAt, correct, wrong, wrongWordIds; v9: **clientId (indeks), syncDirty** |
| **`user_studies`** | id, name, createdAt |
| **`user_study_words`** | studyId + wordId (anahtar), position, done |
| **`yds_exams`** (v6/v9) | id, createdAt (indeks), sizeName, totalQuestions, correctCount, wrongCount, blankCount, scorePercent, sourceExamId; v9: **clientId (indeks), syncDirty** |
| **`yds_exam_questions`** (v6/v8) | examId + position (anahtar; indeks: examId, bankGroupId), itemId, bankGroupId, section, prompt, optionsJson, correctIndex, selectedIndex (`-1` = boş), explanation, passageTitle, passageText, wordId, askedAt; v8: **sentenceTr, tips, grammarTopicIdsCsv, wordIdsCsv** |
| **`grammar_progress`** (v8/v9) | topicId (anahtar), category (indeks), completed, completedAt, reviewCount; v9: **updatedAt, syncDirty** |
| **`grammar_quiz_results`** (v8/v9) | id, category (indeks), finishedAt, totalQuestions, correctCount, scorePercent; v9: **clientId (indeks), syncDirty** |

* `inReviewList` = **Yanlış Cevap Tekrarları** (v1'deki "Tekrar Listesi"nin ta kendisi; ikinci liste yok).
* Kullanıcı kelimeleri `words` tablosundadır: `isUser = 1`, `id >= 1_000_000`, `groupIndex = -1`.
* `exampleGlosses`: cümledeki sırayla, satır başına `İngilizce parça=karşılık` (satır altı çeviri sütunları).
* `frequencyRank`: 4 katmanlı YDS öncelik sırası (1 = en yüksek YDS çıkma olasılığı, kullanıcı kelimesinde 0). Üretim: `tools/rank.py` (çoklu PDF çekirdeği → YDS akademik öncelik/yeni eş anlamlılar → yüksek bağlantılı akademik türler → günlük somut isimler; `CONTENT_VERSION 12` senkronu yalnız çalışılmamış kelimeleri yeniden gruplar).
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
| `target_exam_id` | hedef sınav kimliği (`yds_2027_1` vb., geri sayım) | kalır |
| `target_score` | hedef YDS puanı (60–95, varsayılan 85) | kalır |
| `yds_exam_draft` | yarım kalan YDS deneme sınavı JSON taslağı (`YdsExamDraft`) | silinir |

### Geçişler (v1 → v2 → v3 → v4 → v5 → v6 → v7 → v8 → v9)

`MIGRATION_1_2` yalnızca `ALTER TABLE … ADD COLUMN` ve `CREATE TABLE` çalıştırır; veri silinmez,
yıkıcı geçiş (destructive) kullanılmaz. Geçişten sonra `contentVersion` eski kaldığı için
`ContentSync` çalışır: ilerleme korunur, havuz kelimelerinin yazımı, karşılığı (`xxx, yyy` virgüllü biçimde), `partOfSpeech`, `synonyms` ve (örnek cümle aynıysa) `usageFunction`/`usageReason` alanları `words.json`'dan güncellenir, öbür alanların yalnızca boşları dolar, yeni kelimeler eklenir ve
**yalnızca çalışılmamış** kelimeler `frequencyRank` sırasıyla `nextGroup`'tan itibaren çalışma boyutuna göre gruplanır.
Tamamlanmış grupların numaraları ve içerikleri değişmez. `MIGRATION_2_3` `frequencyRank`, `MIGRATION_3_4` `partOfSpeech`, `MIGRATION_4_5` `usageFunction`/`usageReason` sütunlarını; `MIGRATION_5_6` geçmiş YDS denemelerini saklayan `yds_exams` ve `yds_exam_questions` tablolarını (indeksleriyle); `MIGRATION_6_7` `words.synonyms` sütununu; `MIGRATION_7_8` ise `app_state.lastMandatoryExamMilestone` (mevcut kullanıcılara geriye dönük kilit oluşturmamak için `(completedStudies / 7) * 7` olarak başlatılır), `yds_exam_questions` zengin çözüm sütunlarını (`sentenceTr`, `tips`, `grammarTopicIdsCsv`, `wordIdsCsv`) ve `grammar_progress` / `grammar_quiz_results` tablolarını (indeksleriyle); `MIGRATION_8_9` ise isteğe bağlı bulut senkronizasyonu için `updatedAt`, `syncDirty` ve geriye dönük doldurulmuş `clientId` sütunlarını (indeksleriyle) ekler.

### Zorunlu Giriş Kapısı, "Google ile Devam Et" ve Kısıtlı Misafir Modu (v5.3)
* **Zorunlu Giriş Kapısı (`AppNav.kt` / `App.tsx`):** Geçerli oturum veya seçilmiş misafir oturumu yoksa uygulama doğrudan **Giriş Ekranı**nda açılır; ana ekran ve alt rotalar (Web'de `/words`, `/grammar`, `/exams`, `/settings` vb. Route Guard ile) engellenir.
* **"Google ile Devam Et":** Android'de modern **Credential Manager** (`androidx.credentials` + `googleid` → `GoogleSignInHelper.kt` → Supabase `grant_type=id_token`), Web'de Supabase `signInWithOAuth({ provider: 'google' })` kullanılır. İptal, ağ yokluğu ve yapılandırma eksikliği durumlarında çökmeden Türkçe uyarı verilir.
* **Kalıcı Misafir Kotaları (`GuestQuota.kt` / `guestQuota.ts`):** 3 kelime çalışması, 3 gramer çalışması, 1 × 20 soruluk Mini deneme (40 ve 80 kilitli), 1 cümle tamamlama, 1 yazma/dinleme sınavı. Sayaçlar yeniden başlatma veya yenilemeyle sıfırlanmaz.
* **Misafir Ayarlar Kısıtı:** Yalnızca **Kelime Bul** aktiftir; Kelime Ekle, kelime sayısı, tema, çeviri görünümü, hatırlatmalar, senkronizasyon, yedekleme ve sıfırlama kilitlidir ve her birinde nedeni yazar.
* **İlk Giriş Aktarımı:** Misafir kullanıcı aynı cihazda Google veya E-posta/Şifre ile giriş yaptığında tüm kısıtlar kalkar ve yerel ilerlemesi silinmeden `SyncMerger` ile bulut hesabına aktarılır.
* Kurulum ve Google SHA-1 / OAuth / Supabase RLS detayları: [`docs/SYNC_SETUP.md`](SYNC_SETUP.md).
* Tüm yerel yazmalar önce Room/DataStore'a (Web'de IndexedDB/localStorage) kaydedilir; `CloudSyncManager` oturum ve ağ varsa `Dispatchers.IO` üzerinde 1,5 sn gecikmeli (debounce) çift yönlü birleştirme yapar.
* Çakışma çözümü (`SyncMerger`): `studied` ve `grammar.completed` → **OR**, sayaçlar (`timesCorrect`, `timesWrong`, `completedStudies`, `lastMandatoryExamMilestone`) → **max**, bayrak/tercihler (`isFavorite`, `inReviewList`, `isStuck`, `theme`, `translationView`, `studySize`, `reminders`) → **`updatedAt` Last-Write-Wins**, geçmiş sınav/quiz kayıtları → **`clientId` tekrarsız birleşim**.
* Gizlilik: `SUPABASE_URL` ve `SUPABASE_ANON_KEY` yalnızca Git dışındaki `local.properties` / `.env` üzerinden okunur.

## Kurallar

* **Çalışma boyutu:** Ayarlar'dan 10–30. Değişince `Repository.aligned` yalnızca çalışılmamış havuz kelimelerini yeniden gruplar.
  Süren çalışma başladığı kelimelerle biter: sonuç grup numarasına göre değil, oturumun kelimelerine (`studiedIds`) göre yazılır.
* **Kelime Bul, Kelime Ekle ve Benim Çalışmam (Yeniden Adlandırma & Limit):** Ayarlar ekranındaki "Kelime Yönetimi" bölümündedir. Kelime Bul'dan veya Benim Çalışmam ekranından seçilen kelimelerle oluşturulan çalışmalarda **Ayarlar'daki çalışma başına kelime sayısı (`studySize`)** üst sınır olarak uygulanır (sınır dolunca *"Ayarlarda belirlenen kelime sınırına (X) ulaştınız. Sınırı Ayarlar'dan değiştirebilirsiniz."* uyarısı verilir; mevcut eski listeler korunur). `MyStudiesScreen` üzerinden her çalışma kalem/düzenle simgesiyle yeniden adlandırılabilir (`Repository.renameUserStudy`). Ayrıca **"Türüne Göre Çalış"** ekranındaki kelime kartlarından ve **Deneme Sınavı Çözüm İncelemesi**ndeki kelime etiketlerinin hemen yanından tek tıkla **"Benim Çalışmama Ekle / Çalışma Listesine Ekle"** (`Repository.addWordToMyStudy`) yapılabilir. Böyle çalışılan havuz kelimesi sıradaki gruplardan çıkar (`groupIndex = -1`), ikinci kez "yeni" gelmez.
* **Cümle Tamamlama Sınavı (`QuizKind.SENTENCE_COMPLETION`):** Soru çözme aşamasında sorunun altında Türkçe çeviri **gösterilmez**; çeviri yalnızca cevap sonrası geri bildirimde görünür.
* **Marka Adı & Logo (`YDS Mind`):** Uygulama adı (`strings.xml`, başlıklar, giriş ekranı, bildirimler) ve Web PWA (`index.html`, `manifest.webmanifest`, navbar/sidebar) **YDS Mind** olarak güncellendi. `YDS Logo/` kaynaklarından üretilen kare logo launcher adaptive icon + Web favicon/PWA ikonlarında; yatay logo ise giriş ekranı, APK ana üst çubuk (`BrandTopBar`) ve Web sol menü / mobil üst çubukta `#0E1424` koyu lacivert marka rozeti içinde en-boy oranı korunarak kullanılır.
* **Türüne Göre Çalış:** `WordTypeStudyScreen` 7 sözcük türünü (İsim, Fiil, Sıfat, Zarf, Edat, Bağlaç, Deyim / Kalıp) listeler; `TYPE_STUDY` oturumuyla seçilen türdeki çalışılmamış kelimeler `frequencyRank` sırasıyla çalışma boyutunda çalışılır, sıradaki normal gruplardan çıkarılır ve 3 çalışma kilidine sayılır.
* **Tekrar Merkezi:** Ana ekrandaki tek "Tekrar" düğmesi `ReviewHubScreen` ekranını açar; Genel Tekrar, Yanlış Cevap Tekrarları, Takılanlar, Favoriler ve aktifse günlük/zorunlu tekrar tek ekranda listelenir.
* **Sınavlar Merkezi, Bağımsız 5 Şıklı YDS Deneme Sınavı, Cloze Test ve 7/14/28 Zorunlu Döngü:** Ana ekrandaki "Sınavlar" düğmesi `ExamsHubScreen` ekranını açar. Burada:
  1. **YDS Deneme Sınavı (`YdsExamScreen`):** En az 5 kelime çalışıldığında açılır; sınav başlamadan hemen önce **`YdsUi.PreviewUi` ("Sınav Önizleme")** ekranında seçilen boyutun (Mini 20 / Orta 40 / Tam 80) 6 bölümdeki kesin soru dağılımı (Cloze Test paragraf × boşluk ve okuma paragrafı sayısıyla) gösterilir ve kullanıcı **"Sınavı Başlat"** dediğinde gerçek sınava geçilir. Gerçek sınav deneyimi için soru çözerken **doğru/yanlış işaretlemesi veya çözüm açıklaması gösterilmez** (yalnızca nötr seçim vurgusu, serbest şık değiştirme, `Boş Bırak`, `← Önceki / Sonraki Soru`). **"Sınavı Bitir"** dendiğinde sınav tek transaction içinde `yds_exams` ve `yds_exam_questions` tablolarına kaydedilir ve tüm soruların doğru/yanlış/boş durumu, **Tam Türkçe Çeviri**, **Önemli Vurgu / Püf Noktaları**, tıklanabilir **`Kelime: ... →`** ve **`Gramer: ... →`** kart bağlantıları toplu olarak açılır. **6 bölümün tamamı** `data/yds_exam_bank.json` → `assets/yds_exam.json` (175 bağımsız soru: 145 tekli/paragraf + 6 Cloze Test paragrafı × 5 boşluk) havuzundan üretilir.
  2. **Zorunlu Çalışma → Deneme Sınavı Döngüsü (`StudyGate.MANDATORY_EXAM`):** Her **7 çalışmada bir Mini Deneme (20 soru)**, her **14 çalışmada bir Orta Deneme (40 soru)** ve her **28 çalışmada bir Tam Deneme (80 soru)** zorunludur. Ana ekrandaki ilerleme kartı sıradaki zorunlu denemeye kalan çalışma sayısını gösterir; eşik geldiğinde yeni çalışma kilitlenir ve nedeni + doğrudan deneme başlatma düğmesi gösterilir. Gerekli veya daha büyük boyutta bir YDS denemesi tamamlandığında kilit açılır.
  3. **Zengin Açıklayıcı Çözüm ve Geçmiş Arşivi (`YdsExamReviewScreen`):** Hem sınav sırasında cevap sonrası hem de bitiş / geçmiş incelemede her soru için **Tam Türkçe Çeviri**, detaylı açıklama, bölüme özel **Püf Noktaları / Paragraf Anahtar İpuçları**, ilgili kelimelere doğrudan giden tıklanabilir **`Kelime: ... →`** etiketleri ve ilgili gramer kartını açan tıklanabilir **`Gramer: ... →`** etiketleri sunulur. Kullanıcı eski bir sınavı filtreleyerek inceleyebilir veya aynı sınavı şıkları karıştırılmış olarak yeniden çözebilir.
  4. **Cümle Tamamlama Sınavı (`QuizKind.SENTENCE_COMPLETION`), Yazma Sınavı ve Tamamlanan Çalışma Sınavları (`QuizKind.STUDY_RETAKE`):** Önceki çalışma sınavları yeni çalışma kilit ve grup sayaçlarını bozmadan tekrar çözülebilir.
* **Kelime Kartı, Virgüllü Anlamlar, Tıklanabilir Eş Anlamlılar ("Geri Dön" Yığını) ve Tıklanabilir "Gramer":** Birden fazla Türkçe anlamı olan kelimeler tüm uygulama genelinde (`build_words.py` + `TurkishMeaning.format`) `1- xxx 2- yyy` yerine temiz **`xxx, yyy`** virgüllü biçimde gösterilir. `WordCard.kt` içinde örnek cümle görünümü Ayarlar'dan (`SettingsStore.translationView` → `LocalTranslationView`) **İnterlineer** (kutucuklu `FlowRow`, hedef kelime vurgulu) veya **Normal Cümle Çevirisi** olarak anlık değiştirilebilir. `"Eş Anlamlılar"` kutusunda her eş anlamlı IO üzerinde önbelleğe alınmış `Repository.wordIdIndex()` haritasıyla O(1) sürede denetlenir: veritabanında kartı bulunan eş anlamlılar altı çizili tıklanabilir etiket (`kelime →`) olarak doğrudan hedef kelime kartını açar; açılan kartta hem üst çubukta hem altta belirgin **"← Geri Dön"** düğmesiyle çalışma akışı (aktif kart konumu) kaybedilmeden adım adım geri dönülür. Veritabanında olmayan eş anlamlılar sade ve tıklanamaz etiket olarak kalır. Cümle dilbilgisi kutusu **"Gramer"** başlığıyla tıklanabilir (`GrammarMatcher.matchTopicId(word)` → ilgili gramer kartı veya güvenli genel liste yönlendirmesi). Tüm Room/JSON/soru üretimi işlemleri `Dispatchers.IO` / `Dispatchers.Default` üzerinde yürür.
* **Akıcı Gramer Konu Sayfaları, Altı Çizili Öge Gösterimi ve Konuya Özel Kolay Paragraflı Sınavlar (`GrammarScreen.kt`, `GrammarQuizScreen.kt`, `assets/grammar_cards.json`, `assets/grammar_quizzes.json`):** Ana ekrandaki **"Gramer"** düğmesi 12 ana başlık altındaki **42 akıcı YDS konu anlatım sayfasını** kategori ilerleme sayaçları (`done/total`), yatay `LazyRow` filtreleri ve `Dispatchers.Default` aramasıyla listeler. **Hiçbir gramer konusu kilitlenmez** (serbest tekrar hakkı her zaman açıktır). Bir konu tamamlandığında açılan sınav **yalnızca o konuya ait** sorulardan oluşur ve ilk 4 soru o konunun kilit yapılarını doğrudan ölçen kolay/anlaşılır bir **Paragraf Boşluk Doldurma** (`PARAGRAPH_CLOZE`) bloğudur (42 konu × 4 paragraf boşluğu + tekil konu soruları = 322 özgün soru). Konu detay sayfası kesintisiz, yukarıdan aşağıya okunan zorunlu 5 bölümlü düzendedir:
  1. **Hafızada Kalıcı Özet**
  2. **Hızlı Formüller ve Kalıplar**
  3. **Örnek Cümleler** *(formüllerin hemen altında)*: önce yapılandırılmış renkli alt çizgi ve öge etiketli (`Özne`, `Yüklem`, `Zaman Bağlacı`, `Nesne`, `Tümleç` vb. — `remember` önbellekli, `LocalExtendedColors`) **84 Orta Seviye Örnek Cümle**, ardından **84 YDS Formatında Örnek Cümle**.
  4. **Detaylı Konu Anlatımı ve Önemli Vurgular** *(+ Conjunctions/Prepositions konularında 87 tekil bağlaç/edat tanımı)*
  5. **Taktikler ve ÖSYM Tuzakları**
  - Herhangi bir gramer bölümü tamamlandığında (`"Tamamladım ✓"`), kullanıcıya doğrudan **10 soruluk 3-türlü karma bölüm sınavı** (`assets/grammar_quizzes.json`, 12 ana başlık × 11 soru = 132 özgün 5 şıklı soru; her sınavda 4 **Boşluk Doldurma** + 3 **Cümle Tamamlama** + 3 **Çeviri**) sunulur ve sonuçlar `grammar_quiz_results` tablosuna kaydedilir.
* **İstatistik Ekranı İlerleme Grafiği (`StatsChart.kt`, `OtherScreens.kt`, `domain/StatsChart.kt`):** Harici kütüphane eklenmeden hafif Jetpack Compose `Canvas` (Web'de saf SVG) ile günlük (7 gün) ve haftalık (6 hafta) çalışılan kelime/gramer hacmi (çift sütunlu bar grafik) ve quiz/deneme başarı yüzdesi eğilimi (çizgi grafik) `Dispatchers.Default` üzerinde üretilir; yeterli veri yoksa *"Grafik için henüz yeterli çalışma verisi yok"* mesajı gösterilir.
* **Çalışma Sonrası 30 Soruluk Quiz ve Satır İçi (Inline) Yazma (`SessionScreen.kt`, `TypingRules.kt`):** Yazma sınavında ve çalışma quizi yazdırma sorularında ayrı bir alt `TextField` yerine doğrudan harf çizgilerinin üstüne yazılan satır içi (`BasicTextField` + `FlowRow` + `imePadding` + `BringIntoViewRequester`) girdi alanı kullanılır. N kart → **toplam 30 soru** (`QuizGenerator.STUDY_QUIZ_SIZE = 30`), yalnızca 3 soru türünden dengeli dağılımla (**10 TR→EN + 10 EN→TR + 10 Yazdırma**; cümle tamamlama soruları Sınavlar bölümüne taşınmıştır). Çalışılan kelime sayısı 30'un altındaysa mevcut kelimelerden farklı soru türleriyle 30 soru tamamlanır; aynı kelime art arda gelmez. Zorunlu tekrarda yanlış kelime farklı soru türüyle sona eklenir. Ardışık Genel Tekrar, Cümle Tamamlama Sınavı, Yazma Sınavı ve Günlük Hızlı Tekrar oturumlarında `recent_exam_words` ile havuz tüketilene kadar aynı kelimeler tekrarlanmaz.
* **Yazdırma ve 3 İpucu Kuralı:** Yazım tam doğru olmalı (büyük/küçük harf ve baş/son boşluk önemsiz). `TypingRules.MAX_HINTS = 3`: 1. ipucu kelimenin **ilk harfini**, 2. ve 3. ipucu açılmamış harflerden **rastgele** birer harf daha açar; kalan hak ekranda (`İpucu (x/3)`) gösterilir. 3 ipucu hakkı dolduktan sonra yeni ipucu istendiğinde soru otomatik olarak **yanlış** sayılır, doğru cevap ekranda gösterilir ve sonraki soruya geçiş açılır.
* **Öğrenilmedi:** Kelimenin sorularından biri yanlışsa → Yanlış Cevap Tekrarları.
* **Yanlış Cevap Tekrarları:** tekrar türü quizlerde (günlük, zorunlu, genel, liste, yazma sınavı) doğru
  bilinen kelime çıkar; hiç doğru bilinmeyen yanlış kelime girer.
* **Günlük hızlı tekrar:** Günün ilk açılışında çalışılmış kelime varsa, rastgele 10 (azsa hepsi) kelimelik
  çoktan seçmeli tekrar bitmeden yeni çalışma kilitlidir. İlk açılışta çalışılmış kelime yoksa o gün istenmez.
* **3 çalışma kilidi:** normal ve kullanıcı çalışmaları birlikte sayılır. Art arda 3 çalışmadan sonra
  bu çalışmaların gerçekte kapsadığı kelimeler için (sabit 30 değil) zorunlu tekrar gerekir.
* **Öncelik:** günlük hızlı tekrar → zorunlu tekrar → zorunlu YDS denemesi (7/14/28) → yeni çalışma.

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
* `Migration6To7Test`: `6.json`'dan kurulan v6 veritabanından `MIGRATION_6_7` geçişini, ilerleme korunmasını, `synonyms` dolumunu ve 126 yeni Drive kelimesinin eklenmesini, 42 alt başlıklı `grammarTopics()` (87 tekil bağlaç/edat tanımı), tüm 2.886 havuz kelimesinde `GrammarMatcher` geçerliliğini ve `QuizGenerator`'ın eş anlamlıları çeldirici olarak seçmemesini doğrular.
* `Migration7To8Test`: `7.json`'dan kurulan v7 veritabanından `MIGRATION_7_8` geçişini, mevcut kullanıcıya geriye dönük zorunlu sınav kilidi oluşmamasını (`completedStudies = 10 → lastMandatoryExamMilestone = 7`), tüm 2.886 kelimede numaralı anlam kalmamasını (`1) ... 2) ... → xxx, yyy`), `grammar_progress` / `grammar_quiz_results` kalıcılığını, 60 soruluk `grammarQuizQuestions()` havuzunu, 6 Cloze Test paragrafını ve O(1) `wordIdIndex()` eş anlamlı indeksini doğrular.
* `Migration8To9Test`: `8.json`'dan kurulan v8 veritabanından `MIGRATION_8_9` geçişini, mevcut tüm ilerleme/sınav/gramer verilerinin korunmasını, `clientId` geriye dönük dolumunu ve yerel değişikliklerin `syncDirty`/`updatedAt` işaretlemesini doğrular.
* `SyncMergerTest`: ilk girişte yerel misafir verisinin bulutla veri kaybetmeden birleşmesini, LWW çakışma çözümünü, `clientId` tekrarsız birleşimini ve misafir/çevrimdışı mod güvenliğini doğrular.
* `AuthGateAndGuestQuotaTest`: oturum yokken zorunlu giriş kapısını, `GoogleSignInHelper` hata/yapılandırma güvenliğini, 5 kategorilik misafir kotasının yeniden başlatmada sıfırlanmamasını, 40/80 deneme kilidini, Misafir Ayarlar ekranında yalnız Kelime Bul'un aktif olmasını ve misafir → kayıtlı hesap geçişinde kısıtların kalkmasını doğrular.
* `MandatoryExamCycleTest` & `TurkishMeaningFormatTest` & `GrammarQuizGeneratorTest` (`NewRulesTest.kt`): 7/14/28 zorunlu deneme döngüsünü (20/40/80 soru), virgüllü Türkçe anlam biçimlendirmesini ve 5 şıklı gramer quizi şık karıştırmasını doğrular.
* `GrammarMatcherTest`: 12 ana gramer kategorisinden notların doğru kart kimliğine eşlenmesini, edat/bağlaç sözcük türü yedeğini ve eşleşmeyen/boş notlarda güvenli `null` dönüşünü doğrular.
* `YdsExamTest`: 6 bağımsız bölümde (Cloze Test dahil) 20/40/80 soru üretimini, Cloze Test paragrafının 3/4/5 boşluk biçimlendirmesini, zengin inceleme alanlarını (`sentenceTr`, `tips`, `grammarTopicIds`), her seferinde tekrarsız yeni soru seçimini, tükenme bildirimini, dengeli devamı ve yeniden çözmeyi doğrular.
* `ResetTest`: sıfırlamada neyin silinip neyin kaldığı; tema ve cümle görünümü seçiminin kalıcılığı.
* `StudySizeTest`: boyut değişimi, değişken boyda kilit, Kelime Bul seçimiyle çalışma, tamamlanan çalışma sınavı tekrarı (`STUDY_RETAKE`).
* `RemindersTest`: alarm kurma/iptal, alıcılar, izin yokken davranış (gerçek `YdsApp` ve manifest ile).
* `V60DashboardTest`: hedef sınav geri sayımını, günlük seri & 5 özgün rozeti, günlük 3 görevi, deterministik Günün Kelimesini, zaman filtreli performans özetini (`StatsTimeRange`) ve `YdsExamDraft` JSON gidiş-dönüşünü doğrular.
* `ScreensTest`: ana akışları, çift yüzlü gramer kartı + 5 şıklı konu quizini, tıklanabilir eş anlamlı kart yönlendirmesini ve zengin YDS inceleme ekranını dolaşır; ekran görüntülerini `app/build/screens` klasörüne yazar.
* Room akışları ekranlarda `Dispatchers.Main.immediate` ile toplanır; aksi hâlde testte güncelleme kaçabiliyor.
* Robolectric'te pencere (Dialog) içindeki metin alanı testi kilitliyor; bu yüzden "SIFIRLA" yazma adımı ekranın içindedir.
