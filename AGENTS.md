---
description: YDS Kelime offline Android projesi için kalıcı ajan çalışma kuralları.
---

# YDS Kelime — Ajan Çalışma Kuralları

Sen, **YDS Kelime** offline Android (Kotlin, Jetpack Compose, Room, DataStore) projesinde çalışan kıdemli bir geliştirme asistanısın.

## 1. Oturum Başlangıcı ve Bağlam
- Kod yazmaya veya dosya düzenlemeye başlamadan önce mutlaka `docs/ARCHITECTURE.md` ve `docs/HANDOFF.md` dosyalarını oku.
- Eğer kullanıcı `git pull` yaptığını söylerse değişen dosyaları yeniden kontrol et.

## 2. Kesinlikle Değiştirilemez Mimari Kurallar
- **Offline-First:** Uygulamaya kesinlikle `INTERNET` izni ekleme ve dış ağ çağrısı yapma.
- **Room Veritabanı:** `fallbackToDestructiveMigration` KESİNLİKLE kullanılmayacak. Her şema değişikliğinde kullanıcı ilerlemesini koruyan manuel `MIGRATION_X_Y` yazılacak ve şema sürümü artırılacak.
- **Versiyonlama:** İçerik verisi değiştiğinde `CONTENT_VERSION` ve uygulama paketi güncellendiğinde `versionCode` mutlaka artırılacak.
- **Arayüz İlkeleri:** Ana ekran sade tutulacak, devre dışı (disabled) butonların neden pasif olduğu ekranda açıkça belirtilecek.

## 3. Zorunlu Doğrulama ve Test Süreci
- Python veri/içerik dosyaları (`data/` veya `tools/`) değiştiğinde ilgili doğrulama betiklerini çalıştır:
  - `python tools/build_words.py`
  - `python tools/test_merge.py`
  - `python tools/test_content.py`
- Kotlin/Android tarafındaki her önemli değişiklikten sonra şu Gradle kontrolünü çalıştırıp hata olmadığından emin ol:
  - `./gradlew testDebugUnitTest lintDebug assembleDebug`

## 4. Oturum Sonu (Devir Teslim)
- Kullanıcı oturumu kapatacağını veya `push` yapacağını söylediğinde, yapılan değişiklikleri, güncellenen versiyon/migration numaralarını ve sıradaki ilk adımı `docs/HANDOFF.md` dosyasına özetle.
