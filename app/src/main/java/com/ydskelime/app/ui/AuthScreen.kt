package com.ydskelime.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ydskelime.app.data.sync.AuthOutcome
import com.ydskelime.app.data.sync.CloudSyncManager
import com.ydskelime.app.ui.theme.ActionColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private enum class AuthTab { SIGN_IN, SIGN_UP, RESET }

@Composable
fun AuthScreen(
    sync: CloudSyncManager,
    onBack: () -> Unit,
    onContinueGuest: () -> Unit,
) {
    val state by sync.uiState.collectAsState(Dispatchers.Main.immediate)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(AuthTab.SIGN_IN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var infoMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Scaffold(topBar = { TopBar("Hesap ve Bulut Senkronizasyonu", onBack) }) { pad ->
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
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Telefon ve Web Arasında Kaldığın Yerden Devam Et",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            "Giriş yaparsan kelime ilerlemen, gramer kartların, 20/40/80 deneme geçmişin ve tercihlerin cihazlar arasında otomatik eşitlenir. Mevcut yerel verilerin asla silinmez, güvenle birleştirilir.",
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
                            "Bulut anahtarları henüz yapılandırılmamış (local.properties içine SUPABASE_URL ve SUPABASE_ANON_KEY eklendiğinde giriş aktif olur). Şimdilik çevrimdışı misafir modunda tüm özellikleri kullanabilirsin.",
                            Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                AuthTab.SIGN_IN to "Giriş Yap",
                                AuthTab.SIGN_UP to "Kayıt Ol",
                                AuthTab.RESET to "Şifre Sıfırla",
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
                                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("E-posta") },
                            singleLine = true,
                            enabled = !busy && state.configured,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (tab != AuthTab.RESET) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Şifre (en az 6 karakter)") },
                                singleLine = true,
                                enabled = !busy && state.configured,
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
                                        is AuthOutcome.Success -> onBack()
                                        is AuthOutcome.Info -> infoMsg = res.message
                                        is AuthOutcome.Failure -> errorMsg = res.error
                                    }
                                }
                            },
                            enabled = !busy && state.configured,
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
                                )
                            } else {
                                Text(
                                    when (tab) {
                                        AuthTab.SIGN_IN -> "Giriş Yap ve Eşitle"
                                        AuthTab.SIGN_UP -> "Kayıt Ol"
                                        AuthTab.RESET -> "Sıfırlama Bağlantısı Gönder"
                                    },
                                )
                            }
                        }

                        val googleUrl = sync.googleOAuthUrl()
                        if (googleUrl != null && tab != AuthTab.RESET) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(googleUrl)))
                                    }
                                },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Text("Google ile Devam Et (Tarayıcı)")
                            }
                        }
                    }
                }

                TextButton(
                    onClick = onContinueGuest,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Misafir / Çevrimdışı Devam Et →")
                }
            }
        }
    }
}
