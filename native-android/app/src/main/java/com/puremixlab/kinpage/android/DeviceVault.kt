package com.puremixlab.kinpage.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class PendingPair(
    val identity: String, val token: String, val offer: PairingOffer?, val name: String?,
) {
    fun matches(target: String): Boolean {
        if (identity == target) return true
        if (!identity.startsWith("sha256:")) return false
        val hash = MessageDigest.getInstance("SHA-256").digest(target.toByteArray())
            .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        return identity == "sha256:$hash"
    }
}

internal data class Devices(
    val list: List<DesktopConnection>, val activeIdentity: String?, val pending: PendingPair? = null,
) {
    val active get() = list.find { it.identity == activeIdentity }
}

internal class DeviceVault(context: Context) {
    private val prefs = context.getSharedPreferences("kinpage_native_devices", Context.MODE_PRIVATE)
    private val expoPrefs = context.getSharedPreferences("SecureStore", Context.MODE_PRIVATE)
    private val keyStore by lazy { KeyStore.getInstance(keyStoreProvider).apply { load(null) } }
    private var current: Devices? = null

    @Synchronized
    fun devices(): Devices {
        current?.let { return it }
        val sealed = prefs.getString("devices", null)
        val devices = if (sealed == null) {
            readPreviousDevices().also(::save)
        } else {
            val json = jsonObject(open(jsonObject(sealed), secret(nativeAlias, false)))
            val pending = json.optJSONObject("pending")?.let(::decodePending)
            val connections = json.optJSONArray("devices")?.objects()?.map(::decodeConnection).orEmpty()
            Devices(connections, json.string("active"), pending)
        }
        current = devices
        return devices
    }

    @Synchronized
    fun savePairing(offer: PairingOffer, name: String): PendingPair {
        val devices = devices()
        val token = devices.pending?.takeIf { it.matches(offer.identity) }?.token ?: deviceToken()
        return PendingPair(offer.identity, token, offer, validDeviceName(name)).also {
            save(devices.copy(pending = it))
        }
    }

    @Synchronized
    fun add(connection: DesktopConnection) {
        val devices = devices()
        save(devices.copy(
            list = listOf(connection) + devices.list.filterNot { it.identity == connection.identity },
            activeIdentity = connection.identity,
            pending = devices.pending?.takeUnless { it.matches(connection.identity) },
        ))
    }

    @Synchronized
    fun select(identity: String) {
        val devices = devices()
        if (devices.list.none { it.identity == identity }) throw KinpageError(Issue.WrongDesktop)
        save(devices.copy(activeIdentity = identity))
    }

    @Synchronized
    fun forget(identity: String) {
        val devices = devices()
        save(devices.copy(
            list = devices.list.filterNot { it.identity == identity },
            activeIdentity = devices.activeIdentity?.takeUnless { it == identity },
        ))
    }

    private fun save(devices: Devices) {
        val json = JSONObject()
            .put("devices", JSONArray(devices.list.map(::encodeConnection)))
            .put("active", devices.activeIdentity)
            .put("pending", devices.pending?.let(::encodePending))
        val cipher = Cipher.getInstance(cipherName).apply { init(Cipher.ENCRYPT_MODE, secret(nativeAlias, true)) }
        val sealed = JSONObject().put("iv", encode(cipher.iv)).put("tlen", 128)
            .put("ct", encode(cipher.doFinal(json.toString().toByteArray())))
        if (!prefs.edit().putString("devices", sealed.toString()).commit()) throw KinpageError(Issue.Storage)
        current = devices
    }

    private fun secret(alias: String, create: Boolean): SecretKey {
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        if (!create) throw KinpageError(Issue.Storage)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, keyStoreProvider).run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build())
            generateKey()
        }
    }

    private fun open(sealed: JSONObject, key: SecretKey): String {
        val cipher = Cipher.getInstance(cipherName)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(
            sealed.getInt("tlen"), Base64.decode(sealed.getString("iv"), Base64.DEFAULT),
        ))
        return cipher.doFinal(Base64.decode(sealed.getString("ct"), Base64.DEFAULT)).toString(Charsets.UTF_8)
    }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    // Expo uses the unprotected-by-biometric AndroidKeyStore AES alias for these app credentials.
    private fun previous(key: String): JSONObject? = runCatching {
        val raw = expoPrefs.getString("key_v1-$key", null) ?: expoPrefs.getString(key, null) ?: return null
        val encrypted = jsonObject(raw)
        if (encrypted.string("scheme") != "aes" || encrypted.optBoolean("requireAuthentication")) return null
        val alias = "$cipherName:key_v1" +
            if (encrypted.optBoolean("usesKeystoreSuffix")) ":keystoreUnauthenticated" else ""
        jsonObject(open(encrypted, secret(alias, false)))
    }.getOrNull()

    private fun readPreviousDevices(): Devices {
        val list = previous("kinpage.desktop.list.v1")
        val connections = mutableMapOf<String, DesktopConnection>()
        val keys = list?.optJSONArray("paired") ?: JSONArray()
        for (index in 0 until keys.length()) {
            val key = keys.optString(index)
            val record = previous("kinpage.desktop.paired.v1.$key") ?: continue
            runCatching { decodeConnection(record) }.getOrNull()?.let { connections[key] = it }
        }
        previous("kinpage.desktop.connection.v1")?.let { record ->
            runCatching { decodeConnection(record) }.getOrNull()?.let { connections["direct"] = it }
        }
        val activeKey = if (list == null) "direct" else list.string("active")
        val active = connections[activeKey]?.identity
        val pending = previous("kinpage.desktop.pairing.pending.v1")?.let {
            val key = it.string("key")
            val token = it.string("token")
            if (key != null && token != null && legacyKey.matches(key) && legacyKey.matches(token)) {
                PendingPair("sha256:$key", token, null, null)
            } else null
        }
        return Devices(connections.values.toList(), active, pending)
    }

    private companion object {
        const val keyStoreProvider = "AndroidKeyStore"
        const val cipherName = "AES/GCM/NoPadding"
        const val nativeAlias = "kinpage.android.devices.v1"
        val legacyKey = Regex("[a-f0-9]{64}")
    }
}

private fun encodeConnection(connection: DesktopConnection) = when (connection) {
    is DesktopConnection.Relay -> JSONObject().put("origin", connection.origin).put("relayHost", connection.host)
        .put("desktopId", connection.desktopId).put("name", connection.name).put("token", connection.token)
    is DesktopConnection.Direct -> JSONObject().put("origin", connection.origin)
        .put("username", connection.username).put("password", connection.password)
}

private fun decodeConnection(json: JSONObject): DesktopConnection {
    val host = json.string("relayHost")
    val origin = json.string("origin").orEmpty()
    return if (host != null) relayConnection(
        origin, host, json.string("desktopId"), json.string("name").orEmpty(), json.string("token").orEmpty(),
    ) else directConnection(origin, json.string("username").orEmpty(), json.string("password").orEmpty())
}

private fun encodePending(pending: PendingPair) = JSONObject()
    .put("identity", pending.identity).put("token", pending.token).put("name", pending.name)
    .put("origin", pending.offer?.origin).put("host", pending.offer?.host).put("code", pending.offer?.code)

private fun decodePending(json: JSONObject): PendingPair {
    val origin = json.string("origin")
    val host = json.string("host")
    val code = json.string("code")
    val offer = if (origin != null && host != null && code != null) PairingOffer(origin, host, code) else null
    return PendingPair(json.getString("identity"), json.getString("token"), offer, json.string("name"))
}
