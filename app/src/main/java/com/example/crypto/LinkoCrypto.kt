package com.example.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.security.spec.PKCS8EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EcPublicJwk(
    val kty: String = "EC",
    val crv: String = "P-256",
    val x: String,
    val y: String,
    val algorithm: String = "ECDH-P256-AES-GCM-256"
)

data class ExportedKeyPair(
    val pkcs8Base64: String,
    val publicJwk: EcPublicJwk
)

/**
 * Hardware-backed Android Keystore wrapper + ECDH P-256 + AES-GCM-256 E2EE engine
 * + SHA-256 Recovery Key proofs + PBKDF2-SHA256 `.linko-backup` encryption.
 */
object LinkoCrypto {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val WRAP_KEY_ALIAS = "linko_ecdh_wrap_key_v1"
    private const val PREFS_NAME = "linko_secure_keys_v1"
    private const val KEY_WRAPPED_PRIVATE = "wrapped_ecdh_private"
    private const val KEY_WRAP_IV = "wrapped_ecdh_iv"
    private const val KEY_PUBLIC_JWK = "cached_public_jwk"
    private const val KEY_PREFIX = "e2ee:v1:"
    private const val BACKUP_PREFIX = "linko-backup:v1:"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12
    private const val ID_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val LINKO_KEY_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val secureRandom = SecureRandom()

    private fun getOrCreateKeystoreWrapKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(WRAP_KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            WRAP_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun b64UrlEncode(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    private fun b64UrlDecode(text: String): ByteArray =
        Base64.decode(text, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    private fun fixed32Bytes(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32 - raw.size) + raw
        }
    }

    private fun ecP256Params(): ECParameterSpec {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return (kpg.generateKeyPair().public as ECPublicKey).params
    }

    fun generateOrLoadIdentityKeyPair(context: Context): Pair<PrivateKey, EcPublicJwk> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wrapped = prefs.getString(KEY_WRAPPED_PRIVATE, null)
        val ivStr = prefs.getString(KEY_WRAP_IV, null)
        val pubJsonStr = prefs.getString(KEY_PUBLIC_JWK, null)

        if (!wrapped.isNullOrBlank() && !ivStr.isNullOrBlank() && !pubJsonStr.isNullOrBlank()) {
            try {
                val wrapKey = getOrCreateKeystoreWrapKey()
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, wrapKey, GCMParameterSpec(GCM_TAG_BITS, Base64.decode(ivStr, Base64.NO_WRAP)))
                val pkcs8 = cipher.doFinal(Base64.decode(wrapped, Base64.NO_WRAP))
                val priv = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
                val j = JSONObject(pubJsonStr)
                val jwk = EcPublicJwk(
                    kty = j.optString("kty", "EC"),
                    crv = j.optString("crv", "P-256"),
                    x = j.getString("x"),
                    y = j.getString("y"),
                    algorithm = j.optString("algorithm", "ECDH-P256-AES-GCM-256")
                )
                return priv to jwk
            } catch (_: Exception) {
                // Regenerate cleanly if keystore invalidated
            }
        }

        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val pair: KeyPair = kpg.generateKeyPair()
        val pubEc = pair.public as ECPublicKey
        val jwk = EcPublicJwk(
            x = b64UrlEncode(fixed32Bytes(pubEc.w.affineX)),
            y = b64UrlEncode(fixed32Bytes(pubEc.w.affineY))
        )
        storePrivateKey(context, pair.private, jwk)
        return pair.private to jwk
    }

    fun storePrivateKey(context: Context, privateKey: PrivateKey, jwk: EcPublicJwk) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wrapKey = getOrCreateKeystoreWrapKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey)
        val iv = cipher.iv
        val wrapped = cipher.doFinal(privateKey.encoded)
        val pubJson = JSONObject().apply {
            put("kty", jwk.kty)
            put("crv", jwk.crv)
            put("x", jwk.x)
            put("y", jwk.y)
            put("algorithm", jwk.algorithm)
        }.toString()
        prefs.edit()
            .putString(KEY_WRAPPED_PRIVATE, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putString(KEY_WRAP_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .putString(KEY_PUBLIC_JWK, pubJson)
            .apply()
    }

    fun exportKeyPair(context: Context): ExportedKeyPair {
        val (priv, jwk) = generateOrLoadIdentityKeyPair(context)
        return ExportedKeyPair(
            pkcs8Base64 = Base64.encodeToString(priv.encoded, Base64.NO_WRAP),
            publicJwk = jwk
        )
    }

    fun importKeyPair(context: Context, pkcs8Base64: String, jwk: EcPublicJwk) {
        val pkcs8 = Base64.decode(pkcs8Base64, Base64.NO_WRAP)
        val priv = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8)) as ECPrivateKey
        storePrivateKey(context, priv, jwk)
    }

    fun clearLocalKeys(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun publicKeyFromJwk(jwk: EcPublicJwk): PublicKey {
        val x = BigInteger(1, b64UrlDecode(jwk.x))
        val y = BigInteger(1, b64UrlDecode(jwk.y))
        val spec = ECPublicKeySpec(ECPoint(x, y), ecP256Params())
        return KeyFactory.getInstance("EC").generatePublic(spec)
    }

    fun deriveSharedAesKey(myPrivateKey: PrivateKey, peerPublicJwk: EcPublicJwk): SecretKey {
        val peerPub = publicKeyFromJwk(peerPublicJwk)
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(myPrivateKey)
        ka.doPhase(peerPub, true)
        val sharedSecret = ka.generateSecret()
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(sharedSecret)
        digest.update("linko-e2ee-v1".toByteArray(Charsets.UTF_8))
        return SecretKeySpec(digest.digest(), "AES")
    }

    fun encryptMessage(plaintext: String, sharedKey: SecretKey): String {
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, sharedKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return "$KEY_PREFIX${b64UrlEncode(iv)}:${b64UrlEncode(ct)}"
    }

    fun decryptMessage(envelope: String, sharedKey: SecretKey): String? {
        if (!envelope.startsWith(KEY_PREFIX)) return envelope
        return try {
            val parts = envelope.removePrefix(KEY_PREFIX).split(":")
            if (parts.size != 2) return null
            val iv = b64UrlDecode(parts[0])
            val ct = b64UrlDecode(parts[1])
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, sharedKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun isEncryptedEnvelope(text: String): Boolean = text.startsWith(KEY_PREFIX)

    fun generateLinkoId(): String {
        fun seg(len: Int) = buildString(len) {
            repeat(len) { append(ID_CHARS[secureRandom.nextInt(ID_CHARS.length)]) }
        }
        return "LNK-${seg(4)}-${seg(4)}"
    }

    fun generateSecretBackupKey(): String {
        fun seg(len: Int) = buildString(len) {
            repeat(len) { append(LINKO_KEY_CHARS[secureRandom.nextInt(LINKO_KEY_CHARS.length)]) }
        }
        return "LINKO-${seg(4)}-${seg(4)}-${seg(4)}-${seg(4)}"
    }

    fun normalizeBackupKey(raw: String): String =
        raw.trim().uppercase().replace(Regex("\\s+"), "")

    fun sha256Hex(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashRecoveryKey(rawKey: String): String =
        sha256Hex(normalizeBackupKey(rawKey))

    fun deriveProofHash(keyHash: String): String =
        sha256Hex("$keyHash:linko-proof-v1")

    fun encryptBackupPayload(jsonPlaintext: String, secretBackupKey: String): String {
        val normalized = normalizeBackupKey(secretBackupKey)
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val key = derivePbkdf2Key(normalized, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(jsonPlaintext.toByteArray(Charsets.UTF_8))
        return "$BACKUP_PREFIX${b64UrlEncode(salt)}:${b64UrlEncode(iv)}:${b64UrlEncode(ct)}"
    }

    fun decryptBackupPayload(encryptedContent: String, secretBackupKey: String): String? {
        val trimmed = encryptedContent.trim()
        if (!trimmed.startsWith(BACKUP_PREFIX)) return null
        return try {
            val parts = trimmed.removePrefix(BACKUP_PREFIX).split(":")
            if (parts.size != 3) return null
            val salt = b64UrlDecode(parts[0])
            val iv = b64UrlDecode(parts[1])
            val ct = b64UrlDecode(parts[2])
            val key = derivePbkdf2Key(normalizeBackupKey(secretBackupKey), salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun derivePbkdf2Key(password: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
