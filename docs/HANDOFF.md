# YDS Kelime — Oturum Devir Teslim Belgesi (HANDOFF)

> Her oturum sonunda (veya `git push` öncesinde) bu şablondaki alanlar güncel durumla yenilenir.

## 1. Güncel Sürüm ve Ortam Özeti
- **Son güncelleme:** 18.12.2026
- **Uygulama sürümü:** `4.4` (`versionCode 13`)
- **Room veritabanı sürümü:** `6` (`app/schemas/com.ydskelime.app.data.AppDatabase/6.json` — `MIGRATION_1_2` … `MIGRATION_5_6`)
- **İçerik sürümü (`WordImporter.CONTENT_VERSION`):** `7` (`assets/words.json` + bağımsız 145 soruluk `assets/yds_exam.json`)
- **Kelime havuzu:** 2.760 kelime (7 sözcük türü; `needs_review: 0`; 71 edat/bağlaç kullanım ve tercih gerekçesi kaydı) + quiz/kart cümlelerinden sıfır çakışmalı bağımsız 5 şıklı YDS bankası (35 boşluk, 25 edat/bağlaç, 30 çeviri, 25 yakın anlam, 10 paragraf / 30 soru = 145 soru)
- **Git / GitHub durumu:** `https://github.com/mkaycan/YDSKelime` (`main` dalı; yerel commit'ler push onayı bekliyor)
- **Son debug APK:** `D:\Mustafa Kemal AYCAN\YDSKelime\app\build\outputs\apk\debug\app-debug.apk`
- **İmza anahtarı:** `C:\Users\pc\.android\debug.keystore` (telefondaki v4.1+ kurulumla uyumlu; sonraki APK'lar kaldırmadan üstüne güncellenir)

## 2. Doğrulama ve Test Durumu
- **`.\gradlew.bat testDebugUnitTest lintDebug assembleDebug`:** Geçti (**124/124** Android birim/geçiş/UI testi, `lintDebug` temiz)
- **`python tools/test_merge.py`:** Geçti (**2/2**)
- **`python tools/test_content.py`:** Geçti (**14/14** — quiz/deneme sıfır cümle çakışması doğrulaması dahil)
- **Görsel doğrulama:** Robolectric UI ekran görüntüleri doğrulandı (`41_sinavlar.png`, `42_yds_deneme.png`, `43_interlineer_acik.png`, `44_interlineer_koyu.png`, `45_yds_inceleme.png`, `46_sinavlar_gecmis.png`).
- **Gerçek cihaz doğrulaması:** v4.1 gerçek telefonda doğrulandı; v4.4 üstüne güncelleme test edilmeyi bekliyor.

## 3. Son Oturumda Yapılan Değişiklikler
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
- [ ] `D:\Mustafa Kemal AYCAN\YDSKelime` klasörünü aç, `docs/ARCHITECTURE.md` ve `docs/HANDOFF.md` dosyalarını oku, `git status` kontrol et.
- [ ] `v4.4` (`versionCode 13`, Room v6 `MIGRATION_5_6`) APK'sını gerçek telefonda veya emülatörde deneyip onay sonrası `git push origin main` yap (tüm yerel commit'ler birlikte gönderilir).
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
