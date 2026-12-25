package com.example.backlogium.data.credentials

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.backlogium.data.agent.SavedDesktopPairing
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

private val Context.credentialsDataStore by preferencesDataStore(name = "credentials")

interface CloudCredentialsStore {
    suspend fun readCloudCredentials(): CloudCredentials?
    suspend fun writeCloudCredentials(endpoint: String, token: String)
    suspend fun clearCloudCredentials()

    /** Stage a replacement endpoint/token without touching the active credentials. */
    suspend fun stageCloudCredentials(endpoint: String, token: String) = Unit

    /** Read staged credentials for promotion recovery, or null when the pair is incomplete. */
    suspend fun readStagedCloudCredentials(): CloudCredentials? = null

    /** Promote staged credentials to the active pair and clear the staged values in one edit. */
    suspend fun commitStagedCloudCredentials() = Unit

    /** Remove an orphaned staged pair when no promotion marker exists. */
    suspend fun clearStagedCloudCredentials() = Unit

    /**
     * Remove the active and any staged cloud pair in one store edit. This is the reader-removal
     * path's commit point: once it has run, nothing remains that a restart can promote or a read
     * can use, whatever happens to the Settings/evidence cleanup that follows it. The default
     * composition exists for in-memory fakes; the real store overrides it with a single atomic
     * edit so no crash can split the two pairs.
     */
    suspend fun clearAllCloudCredentials() {
        clearCloudCredentials()
        clearStagedCloudCredentials()
    }
}

/** The player's own TypeSafe key, with which game tags can ask Jev. */
interface JevKeyStore {
    suspend fun readJevKey(): String?
    suspend fun writeJevKey(key: String)
    suspend fun clearJevKey()
}

/**
 * At-rest store for the Steam credentials (API key + SteamID64). Each value is encrypted with an
 * `AES/GCM/NoPadding` key held in the [AndroidKeyStore][ANDROID_KEYSTORE] and persisted to a
 * Preferences DataStore as a base64 blob of `[12-byte IV || ciphertext+GCM tag]`. The Keystore
 * key never leaves secure hardware where present ([minSdk 33][KeyGenParameterSpec]).
 *
 * Decrypt failure (e.g. the Keystore key was invalidated by a lock-screen/backup change) is
 * treated as "value absent": [read] returns null rather than throwing, so callers fall back to
 * the unconfigured state and re-onboarding instead of crashing.
 */
@Singleton
class EncryptedCredentialStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : CloudCredentialsStore, JevKeyStore {
    private object Keys {
        val DESKTOP_PAIRING = stringPreferencesKey("desktop_pairing")
        val JEV_KEY = stringPreferencesKey("jev_key")
        val API_KEY = stringPreferencesKey("api_key")
        val STEAM_ID = stringPreferencesKey("steam_id")
        val CLOUD_ENDPOINT = stringPreferencesKey("cloud_endpoint")
        val CLOUD_TOKEN = stringPreferencesKey("cloud_token")
        val PENDING_CLOUD_ENDPOINT = stringPreferencesKey("pending_cloud_endpoint")
        val PENDING_CLOUD_TOKEN = stringPreferencesKey("pending_cloud_token")
        val PENDING_API_KEY = stringPreferencesKey("pending_api_key")
        val PENDING_STEAM_ID = stringPreferencesKey("pending_steam_id")
    }

    internal suspend fun readDesktopPairing(): SavedDesktopPairing? {
        val value = read(Keys.DESKTOP_PAIRING) ?: return null
        return try {
            Json.decodeFromString<SavedDesktopPairing>(value).takeIf { it.isValid() }
        } catch (_: SerializationException) {
            null
        }
    }

    internal suspend fun writeDesktopPairing(pairing: SavedDesktopPairing) {
        val encrypted = encrypt(Json.encodeToString(pairing))
        context.credentialsDataStore.edit { it[Keys.DESKTOP_PAIRING] = encrypted }
    }

