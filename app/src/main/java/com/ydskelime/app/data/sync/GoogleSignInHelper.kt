package com.ydskelime.app.data.sync

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.ydskelime.app.BuildConfig
import java.security.MessageDigest
import java.util.UUID

sealed interface GoogleTokenResult {
    data class Token(val idToken: String, val rawNonce: String) : GoogleTokenResult
    data object Cancelled : GoogleTokenResult
    data class Error(val message: String) : GoogleTokenResult
}

/**
 * Modern Android Credential Manager + Google ID ile tek tıkla "Google ile Devam Et" yardımcısı.
 * İptal, ağ hatası, eksik yapılandırma veya hesap yokluğu durumlarında asla çökmez; sade Türkçe mesaj döner.
 */
object GoogleSignInHelper {

    fun isConfigured(webClientId: String = BuildConfig.GOOGLE_WEB_CLIENT_ID): Boolean =
        webClientId.isNotBlank() && !webClientId.startsWith("ORNEK_")

    suspend fun requestIdToken(
        context: Context,
        webClientId: String = BuildConfig.GOOGLE_WEB_CLIENT_ID,
    ): GoogleTokenResult {
        if (!isConfigured(webClientId)) {
            return GoogleTokenResult.Error(
                "Google ile giriş henüz yapılandırılmamış (GOOGLE_WEB_CLIENT_ID eksik). Kurulum için docs/SYNC_SETUP.md rehberine bakın.",
            )
        }
        val activity = context.findActivity()
            ?: return GoogleTokenResult.Error("Google giriş penceresi başlatılamadı. Lütfen tekrar deneyin.")

        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = sha256Hex(rawNonce)

        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .setNonce(hashedNonce)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val credentialManager = CredentialManager.create(activity)
            val response = credentialManager.getCredential(activity, request)
            val cred = response.credential

            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                if (googleCred.idToken.isBlank()) {
                    GoogleTokenResult.Error("Google kimlik belirteci alınamadı. Lütfen tekrar deneyin.")
                } else {
                    GoogleTokenResult.Token(googleCred.idToken, rawNonce)
                }
            } else {
                GoogleTokenResult.Error("Beklenmeyen kimlik bilgisi türü alındı.")
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleTokenResult.Cancelled
        } catch (_: NoCredentialException) {
            GoogleTokenResult.Error(
                "Bu cihazda kullanılabilir bir Google hesabı bulunamadı. Cihaz ayarlarından Google hesabı ekleyebilir veya E-posta/Şifre ile giriş yapabilirsiniz.",
            )
        } catch (_: GoogleIdTokenParsingException) {
            GoogleTokenResult.Error("Google kimlik yanıtı okunamadı. Lütfen tekrar deneyin.")
        } catch (e: GetCredentialException) {
            val detail = e.errorMessage?.toString().orEmpty()
            val msg = when {
                detail.contains("network", ignoreCase = true) || detail.contains("offline", ignoreCase = true) ->
                    "İnternet bağlantısı olmadan Google ile giriş yapılamaz."
                detail.contains("developer", ignoreCase = true) || detail.contains("10:") ->
                    "Google OAuth SHA-1 / Client ID eşleşmesi doğrulanamadı (docs/SYNC_SETUP.md)."
                else -> "Google ile giriş tamamlanamadı. Lütfen internet bağlantınızı kontrol edip tekrar deneyin."
            }
            GoogleTokenResult.Error(msg)
        } catch (_: Throwable) {
            GoogleTokenResult.Error("Google ile giriş bu cihazda başlatılamadı. E-posta/Şifre ile giriş yapabilirsiniz.")
        }
    }

    private fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
