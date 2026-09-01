package com.necrosed.autophagic.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom

object KeystoreManager {
    private const val PREFS_FILE    = "auto_vault"
    private const val KEY_PASS      = "metabolic_key"
    private const val MASTER_ALIAS  = "auto_master"

    fun getOrCreatePassphrase(context: Context): CharArray {
        val masterKey = MasterKey.Builder(context, MASTER_ALIAS)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .setUserAuthenticationRequired(false)
            .build()
        val prefs = EncryptedSharedPreferences.create(
            context, PREFS_FILE, masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        val existing = prefs.getString(KEY_PASS, null)
        if (existing != null) return existing.toCharArray()
        val pass = ByteArray(32).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it) }.toCharArray()
        prefs.edit().putString(KEY_PASS, String(pass)).apply()
        return pass
    }

    fun wipe(chars: CharArray) = chars.fill('\u0000')
}