    internal suspend fun clearDesktopPairing() {
        context.credentialsDataStore.edit { it.remove(Keys.DESKTOP_PAIRING) }
    }

    override suspend fun readJevKey(): String? = read(Keys.JEV_KEY)

    override suspend fun writeJevKey(key: String) {
        val encrypted = encrypt(key)
        context.credentialsDataStore.edit { it[Keys.JEV_KEY] = encrypted }
    }

    override suspend fun clearJevKey() {
        context.credentialsDataStore.edit { it.remove(Keys.JEV_KEY) }
    }

    suspend fun readApiKey(): String? = read(Keys.API_KEY)

    suspend fun readSteamId(): String? = read(Keys.STEAM_ID)

    override suspend fun readCloudCredentials(): CloudCredentials? {
        val endpoint = read(Keys.CLOUD_ENDPOINT)?.trim()
        val token = read(Keys.CLOUD_TOKEN)?.trim()
        return if (!endpoint.isNullOrBlank() && !token.isNullOrBlank()) {
            CloudCredentials(endpoint, token)
        } else {
            null
        }
    }

    override suspend fun writeCloudCredentials(endpoint: String, token: String) {
        val encryptedEndpoint = encrypt(endpoint.trim())
        val encryptedToken = encrypt(token.trim())
        context.credentialsDataStore.edit { prefs ->
            prefs[Keys.CLOUD_ENDPOINT] = encryptedEndpoint
            prefs[Keys.CLOUD_TOKEN] = encryptedToken
        }
    }

    override suspend fun clearCloudCredentials() {
        context.credentialsDataStore.edit { prefs ->
            prefs.remove(Keys.CLOUD_ENDPOINT)
            prefs.remove(Keys.CLOUD_TOKEN)
        }
    }

    override suspend fun clearAllCloudCredentials() {
        context.credentialsDataStore.edit { prefs ->
            prefs.remove(Keys.CLOUD_ENDPOINT)
            prefs.remove(Keys.CLOUD_TOKEN)
            prefs.remove(Keys.PENDING_CLOUD_ENDPOINT)
            prefs.remove(Keys.PENDING_CLOUD_TOKEN)
        }
    }

    override suspend fun stageCloudCredentials(endpoint: String, token: String) {
        val encryptedEndpoint = encrypt(endpoint.trim())
        val encryptedToken = encrypt(token.trim())
        context.credentialsDataStore.edit { prefs ->
            prefs[Keys.PENDING_CLOUD_ENDPOINT] = encryptedEndpoint
            prefs[Keys.PENDING_CLOUD_TOKEN] = encryptedToken
        }
    }

    override suspend fun readStagedCloudCredentials(): CloudCredentials? {
        val endpoint = read(Keys.PENDING_CLOUD_ENDPOINT)?.trim()
        val token = read(Keys.PENDING_CLOUD_TOKEN)?.trim()
        return if (!endpoint.isNullOrBlank() && !token.isNullOrBlank()) {
            CloudCredentials(endpoint, token)
        } else {
            null
        }
    }

    override suspend fun commitStagedCloudCredentials() {
        val staged = readStagedCloudCredentials() ?: error("No complete staged cloud credentials")
        context.credentialsDataStore.edit { prefs ->
            prefs[Keys.CLOUD_ENDPOINT] = encrypt(staged.endpoint)
            prefs[Keys.CLOUD_TOKEN] = encrypt(staged.token)
            prefs.remove(Keys.PENDING_CLOUD_ENDPOINT)
            prefs.remove(Keys.PENDING_CLOUD_TOKEN)
        }
    }

    override suspend fun clearStagedCloudCredentials() {
        context.credentialsDataStore.edit { prefs ->
            prefs.remove(Keys.PENDING_CLOUD_ENDPOINT)
            prefs.remove(Keys.PENDING_CLOUD_TOKEN)
        }
    }

