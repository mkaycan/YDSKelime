package com.ydskelime.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.sync.AuthOutcome
import com.ydskelime.app.data.sync.CloudSyncManager
import com.ydskelime.app.data.sync.GoogleSignInHelper
import com.ydskelime.app.data.sync.GoogleTokenResult
import com.ydskelime.app.domain.GuestQuotaState
import com.ydskelime.app.ui.theme.ActionColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private enum class AuthTab { SIGN_IN, SIGN_UP, RESET }

/**
 * Standart 4 renkli vektörel Google "G" logosu (harici ağ / görsel bağımlılığı olmadan).
 */
@Composable
fun GoogleLogoMark(modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.19f
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)
        // Kırmızı (üst)
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -140f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )
        // Sarı (sol)
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 155f,
            sweepAngle = 65f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )
        // Yeşil (alt)
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )
        // Mavi (sağ alt + yatay çizgi)
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -10f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt),
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.52f, size.height * 0.50f),
            end = Offset(size.width - inset, size.height * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Butt,
        )
    }
}

/**
 * Misafir kotası dolduğunda gösterilen ortak uyarı ve yönlendirme kartı.
 */
@Composable
fun GuestQuotaLimitCard(
    onOpenAuth: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                GuestQuotaState.LIMIT_REACHED_MESSAGE,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenAuth,
                    colors = ButtonDefaults.buttonColors(
                        ActionColor.NEW_STUDY.container,
                        ActionColor.NEW_STUDY.content,
                    ),
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                ) {
                    Text("Giriş / Kayıt Ol", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenAuth,
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                ) {
                    GoogleLogoMark(Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Google ile Devam", maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun AuthScreen(
    sync: CloudSyncManager,
    mandatory: Boolean = false,
    onBack: () -> Unit = {},
    onAuthenticated: () -> Unit = onBack,
    onContinueGuest: () -> Unit,
) {
    val state by sync.uiState.collectAsState(Dispatchers.Main.immediate)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(AuthTab.SIGN_IN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var googleBusy by remember { mutableStateOf(false) }
    var infoMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val anyBusy = busy || googleBusy

    Scaffold(
        topBar = {
            if (mandatory) {
                TopBar("YDS Mind — Giriş")
            } else {
                TopBar("Hesap ve Bulut Senkronizasyonu", onBack)
            }
        },
    ) { pad ->
        ResponsiveBox(Modifier.padding(pad)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        YdsMindHorizontalLogo(height = 46.dp)
                        Text(
                            "YDS Mind'a Hoş Geldin",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            "Ücretsiz hesapla tüm kelime, gramer ve 20/40/80 YDS denemelerine sınırsız eriş; telefonun ve Web arasında kaldığın yerden devam et. Misafir olarak yaptığın çalışmalar giriş yaptığında silinmeden hesabına aktarılır.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                if (!state.configured) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Bulut anahtarları henüz yapılandırılmamış (local.properties veya .env içine SUPABASE_URL, SUPABASE_ANON_KEY ve GOOGLE_WEB_CLIENT_ID eklenmelidir). Şimdilik aşağıdan Misafir Olarak Dene seçeneğini kullanabilirsin.",
                            Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // 1. Google ile Devam Et (Modern Android Credential Manager + Google ID)
                        OutlinedButton(
                            onClick = {
                                errorMsg = null
                                infoMsg = null
                                if (!state.configured) {
                                    errorMsg = "Bulut yapılandırması (SUPABASE_URL / SUPABASE_ANON_KEY) tanımlı değil."
                                    return@OutlinedButton
                                }
                                if (!state.isOnline) {
                                    errorMsg = "İnternet bağlantısı olmadan Google ile giriş yapılamaz."
                                    return@OutlinedButton
                                }
                                googleBusy = true
                                scope.launch {
                                    when (val tokenRes = GoogleSignInHelper.requestIdToken(context)) {
                                        is GoogleTokenResult.Token -> {
                                            when (val authRes = sync.signInWithGoogleIdToken(tokenRes.idToken, tokenRes.rawNonce)) {
                                                is AuthOutcome.Success -> onAuthenticated()
                                                is AuthOutcome.Info -> infoMsg = authRes.message
                                                is AuthOutcome.Failure -> errorMsg = authRes.error
                                            }
                                        }
                                        GoogleTokenResult.Cancelled -> {
                                            infoMsg = "Google ile giriş iptal edildi."
                                        }
                                        is GoogleTokenResult.Error -> {
                                            errorMsg = tokenRes.message
                                        }
                                    }
                                    googleBusy = false
                                }
                            },
                            enabled = !anyBusy && state.configured,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        ) {
                            if (googleBusy) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("Google ile bağlanılıyor…")
                            } else {
                                GoogleLogoMark()
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Google ile Devam Et",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Text(
                            "Ayrı kayıt gerekmez — Google hesabınızla tek tıkla doğrudan giriş yapın.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.configured && !state.googleConfigured) {
                            Text(
                                "Not: Google ile giriş için GOOGLE_WEB_CLIENT_ID eklenmelidir (docs/SYNC_SETUP.md).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HorizontalDivider(Modifier.weight(1f))
                            Text(
                                "veya e-posta ile",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            HorizontalDivider(Modifier.weight(1f))
                        }

                        // 2-4. E-posta/Şifre ile Giriş Yap, Kayıt Ol, Şifremi Unuttum
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                AuthTab.SIGN_IN to "Giriş Yap",
                                AuthTab.SIGN_UP to "Kayıt Ol",
                                AuthTab.RESET to "Şifremi Unuttum",
                            ).forEach { (t, label) ->
                                val selected = tab == t
                                Button(
                                    onClick = { tab = t; errorMsg = null; infoMsg = null },
                                    modifier = Modifier.weight(1f),
                                    colors = if (selected) {
                                        ButtonDefaults.buttonColors(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.onPrimary,
                                        )
                                    } else {
                                        ButtonDefaults.buttonColors(
                                            MaterialTheme.colorScheme.surfaceVariant,
                                            MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    },
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("E-posta") },
                            singleLine = true,
                            enabled = !anyBusy && state.configured,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (tab != AuthTab.RESET) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Şifre (en az 6 karakter)") },
                                singleLine = true,
                                enabled = !anyBusy && state.configured,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        errorMsg?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                        infoMsg?.let {
                            Text(
                                it,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }

                        Button(
                            onClick = {
                                errorMsg = null
                                infoMsg = null
                                if (email.isBlank()) {
                                    errorMsg = "Lütfen e-posta adresinizi yazın."
                                    return@Button
                                }
                                if (tab != AuthTab.RESET && password.length < 6) {
                                    errorMsg = "Şifre en az 6 karakter olmalıdır."
                                    return@Button
                                }
                                busy = true
                                scope.launch {
                                    val res = when (tab) {
                                        AuthTab.SIGN_IN -> sync.signIn(email, password)
                                        AuthTab.SIGN_UP -> sync.signUp(email, password)
                                        AuthTab.RESET -> sync.resetPassword(email)
                                    }
                                    busy = false
                                    when (res) {
                                        is AuthOutcome.Success -> onAuthenticated()
                                        is AuthOutcome.Info -> infoMsg = res.message
                                        is AuthOutcome.Failure -> errorMsg = res.error
                                    }
                                }
                            },
                            enabled = !anyBusy && state.configured,
                            colors = ButtonDefaults.buttonColors(
                                ActionColor.NEW_STUDY.container,
                                ActionColor.NEW_STUDY.content,
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        ) {
                            if (busy) {
                                CircularProgressIndicator(
                                    color = ActionColor.NEW_STUDY.content,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Text(
                                    when (tab) {
                                        AuthTab.SIGN_IN -> "E-posta ile Giriş Yap"
                                        AuthTab.SIGN_UP -> "Ücretsiz Kayıt Ol"
                                        AuthTab.RESET -> "Sıfırlama Bağlantısı Gönder"
                                    },
                                )
                            }
                        }
                    }
                }

                // 5. Misafir Olarak Dene (Sınırlı Erişim)
                AppCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = onContinueGuest,
                            enabled = !anyBusy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text(
                                "Misafir Olarak Dene (Sınırlı Erişim) →",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            "Misafir hakları: 3 kelime çalışması, 3 gramer çalışması, 1 adet 20 soruluk Mini deneme, 1 cümle tamamlama ve 1 yazma/dinleme sınavı. Ayarlarda yalnızca Kelime Bul aktiftir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
