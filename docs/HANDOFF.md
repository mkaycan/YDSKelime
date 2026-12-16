# YDS Kelime — Oturum Devir Notu (HANDOFF)

Son güncelleme: **16.12.2026**

## 1. Güncel Sürüm ve Ortam Bilgileri

| Bileşen | Önceki (Oturum Başı) | Güncel (16.12.2026) |
|---|---|---|
| Uygulama sürümü | `4.0` (`versionCode 7`) | **`4.2` (`versionCode 9`)** |
| Room şema sürümü | `3` (`3.json`) | **`5` (`5.json`; `MIGRATION_3_4`, `MIGRATION_4_5`)** |
| `WordImporter.CONTENT_VERSION` | `4` | **`6`** |
| Android testleri | 100 | **112/112 geçiyor** (`lintDebug` temiz) |
| Python veri testleri | 11 | **14/14 geçiyor** (`test_merge.py`: 2, `test_content.py`: 12) |

- **Yerel proje dizini:** `D:\Mustafa Kemal AYCAN\YDSKelime`
- **GitHub deposu:** `https://github.com/mkaycan/YDSKelime` (`main` dalı, `origin/main` ile senkron)
- **Son debug APK:** `D:\Mustafa Kemal AYCAN\YDSKelime\app\build\outputs\apk\debug\app-debug.apk` (`v4.2 / versionCode 9`, ~11,71 MB)
- **İmza anahtarı:** `C:\Users\pc\.android\debug.keystore` (telefondaki v4.1 kurulumu bu anahtarla yapıldığı için sonraki sürümler kaldırmadan ve ilerleme kaybı olmadan doğrudan üstüne güncellenir).

---

## 2. Bugün Yapılan Değişiklikler (16.12.2026)

### Geliştirme Ortamı ve GitHub Kurulumu
- Git (`2.56.1`) ve GitHub CLI (`2.106.1`) kuruldu, `mkaycan` hesabıyla kimlik doğrulaması (`gh auth setup-git`) tamamlandı ve `mkaycan/YDSKelime` deposuna bağlandı.
- Proje kurallarını her yeni oturumda otomatik yüklemek için kök dizine `AGENTS.md` ve `docs/HANDOFF.md` eklendi (`507008d`).

### v4.1 (`versionCode 8`, Room v4, `CONTENT_VERSION 5`) — Commit'ler: `1348f8a`, `22d479a`, `b09f2ff`
1. **Sınav Soru Tekrarı Düzeltmesi:**
   - Çalışma quizinde (`QuizGenerator.questionsForStudy`) girdiler tekilleştirildi ve tur bazlı karıştırma ile aynı kelimenin art arda gelmesi engellendi.
   - Zorunlu tekrarda (`MANDATORY_REVIEW`) yanlış yapılan kelimeler kuyruğa eklenirken önceki soru türü hariç tutularak farklı soru türü üretildi.
   - Ardışık Genel Tekrar, Yazma Sınavı ve Günlük Hızlı Tekrar oturumları için DataStore'da `recent_exam_words` döngüsü eklendi; havuz tükenmeden aynı kelimeler tekrarlanmıyor.
2. **Tekrar Bölümlerini Tek Butonda Toplama:** Ana ekrandaki 5 dağınık tekrar düğmesi tek **"Tekrar"** butonunda birleştirildi ve yeni **`ReviewHubScreen`** (Genel Tekrar, Yanlış Cevap, Takılan, Favori + aktifse kilit açan tekrar) eklendi.
3. **Ana Sayfa Sadeleştirme ve Duyarlı Doğrulama:** `HomeScreen` sadeleştirildi (İlerleme → Yeni Çalışma → 2×2 ızgara → İstatistik), `ResponsiveBox` (`max 600dp`) eklendi, `375dp` ve `1440px` ekranlarda taşmasız doğrulandı.
4. **Sözcük Türüne Göre Sınıflandırma ve "Türüne Göre Çalış":**
   - 2.760 kelime 7 türe ayrıldı: İsim (`1040`), Fiil (`852`), Sıfat (`539`), Deyim / Kalıp (`167`), Zarf (`98`), Bağlaç (`38`), Edat (`26`).
   - Room `MIGRATION_3_4` (`partOfSpeech`) + `WordTypeStudyScreen` + `QuizKind.TYPE_STUDY` + kartta sözcük türü rozeti eklendi.
5. **Kelime Bul / Kelime Ekle'yi Ayarlar'a Taşıma:** `HomeScreen` ve `MyStudiesScreen`'den kaldırılıp **Ayarlar → Kelime Yönetimi** kartına taşındı.
- v4.1 APK gerçek Android telefona kuruldu ve sorunsuz çalıştığı kullanıcı tarafından doğrulandı.

