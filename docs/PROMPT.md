# YDS Kelime: hazır promptlar

Son güncelleme: 28.12.2026, uygulama sürümü 5.0.

İki prompt var. Hangisini kullanacağın amacına bağlı:

* **Prompt A:** Uygulamayı başka bir yapay zekâya **sıfırdan** yaptırmak için. Bugüne kadar istenen bütün özelliklerin son hâlini içerir.
* **Prompt B:** **Var olan projeye** yeni bir sohbette devam etmek için. Kısadır, ayrıntıyı proje dosyalarından okutur.

Köşeli parantezli yerleri kendin doldur, sonra ilgili kutunun içini kopyala.

---

## Prompt A: sıfırdan yaptırma

```text
Rol: Kıdemli Android geliştiricisi ve UI/UX tasarımcısı. İnternetsiz çalışan, YDS sınavına yönelik bir İngilizce kelime öğrenme uygulamasını sıfırdan geliştir ve debug APK üret.

Proje klasörü: [PROJE KLASÖRÜ]
Kelime listesi PDF'leri: [PDF KLASÖRÜ] (birden çok PDF olabilir)

## 1. Sınırlar
- Uygulama tamamen çevrimdışı çalışır. INTERNET izni istemez; yalnızca günlük hatırlatma için gereken izinler (bildirim, açılışta başlama, kesin alarm) bulunur. Kullanıcı verisi cihazdan çıkmaz.
- Arayüz Türkçedir. Hesap, reklam, analitik ya da burada istenmeyen bir özellik ekleme.
- PDF'de olmayan kelime ekleme. Emin olmadığın anlam, çeviri ya da okunuşu uydurma; `needs_review: true` yap ve nedenini yaz.
- Kullanıcının ilerlemesi uygulama kapanınca ya da güncellenince kaybolmaz. Şema değişirse Room migration yaz ve test et. `fallbackToDestructiveMigration` kullanma.

## 2. Teknik yığın
Kotlin, Jetpack Compose, Material 3, Room, DataStore, MVVM. minSdk 24, hedef SDK 35.
Kuralları saf Kotlin `domain` katmanında tut; bunlar cihazsız test edilebilsin. Veritabanına tek giriş noktası bir Repository olsun.

## 3. Kelime verisi (önce bunu yap)
PDF'leri Python betikleriyle oku ve `assets/words.json` üret. Önce PDF'lerin yapısını incele; kaç kelime bulduğunu ve ilk 20 satırı göster.

Birleştirme: aynı kelime = küçük harfe çevrilmiş ve boşlukları kırpılmış yazım eşleşmesi. Aynı kelimeyi iki kez ekleme, var olan kaydın yalnız eksik alanlarını tamamla. Her PDF için toplam, yeni ve tekrar sayısını raporla.

Her kelimenin alanları:
- `id`: kalıcıdır, sonradan değişmez.
- `word`, `turkish`: karşılık PDF'den gelir; birden çok anlam varsa `1- xxx 2- yyy` yerine temiz `xxx, yyy` (virgülle ayrılmış) biçimde gösterilir. PDF'deki karşılık açıkça yanlışsa düzelt, eskisini, yenisini ve nedenini raporda göster. Örnek cümledeki anlam karşılıkta yoksa ekle.
- `pronunciation_tr`: Türkçe harflerle okunuş (abandon → ıbendın). Tek bir tutarlı yöntem kullan. PDF'de varsa değiştirme, yalnız boşları doldur.
- `frequency_rank`: tahmini sıklık sırası, 1 = en sık. Önce kaç PDF'de geçtiğine, sonra YDS ve akademik İngilizcede kullanım değerlendirmene bak. İlk 1000 kelime çalışma sırasının başına gelir, hiçbir kelime silinmez. Yöntemi "tahmini" diye işaretle, kesin istatistik iddia etme.
- `part_of_speech`: sözcük türü (`noun`, `verb`, `adj`, `adv`, `prep`, `conj`, `phrasal` — İsim, Fiil, Sıfat, Zarf, Edat, Bağlaç, Deyim / Kalıp).
- `example_en`, `example_tr`: YDS tarzı, akademik, tek cümle ve akıcı Türkçesi. Kelime cümlede aynen geçsin.
- `answer_form`: kelimenin cümledeki yazımı (boşluk doldurma için).
- `example_glosses`: cümledeki sırayla [İngilizce parça, kısa Türkçe karşılık] çiftleri. Bütün cümleyi kapsar. Kalıplar ("carry out") tek parçadır. Karşılık, cümledeki anlama göre seçilir.
- `grammar_note`: cümledeki yapının kısa Türkçe açıklaması. YDS'de sık sorulan yapıları öne çıkar.
- `usage_function`, `usage_reason`: yalnızca edat, bağlaç ve örnek cümlesinde edat/bağlaç işleviyle kullanılan kelimeler için cümledeki kullanım durumu ve o yapının tercih edilme gerekçesi (mevcut `grammar_note` korunarak kartta altında ayrı kutuda gösterilir).
- `synonyms`: virgülle ayrılmış İngilizce eş anlamlı listesi. PDF'lerden ve güvenilir sözlük bilgisinden üretilir; çalışma kartının arka yüzünde ve tam kelime kartında `"Eş Anlamlılar"` kutusu olarak gösterilir. Veritabanında kartı bulunan eş anlamlılar tıklanabilir (altı çizili + `→`) olup doğrudan kendi kelime kartını açar; bulunmayanlar sade metin kalır. Çoktan seçmeli sorularda çeldirici olamaz.
- `emoji`: hatırlatıcı görsel. İleride resim koyabilmek için `image_file` alanı da olsun.
- `needs_review`, `review_note`.

İlk açılışta veriyi Room'a aktar. Veriye bir sürüm numarası ver: uygulama güncellenince yeni ve düzeltilmiş içerik ilk açılışta gelsin, ilerleme ve kullanıcının kendi kelimeleri değişmesin. Yeni sıralama yalnız çalışılmamış kelimelere uygulansın.

## 4. Çalışma akışı
- Kelimeler `frequency_rank` sırasıyla gruplara bölünür. Grup boyu "Bir çalışmadaki kelime sayısı" ayarıdır (10/15/20/25/30, varsayılan 10). Ayar değişince yalnız çalışılmamış kelimeler yeniden gruplanır; süren çalışma ve tamamlanan gruplar değişmez. Çalışılmış kelime tekrar yeni çalışmaya girmez.
- Bir çalışma: ayardaki sayı kadar kart, ardından aynı kelimelerle **toplam 30 soruluk** quiz. Çalışma quizi yalnızca 3 soru türünü dengeli (10 + 10 + 10) içerir: Türkçe→İngilizce, İngilizce→Türkçe ve Yazdırma. Çalışılan kelime sayısı 30'un altındaysa mevcut kelimelerden farklı soru türleriyle 30 soruya tamamlanır; cümle tamamlama (boşluk doldurma) soruları Sınavlar bölümünde ayrı sınav olarak yer alır.
- Süren çalışma, ayar o sırada değişse bile başladığı kelimelerle biter. Sonucu grup numarasına göre değil, oturumun kelimelerine göre kaydet.
- Yarıda çıkmak isteyene "ilerleme kaydedilmez" uyarısı göster; çalışma yalnızca quiz bitince tamamlanmış sayılır.

## 5. Kelime kartı
- Çevrilen kart. Ön yüz: emoji, kelime, hoparlör, Türkçe okunuş, sözcük türü rozeti, favori yıldızı, "Takıldım" düğmesi. Arka yüz: Türkçe karşılık, varsa `"Eş Anlamlılar"` kutusu, örnek cümle, akıcı çeviri, tıklanabilir **"Gramer"** kutusu (dokununca ilgili gramer konusunun kartını açar; eşleşme yoksa genel Gramer listesine güvenli yönlenir), (edat/bağlaç ise) kullanım durumu ve tercih edilme gerekçesi kutusu, cümle için ayrı hoparlör.
- Örnek cümle görünümü Ayarlar'dan seçilebilir: **İnterlineer** modda **`Satır Altı Bire Bir Dizilim (İnterlineer)`** başlığı altında yuvarlatılmış iki satırlı kutucuklar (`FlowRow`) + hedef kelime mavi vurgusu + akıcı çeviri; **Normal Cümle Çevirisi** modunda hedef kelimesi vurgulu normal İngilizce örnek cümle ve hemen altında Türkçe çevirisi gösterilir (değişiklik kartlara anında yansır).
- "Önceki / Sonraki" düğmeleri ve ilerleme çubuğu bulunur. Boş alanlar gösterilmez, çökme yaratmaz.

## 6. Soru türleri
Çoktan seçmeli (4 şık, karışık sıra, benzer ve makul çeldiriciler; eş anlamlı kelime çeldirici olamaz):
1. İngilizceden Türkçeye
2. Türkçeden İngilizceye
3. Cümlede boşluk doldurma

Yazma (kelime başına rastgele biri):
4. Türkçesi verilir, İngilizcesi yazılır.
5. "Dinle ve yaz": kelime okunur, duyulan kelime yazılır. İngilizcesi ekranda görünmez, Türkçesi küçük ipucu olarak görünür.

Yazma kuralları: harf sayısı baştan görünür. Toplam **3 ipucu hakkı** bulunur (`İpucu (x/3)`): 1. ipucu kelimenin **ilk harfini**, 2. ve 3. ipucu açılmamış harflerden **rastgele** birer harf daha açar. 3 ipucu hakkı dolduktan sonra tekrar ipucu istenirse soru otomatik **yanlış** kabul edilir, doğru cevap ekranda gösterilir ve sonraki soruya geçilir. Büyük/küçük harf ve baştaki/sondaki boşluk önemsizdir, yazım tam doğru olmalıdır.

Sonuç ekranı: doğru/yanlış sayısı, yazma sorularının sonucu ve yanlış kelimelerin listesi. Her kelimenin yanında "Kartı Aç" olur, geri tuşu sonuca döner.

## 7. Ses
- Android TextToSpeech ile çevrimdışı İngilizce (önce ABD sesi, yoksa yüklü başka bir çevrimdışı İngilizce ses).
- Manifest'e TTS_SERVICE için `<queries>` ekle; yoksa Android 11 ve üstünde motor bulunamaz.
- "Dinle ve yaz"da ses soru açılınca kendiliğinden çalar. Normal yazma sorusunda cevaptan önce kendiliğinden çalmaz. İki türde de hoparlör düğmesi baştan AÇIKTIR ve istendiği kadar basılabilir. Cevaptan sonra doğru kelime kendiliğinden okunur.
- Motorun isteği kabul etmesi sesin çaldığı anlamına gelmez. Başlama ve hata bildirimlerini dinle. Hata ya da sessizlikte sıradaki sesi dene, motoru bir kez yeniden başlat. Yine olmazsa nedeni (medya sesi kapalı / motor yok / ses verisi yok / çalınamadı) soru ekranında yaz ve ilgili ayarı açan bir düğme koy.
- Telefonun ses tuşları uygulama açıkken medya sesini ayarlasın.

## 8. Tekrar ve kilit kuralları
- Öğrenilmedi: kelimenin sorularından biri bile yanlışsa kelime "Yanlış Cevap" listesine girer. Tekrar quizinde doğru bilinince çıkar.
- 3 çalışma kilidi: art arda 3 çalışmadan sonra, o 3 çalışmanın gerçekte kapsadığı kelimeler için (sabit sayı varsayma) zorunlu tekrar bitmeden yeni çalışma başlamaz. Tekrar, her kelime en az bir kez doğru bilinince biter; yanlışlar sonda yeniden sorulur.
- Günlük kilit: günün ilk açılışında, çalışılmış kelimelerden rastgele 10'unun (azsa hepsinin) çoktan seçmeli tekrarı bitmeden yeni çalışma başlamaz. Çalışılmış kelime yoksa uygulanmaz, aynı gün ikinci kez istenmez.
- Zorunlu YDS deneme döngüsü: her 7 çalışmada bir Mini Deneme (20 soru), her 14 çalışmada bir Orta Deneme (40 soru), her 28 çalışmada bir Tam Deneme (80 soru) zorunlu olur; kalan çalışma sayısı ve kilit nedeni ana ekranda açıkça gösterilir.
- Öncelik: günlük hızlı tekrar → 3 çalışma zorunlu tekrarı → zorunlu YDS denemesi (7/14/28) → yeni çalışma. Kilitli düğme kilitli görünür ve nedeni yazar. Diğer bölümler açık kalır.
- Kilitler kullanıcının kendi çalışmalarında da geçerlidir.

## 9. Ekranlar
- Ana menü (sade düzen): ilerleme kartı, "Yeni Çalışma" (+ kilitliyse neden kartı), 2×2 ızgarada Tekrar, Türüne Göre Çalış, Benim Çalışmam, Sınavlar; altta Gramer ve İstatistik; sağ üstte Ayarlar. Geniş ekranlarda içerik ortalanır (max 600dp).
- Gramer Bölümü (`GrammarScreen` + `GrammarQuizScreen` + `assets/grammar_cards.json` + `assets/grammar_quizzes.json`):
  - 12 ana YDS gramer başlığını **42 bağımsız alt başlıklı çift yüzlü (Flip) kart** hâlinde kategori ilerleme sayaçları, yatay ana başlık filtreleri (`LazyRow`) ve anlık arama ile listeler. **Serbest tekrar hakkı:** hiçbir gramer kartı kilitlenmez, kullanıcı dilediği kartı istediği zaman açabilir.
  - **Ön Yüz (Konu & Taktikler):** Hafızada Kalıcı Özet, Hızlı Formüller ve Kalıplar, Detaylı Konu Anlatımı ve Önemli Vurgular (+ Conjunctions/Prepositions kartlarında 87 tekil bağlaç/edat tanımı) ve Taktikler ve ÖSYM Tuzakları.
  - **Arka Yüz (Örnekler):** Orta Seviye Örnek Cümleler ve YDS Formatında Örnek Cümleler (sesli okuma + Türkçe anlam + odak).
  - İlerleme Room'da (`grammar_progress`) takip edilir; bir ana başlığın tüm kartları tamamlandığında o konu için **YDS formatında 5 şıklı gramer quizi** (60 özgün soru; tam Türkçe çeviri, püf noktası ve ilgili gramer kartı bağlantısıyla) açılır.
- Sınavlar Merkezi (`ExamsHubScreen`):
  - **YDS Deneme Sınavı (5 Şıklı — 6 Bölüm, 20 / 40 / 80 Soru):** En az 5 kelime çalışıldıysa açılır (aksi hâlde pasif olup nedeni yazar). 6 bölümün tamamı (Cümlede Boşluk Doldurma, Edat ve Bağlaç, **Cloze Test — Paragraf Boşluk Doldurma**, Çeviri EN→TR & TR→EN, En Yakın Anlamlı Cümle, Paragraf Anlama) çalışma kartları ve quiz cümlelerinden **tamamen bağımsız** 175 özgün YDS sorusundan (`data/yds_exam_bank.json` → `assets/yds_exam.json`) üretilir: **Mini Deneme (20 soru; 1 Cloze × 3 boşluk)**, **Orta Deneme (40 soru; 1 Cloze × 4 boşluk)**, **Tam Deneme (80 soru; 2 Cloze × 5 boşluk)**. Her seferinde daha önce çözülmemiş yeni sorular öncelikli seçilir; tükendiğinde kullanıcı bilgilendirilir ve en eski/en az çözülenlerden dengeli devam seçeneği sunulur.
  - **Zengin Çözüm İncelemesi ve Geçmiş Deneme Sınavları:** Tamamlanan her YDS denemesi Room'da saklanır. Her sorunun çözümünde **tam Türkçe çeviri**, açıklama, bölüme özel **püf noktaları / paragraf anahtar ipuçları**, ilgili **kelime kartı** bağlantıları ve ilgili **gramer kartı** bağlantıları tıklanabilir olarak yer alır. Kullanıcı eski bir denemeyi filtreleyerek inceleyebilir veya aynı sınavı yeniden çözebilir.
  - **Cümle Tamamlama Sınavı:** Çalışılmış ve örnek cümlesi olan kelimelerden yalnızca boşluk doldurma (`FILL_BLANK`) soruları (20 / 50 / tümü).
  - **Yazma Sınavı:** Çalışılmış kelimelerden yalnız yazma/dinle-yaz soruları; ardışık sınavlarda yakın zamanda sorulmamış kelimeler önceliklidir (20 / 50 / tümü).
  - **Tamamlanan Çalışma Sınavları:** Önceden tamamlanan hazır çalışma grupları ve "Benim Çalışmam" sayfaları listelenip istendiği zaman tekrar çözülebilir (`STUDY_RETAKE`); tekrar çözmek yeni çalışma kilit sayacını değiştirmez.
- Tekrar Merkezi: Ana menüdeki tek "Tekrar" düğmesinden açılır; Genel Tekrar, Yanlış Cevap, Takılan ve Favori listelerini (ve aktifse kilit açan tekrarı) tek ekranda sunar.
- Tekrar listeleri: Takılan, Favori ve Yanlış Cevap sekmeleri. Her sekmede sayaç ve "Bu listeyi çalış" düğmesi. Listedeki kelimeye dokununca tam kart açılır.
- Türüne Göre Çalış: İsim, Fiil, Sıfat, Zarf, Edat, Bağlaç ve Deyim / Kalıp türlerine göre kelimeleri filtreler, ilerlemeyi gösterir, karta açar ve seçilen türde çalışma başlatır.
- Genel Tekrar: bütün çalışılmış kelimeler, önce Yanlış Cevap listesindekiler; ardışık sınavlarda yakın zamanda sorulmamış kelimeler önceliklidir. Soru sayısı 20 / 50 / tümü.
- Kelime Bul (Ayarlar → Kelime Yönetimi): bütün havuzda İngilizce ya da Türkçe anlık arama (büyük/küçük harf, İ/I/ı ve baştaki/sondaki boşluk önemsiz). Filtreler: çalışıldı, çalışılmadı, favori, takılan, yanlış cevap. Satıra dokununca kart açılır, ayrı kutuyla çoklu seçim yapılır. "Seçilenlerle çalışma başlat", seçimi bir Benim Çalışmam sayfası yapar ve ayardaki boyda gruplarla çalıştırır. Sonuç yoksa boş durum mesajı gösterilir.
  - Karta gidip dönünce arama, filtre ve seçim korunur. Seçili sayısı hep görünür. Klavye açıkken alt bölüm daralır, sonuçlara yer kalır.
  - Seçim birden çok gruba bölünürse sonuç ekranında "Sıradaki gruba geç" çıkar; son grup küçük kalabilir.
  - Böyle çalışılan hazır kelime normal çalışmalarda ikinci kez yeni kelime olarak gelmez; kalan gruplarda boşluk oluşmaz.
  - Bu çalışmalar 3 çalışma kilidine sayılır, öğrenilmeyen kelimeler Yanlış Cevap listesine girer.
- Kelime Ekle (Ayarlar → Kelime Yönetimi): İngilizce ve Türkçe zorunlu; okunuş, örnek cümle ve galeriden görsel isteğe bağlı. Kelime zaten varsa uyar, ekleme. Kullanıcı kelimeleri düzenlenip silinebilir.
- Benim Çalışmam: kullanıcı kendi kelimelerini seçip adlandırılmış bir çalışma sayfası açar, ayardaki boyda gruplarla çalışır. Kelime Bul seçimleri de burada sayfa olarak durur; ikisi aynı altyapıyı kullanır. Sayfa silinebilir, kelimeler ve ilerleme kalır.
- İstatistik: öğrenilen kelime, tamamlanan çalışma, doğruluk oranı.
- Ayarlar:
  - Kelime Yönetimi: Kelime Bul ve Kelime Ekle düğmeleri Ayarlar ekranı içindedir.
  - Tema: Aydınlık / Karanlık / Sistem. Anında uygulanır, kalıcıdır.
  - Cümle Çeviri Görünümü: İnterlineer (Satır Altı Bire Bir Dizilim) / Normal Cümle Çevirisi. Anında uygulanır, kalıcıdır.
  - Bir çalışmadaki kelime sayısı: 10 ("Tavsiye edilen"), 15, 20, 25, 30.
  - Hatırlatma saatleri: ekle, düzenle, sil (en fazla 3), tümünü aç/kapat. Pil tasarrufu hakkında kısa bilgi.
  - Çalışmaları sıfırla: önce ne silineceğini yazan onay penceresi, sonra "SIFIRLA" yazarak son onay. Çalışmalar, quiz sonuçları, üç liste, istatistikler, sınav geçmişi ve kilit sayaçları silinir. Hatırlatmalar iptal olur, kelime sayısı 10'a döner, saat sorusu yeniden sorulur. Kelime havuzu ve tema seçimi kalır. "Kendi eklediğim kelimeleri de sil" kutusu baştan işaretsizdir.

## 10. Günlük hatırlatma
- İlk açılışta ve sıfırlamadan sonra "Günün hangi saatinde çalışmak istersin?" sorulur: saat seçiciyle en fazla 3 saat ya da "Daha sonra" (bildirimler kapalı kalır). Geri tuşu da "Daha sonra" sayılır.
- Her gün o saatlerde yerel bildirim: "Hadi bakalım YDS için İngilizce zamanı". Başlık uygulama adı, dokununca uygulama açılır. Kanal adı: "Günlük çalışma hatırlatması".
- Bildirime dokunmak süren çalışmayı bozmadan uygulamayı öne getirir.
- Android 13+ bildirim izni saat seçildikten sonra istenir. Reddedilirse nedeni, ayar yolu ve ayarları açan bir düğme gösterilir; uygulama çökmez.
- AlarmManager ile tek seferlik alarm kur; çalınca bildirimi göster ve ertesi günü kur. Saat geçtiyse ertesi güne at; gün ekleyerek hesapla ki yaz/kış saati geçişinde saat kaymasın.
- Alarmları telefon yeniden başlayınca, uygulama güncellenince, saat ya da saat dilimi değişince, kesin alarm izni verilince ve uygulama her açıldığında yeniden kur.
- Android 12+ kesin alarm izni (SCHEDULE_EXACT_ALARM) yoksa kesin olmayan zamanlamaya düş, gecikebileceğini ekranda yaz ve izin ayarını açan bir düğme koy.
- Ayarlar'daki her değişiklik alarmlara anında yansır. Sıfırlama bütün alarmları iptal eder.

## 11. Tasarım
- Bilimsel ezberleme ilkelerine (bilişsel yük azaltma, dual coding, aktif hatırlama, göz yorgunluğunu azaltan okuma yüzeyi) dayalı modern Material 3: sıcak off-white kağıt açık yüzey (`#F7F5EF`), düşük parlaklıklı koyu slate yüzey (`#12151B`), yüksek odaklı indigo vurgu (`#364FC7`/`#A8B8FF`), dingin adaçayı ikincil, sıcak amber taktik/ipucu kutuları, rahat dokunulabilir yuvarlatılmış düğmeler (14–24dp, >= 48dp hedef) ve okunaklı satır aralığı.
- Renkler tek bir tema dosyasında (`Theme.kt` & `ActionColors.kt`): tüm düğmelerde renge ek olarak ikon ve metin bulunur; yazı/zemin karşıtlığı iki temada da en az 4,5:1 (WCAG AA) testle garanti edilir.
- Kısa animasyonlar (yaklaşık 300 ms): kart çevirme, doğru/yanlış geri bildirimi, ilerleme çubuğu, ekran geçişi. Cihazda animasyonlar kapalıysa hiçbiri oynamaz.
- Pasif görünen her düğmenin nedeni ekranda yazsın; kullanıcı onu bozuk sanmasın.

