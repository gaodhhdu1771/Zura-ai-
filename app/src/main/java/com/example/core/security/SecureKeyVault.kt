package com.example.core.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.example.core.model.AiProviderType
import com.example.core.model.CharacterId
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "SecureKeyVault"
private const val ANDROID_KEYSTORE = "AndroidKeyStore"
private const val KEY_ALIAS = "jara_ai_aes256_master_key"
private const val PREFS_NAME = "jara_secure_vault"
private const val VOICE_LOCK_PREFS = "jara_voice_lock_sync"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val GCM_TAG_BITS = 128

/**
 * Hardware-backed Android Keystore (AES-GCM 256-bit) vault for all user-entered API keys,
 * plus synchronous commit()-backed storage for permanent ElevenLabs voice locks.
 */
class SecureKeyVault(context: Context) {
    private val vaultPrefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val voiceLockPrefs: SharedPreferences =
        context.getSharedPreferences(VOICE_LOCK_PREFS, Context.MODE_PRIVATE)
    private val _changes = MutableStateFlow(0L)
    val changes: StateFlow<Long> = _changes.asStateFlow()

    private fun notifyChanged() {
        _changes.value = _changes.value + 1L
    }

    private fun getOrCreateSecretKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        } catch (e: Throwable) {
            Log.e(TAG, "Keystore AES-256 key creation failed", e)
            null
        }
    }

    private fun encrypt(plainText: String): String? {
        if (plainText.isEmpty()) return ""
        return try {
            val key = getOrCreateSecretKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Throwable) {
            Log.e(TAG, "Encryption failed", e)
            null
        }
    }

    private fun decrypt(encoded: String?): String {
        if (encoded.isNullOrEmpty()) return ""
        return try {
            val key = getOrCreateSecretKey() ?: return ""
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLen = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherBytes = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (e: Throwable) {
            Log.e(TAG, "Decryption failed", e)
            ""
        }
    }

    fun saveSecretSync(key: String, value: String): Boolean {
        val cleanValue = value.trim().trim('"', '\'')
        val encrypted = encrypt(cleanValue) ?: return false
        val ok = vaultPrefs.edit().putString(key, encrypted).commit()
        if (ok) notifyChanged()
        return ok
    }

    fun getSecret(key: String): String = decrypt(vaultPrefs.getString(key, null))

    fun saveProviderApiKey(provider: AiProviderType, apiKey: String): Boolean =
        saveSecretSync("provider_key_${provider.name}", apiKey)

    fun getProviderApiKey(provider: AiProviderType): String =
        getSecret("provider_key_${provider.name}")

    fun saveProviderBaseUrl(provider: AiProviderType, baseUrl: String) {
        vaultPrefs.edit().putString("provider_url_${provider.name}", baseUrl.trim()).commit()
    }

    fun getProviderBaseUrl(provider: AiProviderType): String =
        vaultPrefs.getString("provider_url_${provider.name}", provider.defaultBaseUrl)
            .takeUnless { it.isNullOrBlank() } ?: provider.defaultBaseUrl

    fun saveProviderModel(provider: AiProviderType, modelId: String) {
        vaultPrefs.edit().putString("provider_model_${provider.name}", modelId.trim()).commit()
    }

    fun getProviderModel(provider: AiProviderType): String =
        vaultPrefs.getString("provider_model_${provider.name}", provider.defaultModel)
            .takeUnless { it.isNullOrBlank() } ?: provider.defaultModel

    // Global ElevenLabs keys
    fun saveElevenPrimaryKey(apiKey: String): Boolean = saveSecretSync("eleven_global_primary", apiKey)
    fun getElevenPrimaryKey(): String = getSecret("eleven_global_primary")

    fun saveElevenSecondaryKey(apiKey: String): Boolean = saveSecretSync("eleven_global_secondary", apiKey)
    fun getElevenSecondaryKey(): String = getSecret("eleven_global_secondary")

    fun saveCharacterElevenKey(characterId: CharacterId, apiKey: String): Boolean =
        saveSecretSync("eleven_char_key_${characterId.name}", apiKey)

    fun getCharacterElevenKey(characterId: CharacterId): String =
        getSecret("eleven_char_key_${characterId.name}")

    /**
     * Collects every unique saved ElevenLabs API key (character-specific first, then global).
     */
    fun getAllElevenLabsKeys(preferredCharacter: CharacterId? = null): List<String> {
        val keys = linkedSetOf<String>()
        if (preferredCharacter != null) {
            getCharacterElevenKey(preferredCharacter).takeIf { it.isNotBlank() }?.let { keys.add(it) }
        }
        getElevenPrimaryKey().takeIf { it.isNotBlank() }?.let { keys.add(it) }
        getElevenSecondaryKey().takeIf { it.isNotBlank() }?.let { keys.add(it) }
        CharacterId.entries.forEach { id ->
            getCharacterElevenKey(id).takeIf { it.isNotBlank() }?.let { keys.add(it) }
        }
        return keys.toList()
    }

    // Permanent synchronous Voice Lock (survives force-stop & restart until user explicitly changes)
    fun lockVoiceSync(characterId: CharacterId, voiceId: String, voiceName: String): Boolean {
        val cleanId = voiceId.trim()
        val ok = voiceLockPrefs.edit()
            .putString("voice_id_${characterId.name}", cleanId)
            .putString("voice_name_${characterId.name}", voiceName.trim())
            .putBoolean("voice_locked_${characterId.name}", cleanId.isNotBlank())
            .commit()
        if (ok) notifyChanged()
        return ok
    }

    fun getLockedVoiceId(characterId: CharacterId): String =
        voiceLockPrefs.getString("voice_id_${characterId.name}", "").orEmpty()

    fun getLockedVoiceName(characterId: CharacterId): String =
        voiceLockPrefs.getString("voice_name_${characterId.name}", "").orEmpty()

    fun isVoiceLocked(characterId: CharacterId): Boolean =
        voiceLockPrefs.getBoolean("voice_locked_${characterId.name}", false) &&
            getLockedVoiceId(characterId).isNotBlank()

    fun clearLockedVoiceSync(characterId: CharacterId): Boolean {
        val ok = voiceLockPrefs.edit()
            .remove("voice_id_${characterId.name}")
            .remove("voice_name_${characterId.name}")
            .putBoolean("voice_locked_${characterId.name}", false)
            .commit()
        if (ok) notifyChanged()
        return ok
    }

    fun isKeystoreHealthy(): Boolean = getOrCreateSecretKey() != null

    fun countStoredKeys(): Int {
        var count = 0
        AiProviderType.entries.forEach { if (getProviderApiKey(it).isNotBlank()) count++ }
        if (getElevenPrimaryKey().isNotBlank()) count++
        if (getElevenSecondaryKey().isNotBlank()) count++
        CharacterId.entries.forEach { if (getCharacterElevenKey(it).isNotBlank()) count++ }
        return count
    }
}