### v4.2 (`versionCode 9`, Room v5, `CONTENT_VERSION 6`) — Commit'ler: `2a4d138`, `d064cab`
- **Edat ve Bağlaç Kullanım Analizi:**
  - Tüm **26 edat**, **38 bağlaç** ve örnek cümlesinde doğrudan edat/bağlaç/geçiş işlevi gören **7 ek kayıt** (`accordingly`, `alternatively`, `conversely`, `notably`, `scarcely`, `in the wake of`, `on the verge of`) — toplam **71 kelime** için cümleye özgü **Kullanım durumu** (`usage_function`) ve **Tercih edilme gerekçesi** (`usage_reason`) eklendi.
  - `tools/usage.py` katı 3-alan (`id|işlev|gerekçe`) doğrulamasıyla (fazla/eksik `|`, boş alan, yinelenen/yetim ID reddi) üretim hattına bağlandı.
  - Room `MIGRATION_4_5` (`usageFunction`, `usageReason`) eklendi; mevcut `grammarNote` alanına ve diğer 2.689 kelimeye dokunulmadı.
  - `WordCard.kt` içinde mevcut **"Dilbilgisi"** kutusunun hemen altına ayrı **"Edat Kullanımı" / "Bağlaç Kullanımı" / "Bağlaç / Geçiş Kullanımı"** kutusu yerleştirildi; emülatörde v4.1 → v4.2 geçişiyle canlı doğrulandı.

---

## 3. Güncellenen ve Eklenen Dosyalar

- **Veri Hattı (`data/`, `tools/`, `assets/`):**
  - Yeni: `data/pos_overrides.txt`, `tools/pos.py`, `data/prep_conj_usage.txt`, `tools/usage.py`
  - Güncellenen: `tools/build_words.py`, `tools/test_content.py`, `app/src/main/assets/words.json`
- **Veritabanı, Domain ve Ayarlar:**
  - Yeni şemalar: `app/schemas/com.ydskelime.app.data.AppDatabase/4.json`, `5.json`
  - Güncellenen: `AppDatabase.kt`, `Entities.kt`, `Dao.kt`, `WordImporter.kt`, `Repository.kt`, `SettingsStore.kt`, `YdsApp.kt`, `Models.kt`, `QuizGenerator.kt`, `StudyRules.kt`
- **Arayüz (`ui/`):**
  - Yeni: `WordTypeStudyScreen.kt`
  - Güncellenen: `HomeScreen.kt`, `ReviewScreen.kt` (`ReviewHubScreen`), `SettingsScreen.kt`, `UserWordScreens.kt`, `WordCard.kt`, `SessionScreen.kt`, `SessionViewModel.kt`, `AppNav.kt`, `Common.kt`, `ActionColors.kt`
- **Testler, Derleme ve Dokümantasyon:**
  - Yeni: `AGENTS.md`, `docs/HANDOFF.md`
  - Güncellenen: `app/build.gradle.kts`, `ResetTest.kt` (`Migration3To4Test`, `Migration4To5Test`), `StudySizeTest.kt`, `RulesTest.kt`, `ScreensTest.kt`, `docs/ARCHITECTURE.md`, `docs/PROMPT.md`

---

## 4. Bir Sonraki Oturumda Yapılacak İlk Adım

1. **Bağlamı Yükle:** `D:\Mustafa Kemal AYCAN\YDSKelime` klasörünü doğrudan çalışma alanı (workspace) olarak aç; `AGENTS.md`, `docs/ARCHITECTURE.md` ve bu dosyayı (`docs/HANDOFF.md`) okuyarak `git status` kontrolü yap.
2. **Gerçek Telefonda v4.2 Güncelleme ve Açık Konu Kontrolü:**
   - v4.1 kurulu olan gerçek Android telefona v4.2 (`versionCode 9`) APK'sını üstüne kurarak `MIGRATION_4_5` + `CONTENT_VERSION 6` geçişini ve edat/bağlaç kartlarındaki yeni **Edat Kullanımı / Bağlaç Kullanımı** kutularını kontrol et.
   - Gerçek cihazda henüz tam doğrulanmamış **günlük hatırlatma bildirimleri** (pil tasarrufu, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, yeniden başlatma) ve **çevrimdışı TTS ("Dinle ve yaz")** davranışlarını test edip olası geri bildirimlere göre sonraki geliştirmeye geç.
3. **Sözlük Kontrolü (İsteğe Bağlı):** `docs/RAPOR.md` içinde listelenen düzeltilmiş 70 Türkçe karşılık henüz basılı bir sözlükle çapraz doğrulanmadı; gerekirse kullanıcı onayıyla `data/turkish_fix.txt` üzerinden inceleme yapılabilir.
