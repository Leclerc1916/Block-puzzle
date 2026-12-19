package fr.tuneshelf.spotifywidget.widget

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SpotifyTokenStore {
    private const val PREFS = "spotify_auth"
    private const val KEY_ALIAS = "spotify_widget_token_key"

    fun clientId(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("client_id", "") ?: ""

    fun setClientId(context: Context, value: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("client_id", value.trim()).apply()
    }

    fun isConnected(context: Context): Boolean =
        refreshToken(context) != null || accessToken(context) != null

    fun accessToken(context: Context): String? = readEncrypted(context, "access_token")
    fun refreshToken(context: Context): String? = readEncrypted(context, "refresh_token")

    fun expiresAt(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("expires_at", 0L)

    fun saveTokens(context: Context, access: String, refresh: String?, expiresIn: Long) {
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("access_token_enc", encrypt(access))
            .putLong("expires_at", System.currentTimeMillis() + expiresIn * 1000L)
        if (!refresh.isNullOrBlank()) editor.putString("refresh_token_enc", encrypt(refresh))
        editor.apply()
    }

    fun clearTokens(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("access_token_enc").remove("refresh_token_enc").remove("expires_at").apply()
    }

    private fun readEncrypted(context: Context, key: String): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val value = prefs.getString(key + "_enc", null) ?: return null
        return try {
            decrypt(value)
        } catch (_: Exception) {
            prefs.edit().remove(key + "_enc").apply()
            null
        }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val payload = cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(cipher.iv + payload, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val packed = Base64.decode(value, Base64.NO_WRAP)
        require(packed.size > 12)
        val iv = packed.copyOfRange(0, 12)
        val payload = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(payload), StandardCharsets.UTF_8)
    }
}
