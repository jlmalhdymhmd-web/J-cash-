package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

private val Context.jcashDataStore: DataStore<Preferences> by preferencesDataStore(name = "jcash_prefs")

data class AppPreferences(
    val language: String = "ar",
    val darkMode: Boolean = false,
    val balanceHidden: Boolean = false,
    val biometricEnabled: Boolean = false,
    val biometricTxConfirmEnabled: Boolean = false
)

class AppPreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val BALANCE_HIDDEN = booleanPreferencesKey("balance_hidden")
        const val SECURE_PREFS_FILE = "jcash_secure_biometric_prefs"
        const val BIOMETRIC_LOGIN_ENABLED = "biometric_login_enabled"
        const val BIOMETRIC_TX_CONFIRM_ENABLED = "biometric_tx_confirm_enabled"
    }

    private companion object {
        val sharedBiometricState = MutableStateFlow<Pair<Boolean, Boolean>?>(null)
    }

    private val encryptedPrefs: SharedPreferences by lazy {
        val appContext = context.applicationContext
        try {
            val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            EncryptedSharedPreferences.create(
                Keys.SECURE_PREFS_FILE,
                masterKeyAlias,
                appContext,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            appContext.getSharedPreferences(Keys.SECURE_PREFS_FILE + "_fallback", Context.MODE_PRIVATE)
        }
    }

    private fun readBiometricState(): Pair<Boolean, Boolean> {
        return Pair(
            encryptedPrefs.getBoolean(Keys.BIOMETRIC_LOGIN_ENABLED, false),
            encryptedPrefs.getBoolean(Keys.BIOMETRIC_TX_CONFIRM_ENABLED, false)
        )
    }

    init {
        if (sharedBiometricState.value == null) {
            sharedBiometricState.value = readBiometricState()
        }
    }

    val preferencesFlow: Flow<AppPreferences> = combine(
        context.jcashDataStore.data,
        sharedBiometricState
    ) { prefs, bio ->
        val resolvedBio = bio ?: readBiometricState()
        AppPreferences(
            language = prefs[Keys.LANGUAGE] ?: "ar",
            darkMode = prefs[Keys.DARK_MODE] ?: false,
            balanceHidden = prefs[Keys.BALANCE_HIDDEN] ?: false,
            biometricEnabled = resolvedBio.first,
            biometricTxConfirmEnabled = resolvedBio.second
        )
    }

    fun isBiometricLoginEnabledSync(): Boolean = encryptedPrefs.getBoolean(Keys.BIOMETRIC_LOGIN_ENABLED, false)

    fun isBiometricTxConfirmEnabledSync(): Boolean = encryptedPrefs.getBoolean(Keys.BIOMETRIC_TX_CONFIRM_ENABLED, false)

    suspend fun getInitialPreferences(): AppPreferences = preferencesFlow.first()

    suspend fun setLanguage(language: String) {
        context.jcashDataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.jcashDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setBalanceHidden(hidden: Boolean) {
        context.jcashDataStore.edit { it[Keys.BALANCE_HIDDEN] = hidden }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        encryptedPrefs.edit { putBoolean(Keys.BIOMETRIC_LOGIN_ENABLED, enabled) }
        sharedBiometricState.value = readBiometricState()
    }

    suspend fun setBiometricTxConfirmEnabled(enabled: Boolean) {
        encryptedPrefs.edit { putBoolean(Keys.BIOMETRIC_TX_CONFIRM_ENABLED, enabled) }
        sharedBiometricState.value = readBiometricState()
    }
}
