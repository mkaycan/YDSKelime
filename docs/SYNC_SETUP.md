# YDS Kelime — Bulut Senkronizasyonu ve Kimlik Doğrulama Kurulum Rehberi

Bu rehber, **YDS Kelime Android (APK)** ve **YDS Kelime Web (PWA)** uygulamalarının aynı **Supabase** projesi üzerinden kullanıcı girişi (Auth) ve çift yönlü ilerleme senkronizasyonu (Sync) yapabilmesi için gerekli tüm adımları sıralı olarak açıklar.

> **Önemli (Çevrimdışı Öncelikli Garanti):** Bu adımlar tamamlanmadan da her iki uygulama **%100 çevrimdışı / misafir modunda** sorunsuz çalışır. Bulut senkronizasyonu tamamen isteğe bağlıdır.

---

## 1. Supabase Projesini Hazırlama

Mevcut ortak YDS Kelime Supabase projenizi kullanabilir veya yeni bir proje açabilirsiniz:

1. [https://supabase.com/dashboard](https://supabase.com/dashboard) adresine giriş yapın.
2. Mevcut projenizi açın (veya **New Project** ile yeni bir proje oluşturup veritabanı şifresi ve yakın bir bölge — ör. *Central EU (Frankfurt)* — seçin).
3. Sol menüden **Project Settings → API** (veya **Data API**) sayfasını açın ve şu iki değeri not edin:
   - **Project URL:** `https://<proje-kimligi>.supabase.co`
   - **Publishable / anon key:** `sb_publishable_...` veya `eyJ...` (kesinlikle `service_role` anahtarını istemciye koymayın!)

---

## 2. Veritabanı Tablolarını ve RLS Güvenlik Kurallarını Oluşturma

Hem Android APK hem Web PWA aynı 6 senkronizasyon tablosunu kullanır (`sync_user_state`, `sync_word_progress`, `sync_grammar_progress`, `sync_grammar_quiz_results`, `sync_yds_exams`, `sync_quiz_results`). Her kullanıcı **Row Level Security (RLS)** ile yalnızca kendi `auth.uid()` verisine erişebilir.

1. Supabase panelinde sol menüden **SQL Editor** sekmesine geçin.
2. **New query** düğmesine tıklayın.
3. Depodaki şu dosyanın içeriğini eksiksiz kopyalayıp editöre yapıştırın:
   - `cross-platform/supabase/migrations/0004_unified_sync_schema.sql`
4. **Run** düğmesine basın ve *"Success. No rows returned"* çıktısını görün. (Betik *idempotent* tasarlanmıştır; yanlışlıkla tekrar çalıştırılsa bile mevcut verilere zarar vermez.)
5. Doğrulama için **Table Editor** ekranında şu 6 tablonun oluştuğunu ve yanlarında kilit (**RLS Enabled**) simgesi olduğunu kontrol edin:
   - `sync_user_state`
   - `sync_word_progress`
   - `sync_grammar_progress`
   - `sync_grammar_quiz_results`
   - `sync_yds_exams`
   - `sync_quiz_results`

---

## 3. Kimlik Doğrulama (Authentication) Ayarları

### A. E-posta & Şifre ile Giriş (Zorunlu)
1. Supabase panelinde **Authentication → Providers → Email** bölümünü açın.
2. **Enable Email provider** seçeneğinin açık olduğundan emin olun.
3. İsterseniz geliştirme sırasında hızlı test için **Confirm email** seçeneğini geçici olarak kapatabilir veya e-posta doğrulama linkiyle devam edebilirsiniz.

### B. Yönlendirme Adresleri (Redirect URLs)
Şifre sıfırlama ve Google ile girişin çalışması için **Authentication → URL Configuration** ekranında:
- **Site URL:** canlı web adresiniz (ör. `https://yds-kelime-sepia.vercel.app` veya yerelde `http://localhost:5173`)
- **Redirect URLs** listesine aşağıdakileri ekleyin:
  - `http://localhost:5173`
  - `http://localhost:5173/**`
  - `https://<web-alan-adiniz>/**`
  - `ydskelime://auth-callback` *(Android uygulaması için)*

### C. "Google ile Devam Et" Kurulumu (Google Cloud Console + Supabase + Android SHA-1/SHA-256)

Hem **Android APK** (`Credential Manager` + Google ID) hem de **Web PWA** (`signInWithOAuth`) tek bir Google Cloud projesini ve aynı Supabase projesi üzerinden ortak `userId` kimliğini kullanır:

#### 1. Android SHA-1 ve SHA-256 Parmak İzlerini Alma
Android Google girişi için debug (ve yayınlayacaksanız release) keystore parmak izlerini alın:

```powershell
Set-Location "D:\Mustafa Kemal AYCAN\YDSKelime"
.\gradlew.bat signingReport
```
*(Alternatif olarak doğrudan `keytool -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android` komutunu kullanabilirsiniz.)*

Çıktıdaki `Variant: debug` altındaki **`SHA1`** ve **`SHA-256`** değerlerini kopyalayın (**asla Git deposuna kaydetmeyin**).

#### 2. Google Cloud Console'da OAuth İstemcilerini Oluşturma
1. [Google Cloud Console → APIs & Services → Credentials](https://console.cloud.google.com/apis/credentials) ekranını açın ve **OAuth consent screen** (External / Harici) yapılandırmasını tamamlayın (`email`, `profile`, `openid` kapsamları).
2. **Create Credentials → OAuth client ID → Web application** oluşturun:
   - **Authorized JavaScript origins:**
     - `http://localhost:5173`
     - `https://<canli-web-alan-adiniz>` *(ör. `https://yds-kelime-sepia.vercel.app`)*
   - **Authorized redirect URIs:**
     - `https://<proje-kimligi>.supabase.co/auth/v1/callback`
   - Oluşan **Web Client ID** (`...apps.googleusercontent.com`) ve **Client Secret** değerlerini kopyalayın.
3. **Create Credentials → OAuth client ID → Android** oluşturun:
   - **Package name:** `com.ydskelime.app`
   - **SHA-1 certificate fingerprint:** 1. adımda aldığınız Debug (ve release için ikinci bir istemcide Release) SHA-1 değeri.
   - *(İsterseniz Google Play App Signing kullanırken Play Console'daki SHA-1/SHA-256 değerini de ayrı bir Android istemcisi olarak ekleyin.)*

#### 3. Supabase Panelinde Google Provider'ı Etkinleştirme
1. Supabase panelinde **Authentication → Providers → Google** bölümünü açın ve etkinleştirin.
2. **Client ID** alanına 2. adımda oluşturduğunuz **Web Client ID** değerini, **Client Secret** alanına **Web Client Secret** değerini yapıştırın.
3. **Authorized Client IDs** alanına hem **Web Client ID** hem de (gerekirse) **Android Client ID** değerlerini virgülle ayırarak ekleyin.
4. **Skip nonce checks** seçeneğini **kapalı** bırakabilirsiniz (Android `GoogleSignInHelper` standart SHA-256 nonce üretip doğrulama için gönderir).
5. **Authentication → URL Configuration → Redirect URLs** altında `http://localhost:5173`, `http://localhost:5173/**` ve canlı Web alan adınızın (`https://<alan-adiniz>/**`) tanımlı olduğundan emin olun.

---

## 4. Anahtarları Yerel Dosyalara Ekleme (Gizlilik Korumalı)

> **Güvenlik Kuralı:** Gerçek API anahtarları **asla** Git deposuna eklenmez. `.env`, `.env.*`, `local.properties` ve `google-services.json` dosyaları her iki projenin `.gitignore` dosyasında korunur.

### A. Android Uygulaması (`D:\Mustafa Kemal AYCAN\YDSKelime`)
Proje kökündeki `local.properties` dosyasına (veya proje kökündeki `.env` dosyasına) aşağıdaki satırları ekleyin:

```properties
SUPABASE_URL=https://<proje-kimligi>.supabase.co
SUPABASE_ANON_KEY=<sb_publishable_veya_anon_key>
GOOGLE_WEB_CLIENT_ID=<web-oauth-client-id>.apps.googleusercontent.com
```

> Referans şablonu: `.env.example` dosyasına bakabilirsiniz. `GOOGLE_WEB_CLIENT_ID` **Android** Client ID değil, Google Cloud Console'daki **Web application** Client ID olmalıdır (Credential Manager bu ID üzerinden Supabase'in doğruladığı `id_token` üretir).

Ardından APK'yı yeniden derleyin:
```powershell
.\gradlew.bat assembleDebug
```

### B. Web Uygulaması (`D:\Mustafa Kemal AYCAN\YDSKelime-Web`)
`.env.example` dosyasını `.env` adıyla kopyalayıp kendi anahtarlarınızı yazın:

```env
VITE_SUPABASE_URL=https://<proje-kimligi>.supabase.co
VITE_SUPABASE_ANON_KEY=<sb_publishable_veya_anon_key>
```

Web sunucusunu yeniden başlatın veya üretim derlemesi alın:
```powershell
npm run dev
# veya üretim için:
npm run build
```

> **Vercel'de Yayınlarken:** Vercel Project Settings → **Environment Variables** bölümüne `VITE_SUPABASE_URL` ve `VITE_SUPABASE_ANON_KEY` değişkenlerini ekleyip yeniden deploy edin.

---

## 5. Çalışma ve Birleştirme (Merge) Doğrulama Adımları

1. **Misafir / Çevrimdışı Çalışma:** Giriş yapmadan 1 çalışma seti tamamlayın veya birkaç kelimeyi favoriye ekleyin. İnterneti kapatsanız bile tüm özelliklerin çalıştığını doğrulayın.
2. **İlk Giriş Birleştirmesi (Veri Kaybı Yok):** Ayarlar → **Hesap ve Bulut Senkronizasyonu** → **Giriş Yap / Kayıt Ol** ekranından hesabınızla giriş yapın.
   - Yerel cihazda çalıştığınız kelimeler, gramer kartları ve geçmiş deneme sınavları **silinmeden** bulutla birleştirilir.
   - Çakışma kuralları:
     - `studied` / gramer `completed`: mantıksal **OR** (çalışılan hiçbir veri kaybolmaz)
     - `timesCorrect`, `timesWrong`, `completedStudies`, `lastMandatoryExamMilestone`: **max(yerel, bulut)**
     - `isFavorite`, `inReviewList`, `isStuck`, tema / çeviri görünümü / hatırlatmalar: **`updatedAt` son yazan kazanır (Last-Write-Wins)**
     - Deneme sınavları ve quiz geçmişi: **`clientId` bazlı tekrarsız birleşim (union)**
3. **Platformlar Arası Devam:** Telefondan (APK) çalıştığınız kelime ve gramer kartlarını kaydedin; Web'de aynı hesapla giriş yaptığınızda kaldığınız yerden devam ettiğinizi doğrulayın.
4. **Çevrimdışı → Çevrimiçi Senkronizasyon:** Web'de veya APK'da interneti kapatıp bir kelimeyi favoriye ekleyin veya quiz çözün (`"Çevrimdışı mod — bağlantı gelince eşitlenecek"` uyarısını görün). İnterneti yeniden açtığınızda bekleyen değişikliklerin arka planda otomatik eşitlendiğini doğrulayın.
