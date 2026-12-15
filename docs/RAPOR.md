# Birleştirme raporu ve kontrol listesi (v3.1)

## Birleştirme

| PDF | Girdi | Tekil kelime | Yeni | Zaten vardı | PDF içinde tekrar |
|---|---|---|---|---|---|
| zafer (ilk liste) | 1124 | 1124 | 0 | 1124 | 0 |
| YDS_1000 | 1124 | 1115 | 938 | 177 | 9 |
| 60 gün | 1340 | 1257 | 698 | 559 | 83 |

Toplam: 1124 → 2760 kelime (276 çalışma).

## Çalışma sırası: ilk 1000 kelime (TAHMİNİ)

Elde ölçülmüş, güvenilir bir YDS sıklık verisi yok. Sıra (`frequency_rank`) bir **tahmindir**, istatistik değildir:

1. Birden fazla PDF listesinde geçen 642 kelime en başta: 3 listede geçen 94, sonra 2 listede geçen 548 kelime.
2. Kalan 358 yer: tek listede geçenlerden, YDS ve akademik İngilizcede sık kullanıldığı değerlendirilenler
   (`data/frequency_estimate.txt`; bu liste elle yapılmış bir değerlendirmedir).
3. Eşitlikte kelimenin PDF metinlerinde kaç kez geçtiğine bakılır (`data/pdf_counts.json`).

Havuzda 2760 kelime var; 1000 kelime doldu, kalan 1760 kelime bunlardan sonra gelir. Hiçbir kelime silinmedi.
Çalışılmış kelimelerin yeri değişmez; yeni sıra yalnızca çalışılmamış kelimelere uygulanır.

## Türkçe okunuş (`pronunciation_tr`)

* PDF'den gelen 1124 okunuş değiştirilmedi. Boş olan 1636 kelime dolduruldu.
* Yeni okunuşlar Amerikan telaffuzunun ses birimlerinden (`data/phonemes.tsv`) tek bir kuralla Türkçe harflere çevrildi
  (`tools/pronounce.py`); elle düzeltilenler `data/pronunciation_fix.txt` dosyasındadır.
* PDF'deki okunuşlar başka bir yazım alışkanlığıyla yazıldığı için iki grup arasında küçük farklar olabilir.

## Kontrol edilecek kelimeler (needs_review: 0)

v3'te 70 kelime kontrol bekliyordu; v3.1'de hepsi ele alındı. Bunların 66'sının karşılığı PDF'dekinden
farklı; aşağıdaki tabloda, önceden düzeltilmiş 4 dizgi hatasıyla (2064, 2155, 2484, 2523) birlikte 70 satır var.
Karşılıklar PDF'lerden değil, sözcüğün genel kullanımına ve örnek cümlesine göre **Claude tarafından** yazıldı;
basılı bir sözlükle karşılaştırılmadı. Beğenmediğin satırı `data/turkish_fix.txt` içinde değiştirip
`python tools/build_words.py` çalıştırman yeterli.

Karşılığı doğru bulunup yalnızca uyarısı kaldırılanlar: seal (869), reminiscent (2400), look up to (2640).
"turn back on" (2631) yazımı "turn one's back on" olarak düzeltildi.

Aynı turda satır altı çeviride düzeltilenler: "There is / was (no)" artık tek sütun (var, yok, vardı, yoktu);
cümle başındaki özel adlar büyük harfle (Türkiye, İngilizce …); yaş bildiren "old" = yaşında.

