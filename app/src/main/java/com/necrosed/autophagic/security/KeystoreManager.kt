package com.necrosed.autophagic.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom

// ═══════════════════════════════════════════════════════════════
// KEYSTORE MANAGER
//
// Holds the SQLCipher passphrase, encrypted by a hardware-backed
// AndroidKeyStore master key.
//
// FIXED:
//  • The old fallback was a hard-coded passphrase compiled into the
//    APK (anyone could decrypt the DB with it).
//  • After a Keystore reset the old code silently generated a NEW
//    passphrase and then failed to open the OLD database. The
//    database layer now deletes the DB when this happens (see
//    AutophagicDatabase.build) and calls reset() here.
//  • If the Keystore is unusable on a device, a random passphrase
//    is kept in app-private no-backup storage instead.
// ═══════════════════════════════════════════════════════════════

object KeystoreManager {
    private const val PREFS_FILE   = "auto_vault"
    private const val KEY_PASS     = "metabolic_key"
    private const val MASTER_ALIAS = "auto_master"
    private const val FALLBACK_FILE = "auto_vault_fallback"

    fun getOrCreatePassphrase(context: Context): CharArray =
        try {
            fromKeystore(context)
        } catch (_: Throwable) {
            reset(context, keepFallback = true)
            try {
                fromKeystore(context)
            } catch (_: Throwable) {
                fromFallbackFile(context)
            }
        }

    /** Forget the stored passphrase so a fresh one is generated. */
    fun reset(context: Context, keepFallback: Boolean = false) {
        try {
            val ks = KeyStore.getInstance("AndroidKeyStore")
            ks.load(null)
            ks.deleteEntry(MASTER_ALIAS)
        } catch (_: Throwable) {}
        try { context.deleteSharedPreferences(PREFS_FILE) } catch (_: Throwable) {}
        if (!keepFallback) {
            try { File(context.noBackupFilesDir, FALLBACK_FILE).delete() } catch (_: Throwable) {}
        }
    }

    private fun fromKeystore(context: Context): CharArray {
        val masterKey = MasterKey.Builder(context, MASTER_ALIAS)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .setUserAuthenticationRequired(false)
            .build()

        val prefs = EncryptedSharedPreferences.create(
            context, PREFS_FILE, masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

        prefs.getString(KEY_PASS, null)?.let { return it.toCharArray() }

        val hex = randomHex()
        prefs.edit().putString(KEY_PASS, hex).apply()
        return hex.toCharArray()
    }

    private fun fromFallbackFile(context: Context): CharArray {
        val f = File(context.noBackupFilesDir, FALLBACK_FILE)
        if (f.exists()) f.readText().trim().takeIf { it.length == 64 }?.let { return it.toCharArray() }
        val hex = randomHex()
        f.writeText(hex)
        return hex.toCharArray()
    }

    private fun randomHex(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }.also { bytes.fill(0) }
    }

    fun wipe(chars: CharArray) {
        chars.fill('\u0000')
    }
}
