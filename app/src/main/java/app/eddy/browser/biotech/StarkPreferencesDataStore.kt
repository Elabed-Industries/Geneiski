package app.eddy.browser.biotech

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.eddy.browser.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

val Context.starkPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "stark_biogen_datastore",
)

enum class StarkPrefToggle {
    AUTO_CONNECTOR_DISCOVERY,
    SHOW_HIDDEN_CONNECTORS,
    RAG_ONLY_MODE,
    PREFER_DEVICE_SHELL,
    ENABLE_GENE_AI_STREAMING,
}

data class ConnectivityCheckResult(
    val reachable: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val message: String,
)

data class StarkUserPreferences(
    val backendUrl: String = DEFAULT_BACKEND_URL,
    val backendApiKey: String = "",
    val bearerToken: String = "",
    val userEmail: String = "",
    val themeModeId: String = "light",
    val autoConnectorDiscovery: Boolean = false,
    val showHiddenConnectors: Boolean = false,
    val ragOnlyMode: Boolean = false,
    val preferDeviceShell: Boolean = true,
    val enableGeneAiStreaming: Boolean = true,
) {
    val hasCredentials: Boolean
        get() = backendApiKey.isNotBlank() || bearerToken.isNotBlank()

    companion object {
        val DEFAULT_BACKEND_URL: String =
            BuildConfig.STARK_BACKEND_URL.ifBlank { "http://10.0.2.2:8000" }.trimEnd('/')
    }
}

object StarkBackendHealthChecker {
    suspend fun checkBackendHealth(prefs: StarkUserPreferences): ConnectivityCheckResult =
        withContext(Dispatchers.IO) {
            val base = prefs.backendUrl.trim().trimEnd('/')
            if (!StarkUrlValidator.isValidHttpUrl(base)) {
                return@withContext ConnectivityCheckResult(false, 0, 0L, "Invalid URL")
            }
            val start = System.currentTimeMillis()
            runCatching {
                val conn = (URL("$base/health").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6_000
                    readTimeout = 6_000
                    if (prefs.backendApiKey.isNotBlank()) setRequestProperty("X-Stark-Api-Key", prefs.backendApiKey)
                    if (prefs.bearerToken.isNotBlank()) setRequestProperty("Authorization", "Bearer ${prefs.bearerToken}")
                }
                val code = conn.responseCode
                val latency = System.currentTimeMillis() - start
                conn.disconnect()
                ConnectivityCheckResult(
                    reachable = code in 200..399,
                    statusCode = code,
                    latencyMs = latency,
                    message = if (code in 200..399) "Online · HTTP $code (${latency}ms)" else "HTTP $code (${latency}ms)",
                )
            }.getOrElse { err ->
                val latency = System.currentTimeMillis() - start
                ConnectivityCheckResult(false, 0, latency, err.message ?: "Unreachable")
            }
        }
}

object StarkUrlValidator {
    fun isValidHttpUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return@runCatching false
            if (scheme != "http" && scheme != "https") return@runCatching false
            val host = uri.host ?: return@runCatching false
            host.isNotBlank() && !host.contains("..")
        }.getOrDefault(false)
    }

    fun isValidEndpointPath(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.contains("://") || trimmed.any { it.isWhitespace() }) return false
        return trimmed.startsWith("/") && !trimmed.contains("..")
    }

    fun normalizeBaseUrl(raw: String): String = raw.trim().trimEnd('/')
}

/**
 * Android Keystore AES-256-GCM wrapper for encrypting stored API keys & bearer tokens.
 * Uses an "enc_v1:<ivB64>:<ctB64>" envelope so legacy plaintext entries still read gracefully.
 */
object StarkKeystoreCrypto {
    private const val TAG = "StarkKeystoreCrypto"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "stark_biogen_prefs_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    const val ENVELOPE_PREFIX = "enc_v1:"

    fun isEncryptedEnvelope(value: String): Boolean = value.startsWith(ENVELOPE_PREFIX)

    fun needsMigration(value: String): Boolean = value.isNotBlank() && !isEncryptedEnvelope(value)

