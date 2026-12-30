package com.example.mesh

import android.content.Context
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Real ECDH (P-256) + AES-256-GCM encryption for private direct Offline Mesh DMs.
 * Relaying intermediate phones only see ciphertext — only the sender and intended recipient
 * can derive the shared AES-256 session key.
 */
object MeshCrypto {
    private const val PREFS = "linko_mesh_crypto"
    private const val KEY_PRIV = "ec_priv_pkcs8"
    private const val KEY_PUB = "ec_pub_x509"
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128

    private var cachedKeyPair: KeyPair? = null

    @Synchronized
    fun getOrCreateKeyPair(context: Context): KeyPair {
        cachedKeyPair?.let { return it }
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val privB64 = sp.getString(KEY_PRIV, null)
        val pubB64 = sp.getString(KEY_PUB, null)
        if (!privB64.isNullOrBlank() && !pubB64.isNullOrBlank()) {
            val loaded = runCatching {
                val kf = KeyFactory.getInstance("EC")
                val priv: PrivateKey = kf.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(privB64, Base64.NO_WRAP)))
                val pub: PublicKey = kf.generatePublic(X509EncodedKeySpec(Base64.decode(pubB64, Base64.NO_WRAP)))
                KeyPair(pub, priv)
            }.getOrNull()
            if (loaded != null) {
                cachedKeyPair = loaded
                return loaded
            }
        }
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val pair = kpg.generateKeyPair()
        sp.edit()
            .putString(KEY_PRIV, Base64.encodeToString(pair.private.encoded, Base64.NO_WRAP))
            .putString(KEY_PUB, Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP))
            .apply()
        cachedKeyPair = pair
        return pair
    }

    fun myPublicKeyBase64(context: Context): String {
        return Base64.encodeToString(getOrCreateKeyPair(context).public.encoded, Base64.NO_WRAP)
    }

    private fun deriveSharedKey(myPrivate: PrivateKey, peerPublicBase64: String): SecretKeySpec? {
        return runCatching {
            val peerBytes = Base64.decode(peerPublicBase64, Base64.NO_WRAP)
            val peerPub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(peerBytes))
            val ka = KeyAgreement.getInstance("ECDH")
            ka.init(myPrivate)
            ka.doPhase(peerPub, true)
            val secret = ka.generateSecret()
            val aesBytes = MessageDigest.getInstance("SHA-256").digest(secret)
            SecretKeySpec(aesBytes, "AES")
        }.getOrNull()
    }

    fun encrypt(context: Context, peerPublicBase64: String, plaintext: String): String? {
        if (peerPublicBase64.isBlank()) return null
        return runCatching {
            val key = deriveSharedKey(getOrCreateKeyPair(context).private, peerPublicBase64) ?: return null
            val iv = ByteArray(GCM_IV_LEN)
            SecureRandom().nextBytes(iv)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + ct.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ct, 0, combined, iv.size, ct.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrNull()
    }

    fun decrypt(context: Context, peerPublicBase64: String, ciphertextBase64: String): String? {
        if (peerPublicBase64.isBlank() || ciphertextBase64.isBlank()) return null
        return runCatching {
            val key = deriveSharedKey(getOrCreateKeyPair(context).private, peerPublicBase64) ?: return null
            val combined = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LEN) return null
            val iv = combined.copyOfRange(0, GCM_IV_LEN)
            val ct = combined.copyOfRange(GCM_IV_LEN, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }
}
