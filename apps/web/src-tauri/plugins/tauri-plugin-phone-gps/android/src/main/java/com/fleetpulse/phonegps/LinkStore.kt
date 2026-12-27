package com.fleetpulse.phonegps

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class StoredLink(
    val deviceId: String,
    val vehicleId: String,
    val plate: String,
    val apiBaseUrl: String,
    val trackerToken: String,
)

data class LinkTarget(val apiBaseUrl: String, val vehicleId: String, val deviceId: String)

class LinkStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, FILE_NAME))

    fun save(link: StoredLink) = synchronized(lock) {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encryptedToken = cipher.doFinal(link.trackerToken.toByteArray(Charsets.UTF_8))
        val json = JSONObject().apply {
            put("deviceId", link.deviceId)
            put("vehicleId", link.vehicleId)
            put("plate", link.plate)
            put("apiBaseUrl", link.apiBaseUrl)
            put("tokenIv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            put("tokenCiphertext", Base64.encodeToString(encryptedToken, Base64.NO_WRAP))
        }
        val output = file.startWrite()
        try {
            output.write(json.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
        } catch (error: Throwable) {
            file.failWrite(output)
            throw error
        }
    }

    fun loadTarget(): LinkTarget? = read { json ->
        LinkTarget(json.getString("apiBaseUrl"), json.getString("vehicleId"), json.getString("deviceId"))
    }

    fun load(): StoredLink? = read { json ->
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = Base64.decode(json.getString("tokenIv"), Base64.NO_WRAP)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        val tokenBytes = Base64.decode(json.getString("tokenCiphertext"), Base64.NO_WRAP)
        StoredLink(
            deviceId = json.getString("deviceId"),
            vehicleId = json.getString("vehicleId"),
            plate = json.getString("plate"),
            apiBaseUrl = json.getString("apiBaseUrl"),
            trackerToken = String(cipher.doFinal(tokenBytes), Charsets.UTF_8),
        )
    }

    private fun <T> read(decode: (JSONObject) -> T): T? = synchronized(lock) {
        try {
            val bytes = file.readFully()
            decode(JSONObject(bytes.toString(Charsets.UTF_8)))
        } catch (_: FileNotFoundException) {
            if (file.baseFile.exists()) throw IOException("Could not read the phone link")
            null
        } catch (_: Exception) {
            throw IOException("Could not read the phone link")
        }
    }

    fun clear() = synchronized(lock) {
        file.delete()
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            generator.init(spec)
            generator.generateKey()
        }
        return keyStore.getKey(KEY_ALIAS, null) as SecretKey
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "fleetpulse-phone-gps"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val FILE_NAME = "phone-link.json"
        val lock = Any()
    }
}