## 12. Doğrulama ve teslim
1. Önce mimariyi, veri modelini ve kısa planı yaz, sonra kodla.
2. Otomatik testler: kelime birleştirme, arama ve filtreler, çalışma boyutuna göre gruplama, boyut değişince süren çalışmanın bozulmaması, hatırlatma zamanı hesabı, alarmların kurulması ve iptali, izin yokken davranış, sıfırlamadan sonra saat sorusunun yeniden gelmesi, sıklık sırası, iki kilit ve öncelikleri, öğrenilmedi kuralı, ipucu eşiği, listeye girme ve çıkma, migration (ilerleme korunur), içerik güncellemesi, sıfırlamada silinen ve kalanlar, ses hatası durumları, ana ekran akışları.
3. `./gradlew testDebugUnitTest lintDebug assembleDebug` temiz bitsin. APK yolunu ver.
4. Açık ve koyu temada ana ekran, kart ve quiz görüntülerini kontrol et. Gerçek cihazda denemediğin şeyi denenmiş gibi yazma.
5. Sonda şunları listele: `needs_review` kelimeler, birleştirme raporu, düzeltilen karşılıklar, sıralama yöntemi, yapılamayan ya da doğrulanamayan maddeler (ör. pil tasarrufu nedeniyle bildirim gecikmesi, telefondaki ses motoru).
```

---

## Prompt B: var olan projeye devam etme

```text
Rol: Kıdemli Android geliştiricisi. Çalışan bir uygulamaya devam ediyorsun: "YDS Kelime" (Kotlin, Jetpack Compose, Room), sürüm 5.0 (versionCode 19).