    fun encrypt(plaintext: String): String {
        val clean = plaintext.trim()
        if (clean.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val ct = Base64.encodeToString(cipher.doFinal(clean.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
            "$ENVELOPE_PREFIX$iv:$ct"
        }.getOrElse { err ->
            Log.w(TAG, "Keystore encryption failed (${err.javaClass.simpleName}); credential not saved")
            ""
        }
    }

    fun decrypt(stored: String): String {
        if (stored.isBlank()) return ""
        if (!isEncryptedEnvelope(stored)) return stored
        val parts = stored.removePrefix(ENVELOPE_PREFIX).split(':', limit = 2)
        if (parts.size != 2) return ""
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrElse { err ->
            Log.w(TAG, "Keystore decryption failed (${err.javaClass.simpleName}); returning empty credential")
            ""
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}

class StarkPreferencesRepository(private val context: Context) {

    private object Keys {
        val BACKEND_URL = stringPreferencesKey("backend_url")
        val BACKEND_API_KEY = stringPreferencesKey("backend_api_key")
        val BEARER_TOKEN = stringPreferencesKey("bearer_token")
        val USER_EMAIL = stringPreferencesKey("user_email")

        val THEME_MODE_ID = stringPreferencesKey("theme_mode_id")
        val AUTO_CONNECTOR_DISCOVERY = booleanPreferencesKey("auto_connector_discovery")
        val SHOW_HIDDEN_CONNECTORS = booleanPreferencesKey("show_hidden_connectors")
        val RAG_ONLY_MODE = booleanPreferencesKey("rag_only_mode")
        val PREFER_DEVICE_SHELL = booleanPreferencesKey("prefer_device_shell")
        val ENABLE_GENE_AI_STREAMING = booleanPreferencesKey("enable_gene_ai_streaming")
    }

    val preferencesFlow: Flow<StarkUserPreferences> = context.starkPreferencesDataStore.data
        .catch { err ->
            if (err is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw err
        }
        .map { prefs ->
            StarkUserPreferences(
                backendUrl = prefs[Keys.BACKEND_URL] ?: StarkUserPreferences.DEFAULT_BACKEND_URL,
                backendApiKey = prefs[Keys.BACKEND_API_KEY]?.let { StarkKeystoreCrypto.decrypt(it) } ?: BuildConfig.STARK_API_KEY,
                bearerToken = prefs[Keys.BEARER_TOKEN]?.let { StarkKeystoreCrypto.decrypt(it) }.orEmpty(),
                userEmail = prefs[Keys.USER_EMAIL].orEmpty(),
                themeModeId = prefs[Keys.THEME_MODE_ID] ?: "light",
                autoConnectorDiscovery = prefs[Keys.AUTO_CONNECTOR_DISCOVERY] ?: false,
                showHiddenConnectors = prefs[Keys.SHOW_HIDDEN_CONNECTORS] ?: false,
                ragOnlyMode = prefs[Keys.RAG_ONLY_MODE] ?: false,
                preferDeviceShell = prefs[Keys.PREFER_DEVICE_SHELL] ?: true,
                enableGeneAiStreaming = prefs[Keys.ENABLE_GENE_AI_STREAMING] ?: true,
            )
        }

    suspend fun saveBackendUrl(backendUrl: String): Result<Unit> {
        val normBackend = StarkUrlValidator.normalizeBaseUrl(backendUrl)
        if (!StarkUrlValidator.isValidHttpUrl(normBackend)) {
            return Result.failure(IllegalArgumentException("Invalid URL."))
        }
        context.starkPreferencesDataStore.edit { prefs ->
            prefs[Keys.BACKEND_URL] = normBackend
        }
        return Result.success(Unit)
    }

    suspend fun saveCredentials(
        apiKey: String,
        bearerToken: String,
        userEmail: String,
    ) {
        context.starkPreferencesDataStore.edit { prefs ->
            prefs[Keys.BACKEND_API_KEY] = StarkKeystoreCrypto.encrypt(apiKey)
            prefs[Keys.BEARER_TOKEN] = StarkKeystoreCrypto.encrypt(bearerToken)
            prefs[Keys.USER_EMAIL] = userEmail.trim()
        }
    }

    suspend fun clearCredentials() {
        context.starkPreferencesDataStore.edit { prefs ->
            prefs[Keys.BACKEND_API_KEY] = ""
            prefs[Keys.BEARER_TOKEN] = ""
            prefs[Keys.USER_EMAIL] = ""
        }
    }

    suspend fun setThemeMode(themeModeId: String) {
        context.starkPreferencesDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE_ID] = themeModeId
        }
    }

    suspend fun updateToggle(toggle: StarkPrefToggle, enabled: Boolean) {
        context.starkPreferencesDataStore.edit { prefs ->
            when (toggle) {
                StarkPrefToggle.AUTO_CONNECTOR_DISCOVERY -> prefs[Keys.AUTO_CONNECTOR_DISCOVERY] = enabled
                StarkPrefToggle.SHOW_HIDDEN_CONNECTORS -> prefs[Keys.SHOW_HIDDEN_CONNECTORS] = enabled
                StarkPrefToggle.RAG_ONLY_MODE -> prefs[Keys.RAG_ONLY_MODE] = enabled
                StarkPrefToggle.PREFER_DEVICE_SHELL -> prefs[Keys.PREFER_DEVICE_SHELL] = enabled
                StarkPrefToggle.ENABLE_GENE_AI_STREAMING -> prefs[Keys.ENABLE_GENE_AI_STREAMING] = enabled
            }
        }
    }

    suspend fun resetAllToDefaults() {
        context.starkPreferencesDataStore.edit { it.clear() }
    }
}
