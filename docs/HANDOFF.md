# YDS Kelime — Oturum Devir Teslim Belgesi (HANDOFF)

> Her oturum sonunda (veya `git push` öncesinde) bu şablondaki alanlar güncel durumla yenilenir.

## 1. Güncel Sürüm ve Ortam Özeti
- **Son güncelleme:** 18.12.2026
- **Uygulama sürümü:** `4.3` (`versionCode 12`)
- **Room veritabanı sürümü:** `5` (`app/schemas/com.ydskelime.app.data.AppDatabase/5.json` — `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`)
- **İçerik sürümü (`WordImporter.CONTENT_VERSION`):** `6` (ek çevrimdışı deneme bankası: `assets/yds_exam.json`)
- **Kelime havuzu:** 2.760 kelime (7 sözcük türü; `needs_review: 0`; 71 edat/bağlaç kullanım ve tercih gerekçesi kaydı) + çevrimdışı 5 şıklı YDS bankası (15 edat/bağlaç, 25 yakın anlamlı cümle, 10 akademik paragraf / 30 anlama sorusu)
- **Git / GitHub durumu:** `https://github.com/mkaycan/YDSKelime` (`main` dalı; yerel commit'ler push onayı bekliyor)
- **Son debug APK:** `D:\Mustafa Kemal AYCAN\YDSKelime\app\build\outputs\apk\debug\app-debug.apk`
- **İmza anahtarı:** `C:\Users\pc\.android\debug.keystore` (telefondaki v4.1+ kurulumla uyumlu; sonraki APK'lar kaldırmadan üstüne güncellenir)

## 2. Doğrulama ve Test Durumu
- **`.\gradlew.bat testDebugUnitTest lintDebug assembleDebug`:** Geçti (**120/120** Android birim/geçiş/UI testi, `lintDebug` temiz)
- **`python tools/test_merge.py`:** Geçti (**2/2**)
- **`python tools/test_content.py`:** Geçti (**14/14**)
- **Emülatör doğrulaması:** `v4.2.2` (`versionCode 11`) üzerinde çalışma → quiz geçişi canlı doğrulandı; `v4.3` (`versionCode 12`) ekran görüntüleri Robolectric UI testleriyle doğrulandı (`41_sinavlar.png`, `42_yds_deneme.png`, `43_interlineer_acik.png`, `44_interlineer_koyu.png`).
- **Gerçek cihaz doğrulaması:** v4.1 gerçek telefonda doğrulandı; v4.3 üstüne güncelleme test edilmeyi bekliyor.

## 3. Son Oturumda Yapılan Değişiklikler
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
- [ ] `D:\Mustafa Kemal AYCAN\YDSKelime` klasörünü aç, `docs/ARCHITECTURE.md` ve `docs/HANDOFF.md` dosyalarını oku, `git status` kontrol et.
- [ ] `v4.3` (`versionCode 12`) APK'sını gerçek telefonda veya emülatörde deneyip onay sonrası `git push origin main` yap (v4.2.2 + v4.3 yerel commit'leri birlikte gönderilir).
- [ ] Kullanıcıdan gelecek yeni geliştirme isteğini plana döküp uygula.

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
