package com.example.manager

import android.app.Activity
import android.content.Context
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.io.IOException
import java.net.UnknownHostException
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * Authenticated Google account metadata persisted locally in encrypted storage.
 * Never stores passwords, 2FA/OTP codes, or private cryptographic keys.
 */
data class GoogleAccountSession(
    val accountId: String,
    val email: String,
    val displayName: String,
    val photoUrl: String? = null,
    val expiresAtMs: Long = 0L,
    val signedInAtMs: Long = System.currentTimeMillis()
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtMs > 0L && nowMs >= expiresAtMs
}

data class GoogleAuthUiState(
    val session: GoogleAccountSession? = null,
    val isBusy: Boolean = false,
    val isConfigured: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

sealed class GoogleAuthResult {
    data class Success(val session: GoogleAccountSession) : GoogleAuthResult()
    data class Cancelled(val messageRu: String) : GoogleAuthResult()
    data class Error(val messageRu: String) : GoogleAuthResult()
}

/**
 * Official Google Sign-In integration via Android Credential Manager.
 * Passkeys, 2FA, biometrics, device PIN, and hardware security keys are handled
 * natively by Google Play Services / Credential Manager — never simulated in-app.
 */
class GoogleAuthManager(
    private val context: Context,
    private val cryptoHelper: PasswordCryptoHelper,
    private val serverClientIdProvider: () -> String = { BuildConfig.GOOGLE_WEB_CLIENT_ID }
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<GoogleAuthUiState> = _state.asStateFlow()

    fun isConfigured(): Boolean = isValidClientId(serverClientIdProvider())

    fun refreshSessionState() {
        _state.value = loadInitialState()
    }

    fun clearMessages() {
        _state.value = _state.value.copy(statusMessage = null, errorMessage = null)
    }

    suspend fun signInWithGoogle(activity: Activity): GoogleAuthResult {
        val clientId = serverClientIdProvider().trim()
        if (!isValidClientId(clientId)) {
            val msg = "Вход через Google ещё не настроен: укажите OAuth Web Client ID в переменной GOOGLE_WEB_CLIENT_ID (Secrets / .env) и пересоберите APK."
            _state.value = _state.value.copy(
                isBusy = false,
                isConfigured = false,
                errorMessage = msg,
                statusMessage = null
            )
            return GoogleAuthResult.Error(msg)
        }

        _state.value = _state.value.copy(
            isBusy = true,
            isConfigured = true,
            errorMessage = null,
            statusMessage = "Открываем системное окно входа Google…"
        )

        return try {
            val nonce = generateNonce()
            val option = GetSignInWithGoogleOption.Builder(clientId)
                .setNonce(nonce)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()

            val credentialManager = CredentialManager.create(activity)
            val response = credentialManager.getCredential(
                context = activity,
                request = request
            )

            val cred = response.credential
            if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val msg = "Получен неподдерживаемый тип учётных данных Google. Повторите вход."
                _state.value = _state.value.copy(isBusy = false, errorMessage = msg, statusMessage = null)
                return GoogleAuthResult.Error(msg)
            }

            val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
            val claims = parseJwtClaims(googleCred.idToken)
            val expiresAtMs = claims.expiresAtEpochSec?.let { it * 1000L } ?: 0L
            if (expiresAtMs > 0L && System.currentTimeMillis() >= expiresAtMs) {
                val msg = "Сессия Google истекла. Пожалуйста, войдите снова."
                _state.value = _state.value.copy(isBusy = false, errorMessage = msg, statusMessage = null)
                return GoogleAuthResult.Error(msg)
            }

            val session = GoogleAccountSession(
                accountId = claims.subject ?: googleCred.id,
                email = claims.email ?: googleCred.id,
                displayName = googleCred.displayName
                    ?.takeIf { it.isNotBlank() }
                    ?: claims.name
                    ?: claims.email
                    ?: googleCred.id,
                photoUrl = googleCred.profilePictureUri?.toString() ?: claims.pictureUrl,
                expiresAtMs = expiresAtMs,
                signedInAtMs = System.currentTimeMillis()
            )
            saveSession(session)
            _state.value = GoogleAuthUiState(
                session = session,
                isBusy = false,
                isConfigured = true,
                statusMessage = "Вход выполнен через официальный Google Credential Manager (поддерживаются Passkeys и 2FA).",
                errorMessage = null
            )
            GoogleAuthResult.Success(session)
        } catch (t: Throwable) {
            val mapped = mapCredentialError(t)
            if (t is GetCredentialCancellationException) {
                _state.value = _state.value.copy(
                    isBusy = false,
                    statusMessage = mapped,
                    errorMessage = null
                )
                GoogleAuthResult.Cancelled(mapped)
            } else {
                _state.value = _state.value.copy(
                    isBusy = false,
                    errorMessage = mapped,
                    statusMessage = null
                )
                GoogleAuthResult.Error(mapped)
            }
        }
    }

    suspend fun signOut(activity: Activity? = null) {
        _state.value = _state.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
        runCatching {
            val targetCtx: Context = activity ?: context
            CredentialManager.create(targetCtx).clearCredentialState(ClearCredentialStateRequest())
        }.onFailure { err ->
            if (err !is ClearCredentialException) {
                // Ignore provider errors when clearing local session so sign-out always completes.
            }
        }
        clearSession()
        _state.value = GoogleAuthUiState(
            session = null,
            isBusy = false,
            isConfigured = isConfigured(),
            statusMessage = "Вы вышли из аккаунта Google на этом устройстве.",
            errorMessage = null
        )
    }

    internal fun saveSession(session: GoogleAccountSession) {
        val json = JSONObject().apply {
            put("accountId", session.accountId)
            put("email", session.email)
            put("displayName", session.displayName)
            put("photoUrl", session.photoUrl ?: JSONObject.NULL)
            put("expiresAtMs", session.expiresAtMs)
            put("signedInAtMs", session.signedInAtMs)
        }.toString()
        val encrypted = cryptoHelper.encrypt(json)
        prefs.edit().putString(KEY_ENCRYPTED_SESSION, encrypted).apply()
    }

    internal fun loadSession(): GoogleAccountSession? {
        val encrypted = prefs.getString(KEY_ENCRYPTED_SESSION, null).orEmpty()
        if (encrypted.isBlank()) return null
        val decrypted = cryptoHelper.decrypt(encrypted) ?: return null
        return runCatching {
            val obj = JSONObject(decrypted)
            GoogleAccountSession(
                accountId = obj.getString("accountId"),
                email = obj.getString("email"),
                displayName = obj.optString("displayName").ifBlank { obj.getString("email") },
                photoUrl = obj.optString("photoUrl").takeIf { it.isNotBlank() && it != "null" },
                expiresAtMs = obj.optLong("expiresAtMs", 0L),
                signedInAtMs = obj.optLong("signedInAtMs", 0L)
            )
        }.getOrNull()
    }

    internal fun clearSession() {
        prefs.edit().remove(KEY_ENCRYPTED_SESSION).apply()
    }

    private fun loadInitialState(): GoogleAuthUiState {
        val stored = loadSession()
        return if (stored != null && stored.isExpired()) {
            clearSession()
            GoogleAuthUiState(
                session = null,
                isBusy = false,
                isConfigured = isConfigured(),
                errorMessage = "Срок действия сессии Google истёк. Войдите снова."
            )
        } else {
            GoogleAuthUiState(
                session = stored,
                isBusy = false,
                isConfigured = isConfigured()
            )
        }
    }

    internal data class JwtClaims(
        val subject: String? = null,
        val email: String? = null,
        val name: String? = null,
        val pictureUrl: String? = null,
        val expiresAtEpochSec: Long? = null
    )

    companion object {
        private const val PREFS_NAME = "nexa_google_auth_prefs"
        private const val KEY_ENCRYPTED_SESSION = "encrypted_session_v1"

        internal fun isValidClientId(clientId: String): Boolean {
            val trimmed = clientId.trim()
            return trimmed.isNotBlank() &&
                !trimmed.startsWith("YOUR_") &&
                trimmed.endsWith(".apps.googleusercontent.com")
        }

        internal fun generateNonce(lengthBytes: Int = 24): String {
            val bytes = ByteArray(lengthBytes)
            SecureRandom().nextBytes(bytes)
            return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }

        internal fun parseJwtClaims(idToken: String): JwtClaims {
            val parts = idToken.split('.')
            if (parts.size < 2) return JwtClaims()
            return runCatching {
                val payloadJson = String(
                    Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                    Charsets.UTF_8
                )
                val obj = JSONObject(payloadJson)
                JwtClaims(
                    subject = obj.optString("sub").takeIf { it.isNotBlank() },
                    email = obj.optString("email").takeIf { it.isNotBlank() },
                    name = obj.optString("name").takeIf { it.isNotBlank() },
                    pictureUrl = obj.optString("picture").takeIf { it.isNotBlank() },
                    expiresAtEpochSec = if (obj.has("exp")) obj.optLong("exp") else null
                )
            }.getOrDefault(JwtClaims())
        }

        internal fun mapCredentialError(error: Throwable): String {
            return when (error) {
                is GetCredentialCancellationException ->
                    "Вход через Google отменён пользователем."
                is NoCredentialException ->
                    "На устройстве не найден доступный аккаунт Google или Passkey. Проверьте, выполнен ли вход в Google в настройках Android."
                is GetCredentialUnsupportedException ->
                    "Менеджер учётных данных или Passkeys не поддерживается на этом устройстве."
                is GetCredentialProviderConfigurationException ->
                    "Ошибка настройки провайдера входа Google (проверьте Google Play Services и OAuth Web Client ID)."
                is GoogleIdTokenParsingException ->
                    "Не удалось проверить ответ Google (некорректный токен входа). Повторите попытку."
                is UnknownHostException, is IOException ->
                    "Нет подключения к сети. Проверьте интернет-соединение и попробуйте снова."
                is GetCredentialException -> {
                    val lower = error.message.orEmpty().lowercase()
                    when {
                        "network" in lower || "offline" in lower || "timeout" in lower ->
                            "Сбой сети при входе через Google. Проверьте подключение и повторите."
                        "developer" in lower || "client" in lower || "sha" in lower || "10:" in lower ->
                            "Ошибка конфигурации OAuth (проверьте package name, SHA-1 и GOOGLE_WEB_CLIENT_ID)."
                        "reauth" in lower || "verification" in lower || "rejected" in lower || "denied" in lower ->
                            "Проверка безопасности Google (2FA / Passkey) не пройдена или отклонена."
                        else ->
                            "Не удалось выполнить вход через Google. Попробуйте ещё раз."
                    }
                }
                else -> "Не удалось выполнить вход через Google. Проверьте подключение и настройки аккаунта."
            }
        }
    }
}