Proje klasörü: D:\Mustafa Kemal AYCAN\YDSKelime

Başlamadan önce oku:
- docs/ARCHITECTURE.md: katmanlar, veri modeli, bütün kurallar, test notları
- docs/RAPOR.md: kelime birleştirme, tahmini sıralama yöntemi, düzeltilen karşılıklar
- docs/PROMPT.md içindeki Prompt A: uygulamanın tam özellik tanımı

Bugünkü durum:
- 2.886 kelime (Drive YDS PDF'lerinden +126 yeni kelime dahil; 7 sözcük türü; 72 edat/bağlaç kullanım/gerekçe analizi; 2.704 kelimede eş anlamlılar; `needs_review: 0`) + 145 soruluk bağımsız YDS deneme havuzu + 12 ana başlık altında 42 alt başlıklı çevrimdışı Gramer kartı (6 bölümlü sıra, 84 orta seviye + 84 YDS özgün örneği, 87 tekil bağlaç/edat tanımı, doğal dille yazılmış Taktikler ve ÖSYM Tuzakları; kelime kartındaki tıklanabilir "Gramer" kutusundan doğrudan ilgili gramer kartına yönlendirme).
- Çalışma sonrası quiz 30 sorudur (10 TR→EN + 10 EN→TR + 10 Yazdırma; 3 ipucu kuralı: 1. ilk harf, 2-3. rastgele harf, 3 hak dolunca otomatik yanlış); Cümle Tamamlama soruları Sınavlar bölümünde ayrı sınav olarak yer alır.
- Room şema sürümü 7 (`MIGRATION_1_2`..`MIGRATION_6_7`), içerik sürümü (`CONTENT_VERSION`) 10. GitHub deposuna bağlı (`mkaycan/YDSKelime`).
- Android birim/geçiş/UI testleri, `test_merge.py` (2/2) ve `test_content.py` (17/17) geçiyor.
- Ayarlar DataStore'da: `theme`, `translation_view`, `study_size`, `reminder_times`, `reminders_on`, `reminder_asked`, `recent_exam_words`, `recent_yds_items`. İlerleme Room'da.
- İzinler yalnızca hatırlatma için: `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`. `INTERNET` izni yok.
- Açık konu: hatırlatma bildirimi ve çevrimdışı TTS gerçek telefonda henüz tam doğrulanmadı.

Kurallar:
- İlerlemeyi bozma. Şema değişirse migration yaz ve test et. `fallbackToDestructiveMigration` kullanma.
- `assets/words.json`, `assets/yds_exam.json` ve `assets/grammar_cards.json` dosyalarını elle düzenleme. Kaynakları `data/` altında değiştir (karşılıklar: `data/turkish_fix.txt`, eş anlamlılar: `data/synonyms.txt`, gramer: `data/grammar_cards.json`, satır altı çeviri: `data/gloss/interlinear.txt`, okunuş: `data/pronunciation_fix.txt`), sonra `python tools/build_words.py` çalıştır ve `CONTENT_VERSION` değerini artır; yoksa kurulu uygulama yeni içeriği almaz.
- Önce ilgili kodu oku ve kısa bir plan yaz, sonra uygula. Var olan altyapıyı yeniden kullan, kod tekrarı yapma.
- Pasif görünen her düğmenin nedeni ekranda yazsın.
- Davranış değişirse docs/ARCHITECTURE.md ve docs/PROMPT.md dosyalarını güncelle.
- Her yeni APK'da versionCode değerini artır.
- Uygulama çevrimdışı ve Türkçe kalsın, INTERNET izni eklenmesin. İstemediğim özelliği ekleme.
- İş bitince şunları çalıştır: `gradlew testDebugUnitTest lintDebug assembleDebug`, `python tools/test_merge.py`, `python tools/test_content.py`. APK yolunu ver. Telefonda denenmemiş olanı açıkça söyle.

Şimdi yapmanı istediğim:
[BURAYA YENİ İSTEĞİNİ YAZ]
```
