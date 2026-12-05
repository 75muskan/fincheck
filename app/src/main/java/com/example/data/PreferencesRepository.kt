package com.example.data

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val Context.finCheckDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fincheck_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val PIN_HASH = stringPreferencesKey("history_pin_hash")
        val PIN_SALT = stringPreferencesKey("history_pin_salt")
    }

    val languageFlow: Flow<AppLanguage> = context.finCheckDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE])
    }

    val hasPinFlow: Flow<Boolean> = context.finCheckDataStore.data.map { prefs ->
        !prefs[Keys.PIN_HASH].isNullOrBlank() && !prefs[Keys.PIN_SALT].isNullOrBlank()
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.finCheckDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.name
        }
    }

    suspend fun savePin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPin(pin, salt)
        context.finCheckDataStore.edit { prefs ->
            prefs[Keys.PIN_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
            prefs[Keys.PIN_HASH] = Base64.encodeToString(hash, Base64.NO_WRAP)
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val prefs = context.finCheckDataStore.data.first()
        val storedSalt = prefs[Keys.PIN_SALT] ?: return false
        val storedHash = prefs[Keys.PIN_HASH] ?: return false

        return try {
            val saltBytes = Base64.decode(storedSalt, Base64.NO_WRAP)
            val expectedHash = Base64.decode(storedHash, Base64.NO_WRAP)
            val candidateHash = hashPin(pin, saltBytes)
            MessageDigest.isEqual(expectedHash, candidateHash)
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun hashPin(pin: String, salt: ByteArray): ByteArray =
        withContext(Dispatchers.Default) {
            try {
                val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
                val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                factory.generateSecret(spec).encoded
            } catch (_: Exception) {
                // Fallback to salted SHA-256 if PBKDF2 provider is unavailable
                val digest = MessageDigest.getInstance("SHA-256")
                digest.update(salt)
                digest.digest(pin.toByteArray(Charsets.UTF_8))
            }
        }
}
