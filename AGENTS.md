---
description: YDS Kelime projesi için her yeni oturumda geçerli kalıcı çalışma kuralları.
---

# YDS Kelime — Proje Kuralları

Her yeni oturumda kod yazmaya başlamadan önce mutlaka `docs/ARCHITECTURE.md` ve `docs/HANDOFF.md` dosyalarını oku. Proje kurallarına (Room manuel migration, `CONTENT_VERSION` artışı, `INTERNET` izni yasağı vb.) harfiyen uy.

## Zorunlu Başlangıç Okumaları
1. `docs/ARCHITECTURE.md` — katmanlar, veri modeli, kurallar ve test notları
2. `docs/HANDOFF.md` — son sürüm, açık konular, son değişiklikler ve devir durumu
3. Gerektiğinde `docs/RAPOR.md` ve `docs/PROMPT.md` (Prompt A)

## Kesin Kurallar
- **Veri ve Şema Bütünlüğü:** Kullanıcı ilerlemesini asla bozma. Room şeması değişirse manuel `Migration` yaz, şema JSON dosyasını dışa aktar ve gerçek şema üzerinden geçiş testi ekle. `fallbackToDestructiveMigration` asla kullanma. Room şeması değiştirmeden önce kullanıcıdan onay al.
- **İçerik Hattı:** `app/src/main/assets/words.json` dosyasını asla elle düzenleme. Değişiklikleri `data/` kaynaklarında ve `tools/build_words.py` hattında yap, `python tools/build_words.py` çalıştır ve kurulu uygulamaların yeni içeriği alabilmesi için `WordImporter.CONTENT_VERSION` değerini artır.
- **Çevrimdışı ve Türkçe Arayüz:** Uygulama tamamen çevrimdışı ve Türkçe kalmalıdır. `INTERNET` izni asla eklenmez. Pasif/devre dışı her düğmenin nedeni ekranda açıkça yazmalıdır.
- **Sürümleme, Dokümantasyon ve Git:** Her yeni APK derlemesinde `app/build.gradle.kts` içindeki `versionCode` değerini artır. Davranış veya şema değişince `docs/ARCHITECTURE.md`, `docs/PROMPT.md` ve `docs/HANDOFF.md` dosyalarını güncelle. Kullanıcı onayı olmadan `git push` veya yıkıcı komut çalıştırma.
- **Doğrulama:** Her değişiklik sonunda şu komutları çalıştırıp sonuçlarını raporla:
  - `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug`
  - `python tools/test_merge.py`
  - `python tools/test_content.py`