    /** True when both credential values decrypt to non-blank strings. */
    suspend fun hasCredentials(): Boolean =
        !readApiKey().isNullOrBlank() && !readSteamId().isNullOrBlank()

    suspend fun write(apiKey: String, steamId: String) {
        val encApiKey = encrypt(apiKey)
        val encSteamId = encrypt(steamId)
        context.credentialsDataStore.edit { prefs ->
            prefs[Keys.API_KEY] = encApiKey
            prefs[Keys.STEAM_ID] = encSteamId
            prefs.remove(Keys.PENDING_API_KEY)
            prefs.remove(Keys.PENDING_STEAM_ID)
        }
    }

    /**
     * Stage the next account's credentials without changing the active credentials. The staged
     * values are encrypted with the same Keystore key so a reset can resume after process death
     * without putting the API key in the plain intent marker.
     */
    suspend fun stagePending(apiKey: String, steamId: String) {
        val encApiKey = encrypt(apiKey.trim())
        val encSteamId = encrypt(steamId.trim())
        context.credentialsDataStore.edit { prefs ->
            prefs[Keys.PENDING_API_KEY] = encApiKey
            prefs[Keys.PENDING_STEAM_ID] = encSteamId
        }
    }

    /** Read staged credentials for account-change recovery, or null if the pair is incomplete. */
    suspend fun readPending(): PendingCredentials? {
        val prefs = context.credentialsDataStore.data.first()
        val apiKey = prefs[Keys.PENDING_API_KEY]?.let { runCatching { decrypt(it) }.getOrNull() }
        val steamId = prefs[Keys.PENDING_STEAM_ID]?.let { runCatching { decrypt(it) }.getOrNull() }
        return if (!apiKey.isNullOrBlank() && !steamId.isNullOrBlank()) {
            PendingCredentials(apiKey, steamId)
        } else {
            null
        }
    }

    /** Promote staged credentials to active credentials in one DataStore edit. */
    suspend fun commitPending() {
        val pending = readPending() ?: error("No complete staged credentials are available")
        val encApiKey = encrypt(pending.apiKey)
        val encSteamId = encrypt(pending.steamId)
        context.credentialsDataStore.edit { prefs ->
            prefs[Keys.API_KEY] = encApiKey
            prefs[Keys.STEAM_ID] = encSteamId
            prefs.remove(Keys.PENDING_API_KEY)
            prefs.remove(Keys.PENDING_STEAM_ID)
        }
    }

    /** Remove an orphaned staged pair when no account-change marker exists. */
    suspend fun clearPending() {
        context.credentialsDataStore.edit { prefs ->
            prefs.remove(Keys.PENDING_API_KEY)
            prefs.remove(Keys.PENDING_STEAM_ID)
        }
    }

    private suspend fun read(key: androidx.datastore.preferences.core.Preferences.Key<String>): String? {
        val blob = context.credentialsDataStore.data.first()[key] ?: return null
        // A key-invalidation or corrupt blob yields null, not a crash: credentials are "lost".
        return runCatching { decrypt(blob) }.getOrNull()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(blob: String): String {
        val combined = Base64.decode(blob, Base64.NO_WRAP)
        val iv = combined.copyOfRange(0, IV_LENGTH)
        val ciphertext = combined.copyOfRange(IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    /**
     * The AES-GCM key from the Keystore, generated (StrongBox best-effort) on first use. One caller
     * at a time: a second key would replace the first, and what that one encrypted would be lost.
     */
    private fun secretKey(): SecretKey = synchronized(KEY_LOCK) {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey ?: generateKey()
    }

    private fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        val KEY_LOCK = Any()
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "backlogium_credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val GCM_TAG_BITS = 128
    }
}

/** Encrypted, durable inputs for a resumable account change. */
data class PendingCredentials(
    val apiKey: String,
    val steamId: String,
)

/** Encrypted endpoint/token pair returned only inside the data layer. */
data class CloudCredentials(
    val endpoint: String,
    val token: String,
)