| id | Kelime | PDF'deki karşılık | Yeni karşılık | Neden |
|---|---|---|---|---|
| 196 | co | Beraber (Co-Operate, Co-Education) | Birlikte, Ortak (ön ek: co-operate, co-education) | Bağımsız kelime değil, ön ek olduğu belirtildi. |
| 225 | concept | Kavram, Genel Fikir, Düşünce, Anlayış The concept of freedom differs from culture to culture. (Özgürlük kavramı kültürden kültüre değişir.) | Kavram, Genel Fikir, Düşünce, Anlayış | PDF'de Türkçe sütununa örnek cümle karışmıştı. |
| 374 | estate | 1) Steyşın Araba 2) Mal, Mülk, Arsa | 1) Mal, Mülk, Arazi 2) Steyşın Araba (estate car) | Asıl anlam başa alındı; 'steyşın' yalnız 'estate car' kalıbındadır. |
| 615 | mate | Arkadaş | Arkadaş, Eş | Cümledeki 'eş' anlamı eklendi. |
| 713 | patron | 1) Destekleyici Kişi 2) Devamlı Müşteri | 1) Destekleyici Kişi, Hami 2) Devamlı Müşteri | Cümledeki 'hami' anlamı eklendi. |
| 740 | pinch | Çimdiklemek, Sıkıştırmak (Kapıya Vb.) | 1) Çimdiklemek, Sıkıştırmak (Kapıya Vb.) 2) Tutam | Cümledeki 'tutam' anlamı eklendi. |
| 756 | power-house | 1) Elektrik Santrali 2) Olağanüstü Enerjiye Sahip Şey | 1) Elektrik Santrali 2) Güç Merkezi, Olağanüstü Enerjiye Sahip Şey | Cümledeki 'güç merkezi' anlamı eklendi. |
| 771 | proportion | Orantı | Oran, Orantı, Kısım | 'Oran' ve cümledeki 'kısım' anlamı eklendi. |
| 777 | publicity | İlan, Reklam, Yayınlama | Tanıtım, Reklam, Kamuoyunun İlgisi | 'Yayınlama' yanlıştı; cümledeki anlam eklendi. |
| 798 | reconcile | Uzlaştırmak, Barıştırmak | Uzlaştırmak, Barıştırmak, Bağdaştırmak | Cümledeki 'bağdaştırmak' anlamı eklendi. |
| 844 | saloon | 1) Saloon Car = Normal Araba 2) Salon 3) Gemi Salonu | 1) Salon 2) Gemi Salonu 3) Normal Araba, Sedan (saloon car) | PDF'de karşılığa İngilizce karışmıştı; asıl anlam başa alındı. |
| 867 | scramble | 1) Çırpmak 2) Hızlı Hareket Veya Tırmanış | 1) Çırpmak 2) Hızla Hareket Etmek, Tırmanmak 3) Kapmak İçin Yarışmak | Cümledeki anlam eklendi, fiil biçimine getirildi. |
| 928 | spill | Dökmek, Saçmak (Sıvı) | 1) Dökmek, Saçmak (Sıvı) 2) Dökülme, Sızıntı | Cümledeki isim anlamı eklendi. |
| 1014 | third | Üçüncü | 1) Üçüncü 2) Üçte Bir | Cümledeki 'üçte bir' anlamı eklendi. |
| 1066 | V.I.P. | (Very Important Person), Çok Önemli Kişi | Çok Önemli Kişi (Very Important Person) | Türkçe karşılık başa alındı. |
| 1336 | identify | tanımlamak, belirlemek | tanımlamak, belirlemek, teşhis etmek | Cümledeki anlam eklendi. |
| 1734 | vigorous | güçlü, dinç | güçlü, dinç, yoğun | Cümledeki anlam eklendi. |
| 1959 | albeit | -e rağmen (kısa yapı) | her ne kadar … olsa da, -e rağmen | 'Albeit' bağlaçtır. |
| 2064 | deception | Aldat(n)ma, hilekarlık, dolandırma. | Aldat(n)ma, hilekarlık, dolandırma | PDF'de dizgi bozukluğu. |
| 2111 | assault | Saldırı | Saldırı, saldırmak | Fiil anlamı eklendi. |
| 2120 | forgery | Sahte, sahtekarlık | Sahtecilik, sahte eser, sahte belge | Sözcük isimdir; 'sahte' sıfatı yanlıştı. |
| 2121 | erudite | Bilgili, detaylı, iyi | Çok bilgili, bilgi dolu | 'Detaylı' ve 'iyi' yanlıştı. |
| 2132 | discreet | Ayrı, belirgin, akıllı, gizli | Ağzı sıkı, sağduyulu, ölçülü | 'Ayrı, belirgin' aslında 'discrete' sözcüğünün anlamıdır. |
| 2143 | accustomed to | Alışkın olmak, alıştırmak | -e alışkın, -e alışık | Sözcük sıfattır; fiil karşılığı yanlıştı. |
| 2152 | guilt | Suç | Suçluluk, suçluluk duygusu | 'Suç' = crime. |
| 2155 | repeal | (Yasayı) yürülükten kaldırmak, iptal etmek | (Yasayı) yürürlükten kaldırmak, iptal etmek | PDF'de dizgi bozukluğu. |
| 2165 | delusion | Yanılma, hile, aldatma | Sanrı, kuruntu, yanılgı | 'Hile, aldatma' yanlıştı. |
| 2169 | withhold | Tutmak, vermemek, korumak, saklamak | Vermemek, alıkoymak, saklamak | 'Korumak' yanlıştı; yazım da 'withhold' olarak düzeltildi. |
| 2203 | raise | Artırmak, yükselmek, gündeme getirmek | Artırmak, yükseltmek, gündeme getirmek | 'Yükselmek' = rise; 'raise' geçişlidir. |
| 2217 | evasive | Kaçamaklı, kaçamak hareket | Kaçamak, kaçamaklı | Sözcük sıfattır; 'kaçamak hareket' yanlıştı. |
| 2245 | range from … to | Arasında farklılık göstermek | … ile … arasında değişmek | Kalıbın tam karşılığı yazıldı. |
| 2273 | circumstantial | İkinci derecede, durumla ilgili, ayrıntılı | Dolaylı, ikinci derecede, koşullara bağlı | Cümledeki 'dolaylı (kanıt)' anlamı eklendi. |
| 2310 | greed | Açgözlü, doyumsuz | Açgözlülük, doyumsuzluk | Sözcük isimdir; 'açgözlü' = greedy. |
| 2369 | moody | Sinirli, asabi | Ruh hâli sık değişen, huysuz | 'Sinirli, asabi' tam karşılık değildi. |
| 2408 | conspiracy | Entrika, söylenti, komplo | Komplo, entrika, gizli anlaşma | 'Söylenti' yanlıştı. |
| 2417 | subject to | Maruz kalmak | -e tabi, -e maruz | Sözcük sıfattır; cümledeki 'tabi' anlamı eklendi. |
| 2424 | exhort | Tavsiye etmek, uyarmak | Israrla öğütlemek, teşvik etmek | 'Uyarmak' yanlıştı. |
| 2439 | flatter | Övmek, övünmek | Pohpohlamak, iltifat etmek, övmek | 'Övünmek' yanlıştı. |
| 2444 | dispense | vazgeçmek, -den kurtulmak, -sız yapmak | 1) Dağıtmak, vermek (ilaç vb.) 2) Vazgeçmek, -sız yapmak (dispense with) | PDF'deki anlamlar yalnız 'dispense with' kalıbınındır. |
| 2474 | goods | Mal, mülk, eşya | Mal, ticari eşya | 'Mülk' = property. |
| 2484 | admonish | Azarlamak. | Azarlamak | PDF'de dizgi bozukluğu. |
| 2494 | favorable | Elverişli, uygun | Elverişli, uygun, olumlu | Cümledeki 'olumlu' anlamı eklendi. |
| 2497 | staggering | Şaşırtıcı, hayret veren, yavaş ilerleyen | Şaşırtıcı, hayret verici | 'Yavaş ilerleyen' yanlıştı. |
| 2512 | eject | Çıkartmak | Çıkarmak, dışarı atmak, (uçaktan) atlamak | Cümledeki anlam eklendi. |
| 2518 | strata | Tabaka 7Örnek Cümle : The report shows that drugs have penetrated every stratum of American society. | Tabakalar, katmanlar | PDF'de örnek cümle karışmıştı; 'strata' çoğuldur (tekili 'stratum'). |
| 2523 | retaliate | Missillemede bulunmak, karşılık vermek | Misillemede bulunmak, karşılık vermek | PDF'de dizgi bozukluğu. |
| 2537 | indulge | Kendini kaptırmak, müptela olmak | Kendini kaptırmak, şımartmak | Cümledeki anlam eklendi; 'müptela olmak' yanlıştı. |
| 2538 | fraction | Küçük parça, kesir. | Küçük parça, küçük bölüm, kesir | PDF'de dizgi bozukluğu; örnek cümledeki anlam eklendi. |
| 2565 | grief | Üzüntü, kader | Derin üzüntü, keder | PDF'deki 'kader' dizgi hatasıydı. |
| 2579 | inept | Uygunsuz, yakışıksız, yersiz, beceriksiz, hünersiz | Beceriksiz, hünersiz | 'Uygunsuz, yakışıksız, yersiz' bu sözcüğün asıl anlamı değildir. |
| 2597 | subversive | İsyankar | Yıkıcı, bozguncu | 'İsyankar' = rebellious. |
| 2609 | pretend | İnandırmak, … izlemini/intibaını vermek | Gibi yapmak, rol yapmak, … izlenimini vermek | 'İnandırmak' yanlıştı. |
| 2611 | abusively | Kabaca, fesatlıkla | Hakaret ederek, kaba bir şekilde | 'Fesatlıkla' yanlıştı. |
| 2612 | coincidentally | Tesadüfen, şans eseri olarak, aynı anda olan | Tesadüfen, şans eseri | Sözcük zarftır; 'aynı anda olan' yanlıştı. |
| 2617 | respectively | Ardı ardına, sırasıyla | Sırasıyla | 'Ardı ardına' = successively. |
| 2638 | turn over | teslim etmek, ciro yapmak | teslim etmek, devretmek, çevirmek, ciro yapmak | Yaygın anlamlar eklendi. |
| 2656 | sign off | bitirmek, feshetmek | bitirmek, sonlandırmak (yayını, mektubu) | 'Feshetmek' yanlıştı. |
| 2663 | look out | dikkat çekmek, dikkatli olmak | dikkat etmek, dikkatli olmak | 'Dikkat çekmek' yanlıştı. |
| 2673 | stop short of | birdenbire durmak | -e kadar gitmemek, … yapmanın eşiğinden dönmek | 'Birdenbire durmak' = stop short. |
| 2682 | kick around | dövmek, aylaklık etmek | vurup oynamak, aylaklık etmek, tartışmak (fikir) | 'Dövmek' tam karşılık değildi; cümledeki anlam eklendi. |
| 2685 | cut across | kestirmeden gitmek | kestirmeden gitmek, aşmak (sınırları) | Cümledeki 'aşmak' anlamı eklendi. |
| 2707 | pick up | bir şeyi / birini almak | almak, yerden kaldırmak, öğrenmek | Yaygın anlamlar eklendi. |
| 2724 | favorably | uygun olarak, tercihen | olumlu biçimde, lehte | 'Tercihen' = preferably. |
| 2740 | requisite | gereklilik, koşul | gereklilik, koşul, gerekli | Sıfat anlamı eklendi. |
| 2741 | entitled | yetkili | -e hakkı olan, hak sahibi | 'Yetkili' = authorised. |
| 2743 | comparatively | nispeten, oldukçai kıyaslayarak | nispeten, oldukça, kıyaslayarak | PDF'deki 'oldukçai' dizgi hatası. |
| 2750 | look up | yukarıya bakmak, görmeye çalışmak | yukarıya bakmak, (sözlükte) aramak | En yaygın anlam eklendi; 'görmeye çalışmak' yanlıştı. |
| 2751 | bring back | hatırlamak | geri getirmek, hatırlatmak | 'Hatırlamak' = remember. |
| 2754 | fulfilment | yapma, yerine getirme | yerine getirme, gerçekleşme | Cümledeki anlam eklendi. |
| 2756 | hectic | telaşlı, sık tekrar eden | çok yoğun, telaşlı | 'Sık tekrar eden' yanlıştı. |
