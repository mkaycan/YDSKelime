# YDS Kelime — Oturum Devir Notu (HANDOFF)

Son güncelleme: **16.12.2026**

## Güncel Sürüm ve Depo Durumu
- **Uygulama sürümü:** `4.2` (`versionCode 9`)
- **Room veritabanı sürümü:** `5` (`app/schemas/com.ydskelime.app.data.AppDatabase/5.json`; geçişler: `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`, `MIGRATION_4_5`)
- **İçerik sürümü (`WordImporter.CONTENT_VERSION`):** `6`
- **GitHub deposu:** `https://github.com/mkaycan/YDSKelime` (`main` dalı, yerel ve uzak senkron)
- **APK yolu:** `D:\Mustafa Kemal AYCAN\YDSKelime\app\build\outputs\apk\debug\app-debug.apk`
- **İmza anahtarı:** Bu bilgisayardaki `C:\Users\pc\.android\debug.keystore` kullanılmaktadır; telefondaki v4.1+ kurulumu bu anahtarla uyumludur (bundan sonraki derlemeler kaldırmadan üstüne güncellenir).

## Veri ve Test Durumu
- **Kelime havuzu:** 3 PDF'den birleştirilmiş **2.760 kelime**, `needs_review: 0`.
  - **Sözcük türleri (`tools/pos.py`, `data/pos_overrides.txt`):** İsim (`1040`), Fiil (`852`), Sıfat (`539`), Deyim / Kalıp (`167`), Zarf (`98`), Bağlaç (`38`), Edat (`26`).
  - **Edat/Bağlaç kullanım analizi (`tools/usage.py`, `data/prep_conj_usage.txt`):** 26 edat + 38 bağlaç + cümlesinde edat/bağlaç/geçiş işleviyle kullanılan 7 ek kayıt = **71 kelime** için `usage_function` ve `usage_reason` ekli; katı 3-alan `id|işlev|gerekçe` doğrulaması aktif. Mevcut `grammar_note` alanı tüm 2.760 kelimede aynen korunur.
- **Testler:**
  - `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug`: **112/112** Android birim/geçiş/UI testi geçiyor, `lintDebug` temiz.
  - `python tools/test_merge.py`: **2/2** geçiyor.
  - `python tools/test_content.py`: **12/12** geçiyor.

## Son Yapılan Değişiklikler (v4.1 → v4.2)
- **v4.1 (`versionCode 8`, Room v4, `CONTENT_VERSION 5`):**
  - Sınav soru tekrarı düzeltildi: çalışma quizinde tur bazlı art arda tekrarsız karıştırma, zorunlu tekrarda farklı soru türüyle kuyruklama, ardışık Genel Tekrar / Yazma Sınavı / Günlük Hızlı Tekrar oturumları için DataStore `recent_exam_words` döngüsü.
  - Dağınık tekrar düğmeleri ana ekranda tek **"Tekrar"** butonunda toplandı (`ReviewHubScreen`).
  - Ana ekran sadeleştirildi ve `ResponsiveBox` (`max 600dp`) ile `375dp` / `1440px` ekranlarda doğrulandı.
  - 7 sözcük türüne göre sınıflandırma ve **"Türüne Göre Çalış"** (`WordTypeStudyScreen`, `QuizKind.TYPE_STUDY`) eklendi.
  - **Kelime Bul** ve **Kelime Ekle** butonları **Ayarlar → Kelime Yönetimi** altına taşındı.
- **v4.2 (`versionCode 9`, Room v5, `CONTENT_VERSION 6`):**
  - 71 edat/bağlaç/geçiş kaydı için cümleye özgü **Kullanım durumu** ve **Tercih edilme gerekçesi** veri hattına eklendi.
  - `WordCard` içinde mevcut **"Dilbilgisi"** kutusuna dokunulmadan hemen altına ayrı **"Edat Kullanımı" / "Bağlaç Kullanımı"** kutusu yerleştirildi.

## Açık Konular / Gerçek Cihazda İzlenecekler
1. **Günlük hatırlatma bildirimleri:** Gerçek telefonda pil tasarrufu / OEM kısıtlamaları altında zamanında tetiklenme, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM` ve yeniden başlatma sonrası yenilenme izlenmelidir.
2. **Çevrimdışı sesli okuma (TTS):** Farklı telefon/TTS motorlarında "Dinle ve yaz" otomatik okuma ve normal yazma sorusundaki hoparlör düğmesi takip edilmelidir.
3. **Sözlük karşılaştırması:** `docs/RAPOR.md` içinde listelenen düzeltilmiş Türkçe karşılıklar henüz basılı bir sözlükle çapraz kontrol edilmemiştir.
