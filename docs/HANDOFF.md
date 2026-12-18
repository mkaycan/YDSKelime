# YDS Kelime — Oturum Devir Teslim Belgesi (HANDOFF)

> Her oturum sonunda (veya `git push` öncesinde) bu şablondaki alanlar güncel durumla yenilenir.

## 1. Güncel Sürüm ve Ortam Özeti
- **Son güncelleme:** 18.12.2026
- **Uygulama sürümü:** `4.2.2` (`versionCode 11`)
- **Room veritabanı sürümü:** `5` (`app/schemas/com.ydskelime.app.data.AppDatabase/5.json` — `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`)
- **İçerik sürümü (`WordImporter.CONTENT_VERSION`):** `6`
- **Kelime havuzu:** 2.760 kelime (7 sözcük türü; `needs_review: 0`; 71 edat/bağlaç kullanım ve tercih gerekçesi kaydı)
- **Git / GitHub durumu:** `https://github.com/mkaycan/YDSKelime` (`main` dalı)
- **Son debug APK:** `D:\Mustafa Kemal AYCAN\YDSKelime\app\build\outputs\apk\debug\app-debug.apk`
- **İmza anahtarı:** `C:\Users\pc\.android\debug.keystore` (telefondaki v4.1+ kurulumla uyumlu; sonraki APK'lar kaldırmadan üstüne güncellenir)

## 2. Doğrulama ve Test Durumu
- **`.\gradlew.bat testDebugUnitTest lintDebug assembleDebug`:** Geçti (**113/113** Android birim/geçiş/UI testi, `lintDebug` temiz)
- **`python tools/test_merge.py`:** Geçti (**2/2**)
- **`python tools/test_content.py`:** Geçti (**12/12**)
- **Emülatör doğrulaması:** `v4.2.2` (`versionCode 11`) üzerinde `Yeni Çalışma → Kart 1..10 → Quize Başla` geçişi canlı doğrulandı (sıfır bekleme, sıfır GC/frame atlaması).
- **Gerçek cihaz doğrulaması:** v4.1 gerçek telefonda doğrulandı; v4.2.2 üstüne güncelleme test edilmeyi bekliyor.

## 3. Son Oturumda Yapılan Değişiklikler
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
- [ ] v4.2 (`versionCode 9`) APK'sını gerçek telefondaki v4.1 üzerine kurup `MIGRATION_4_5` geçişini, edat/bağlaç kullanım kutularını, hatırlatma bildirimlerini ve TTS davranışını doğrula.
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
