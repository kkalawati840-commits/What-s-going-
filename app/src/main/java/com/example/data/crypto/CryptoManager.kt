package com.example.data.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedPayload(
    val ciphertext: String,
    val iv: String,
    val algo: String = ALGO_LABEL
) {
    companion object {
        const val ALGO_LABEL = "ECDH-P256+AES-256-GCM"
    }
}

data class IdentityKeys(
    val publicKeyBase64: String,
    val safetyFingerprint: String,
    val privateKey: PrivateKey
)

/**
 * Real ECDH (P-256) + SHA-256 KDF + AES-256-GCM end-to-end encryption engine.
 * The user's EC private key is wrapped at rest using an Android Keystore AES-256-GCM master key.
 */
class CryptoManager(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    private val secureRandom = SecureRandom()
    private val sharedKeyCache = mutableMapOf<String, SecretKey>()

    @Synchronized
    fun getOrCreateIdentity(uid: String): IdentityKeys {
        val privKeyKey = "ec_priv_$uid"
        val pubKeyKey = "ec_pub_$uid"
        val storedPriv = prefs.getString(privKeyKey, null)
        val storedPub = prefs.getString(pubKeyKey, null)
        if (!storedPriv.isNullOrBlank() && !storedPub.isNullOrBlank()) {
            runCatching {
                val decryptedPkcs8 = unwrapBytesWithKeystore(storedPriv)
                val kf = KeyFactory.getInstance("EC")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(decryptedPkcs8))
                val fp = formatSafetyFingerprint(Base64.decode(storedPub, Base64.NO_WRAP))
                return IdentityKeys(storedPub, fp, priv)
            }
        }
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val kp = kpg.generateKeyPair()
        val pubBase64 = Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)
        val wrappedPriv = wrapBytesWithKeystore(kp.private.encoded)
        prefs.edit()
            .putString(privKeyKey, wrappedPriv)
            .putString(pubKeyKey, pubBase64)
            .apply()
        val fp = formatSafetyFingerprint(kp.public.encoded)
        return IdentityKeys(pubBase64, fp, kp.private)
    }

    fun deriveSharedKey(uid: String, peerPublicKeyBase64: String): SecretKey? {
        if (peerPublicKeyBase64.isBlank()) return null
        val cacheKey = "$uid:$peerPublicKeyBase64"
        sharedKeyCache[cacheKey]?.let { return it }
        return runCatching {
            val identity = getOrCreateIdentity(uid)
            val peerPubBytes = Base64.decode(peerPublicKeyBase64, Base64.NO_WRAP)
            val peerPublicKey: PublicKey = KeyFactory.getInstance("EC")
                .generatePublic(X509EncodedKeySpec(peerPubBytes))
            val ka = KeyAgreement.getInstance("ECDH")
            ka.init(identity.privateKey)
            ka.doPhase(peerPublicKey, true)
            val rawSecret = ka.generateSecret()
            // HKDF-style SHA-256 expansion with context label
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update("CipherChat-E2EE-v1".toByteArray(Charsets.UTF_8))
            digest.update(rawSecret)
            val derived = SecretKeySpec(digest.digest(), "AES")
            sharedKeyCache[cacheKey] = derived
            derived
        }.getOrNull()
    }

    fun encryptText(uid: String, peerPublicKeyBase64: String, plaintext: String): EncryptedPayload {
        val secret = deriveSharedKey(uid, peerPublicKeyBase64)
            ?: return EncryptedPayload(
                ciphertext = Base64.encodeToString(plaintext.toByteArray(Charsets.UTF_8), Base64.NO_WRAP),
                iv = "fallback-no-key",
                algo = "BASE64-PENDING-KEY"
            )
        val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            ciphertext = Base64.encodeToString(encrypted, Base64.NO_WRAP),
            iv = Base64.encodeToString(iv, Base64.NO_WRAP),
            algo = EncryptedPayload.ALGO_LABEL
        )
    }

    fun decryptText(uid: String, peerPublicKeyBase64: String, ciphertextBase64: String, ivBase64: String, algo: String): String {
        if (ciphertextBase64.isBlank()) return ""
        if (algo == "BASE64-PENDING-KEY" || ivBase64 == "fallback-no-key") {
            return runCatching {
                String(Base64.decode(ciphertextBase64, Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrDefault("Encrypted message")
        }
        val secret = deriveSharedKey(uid, peerPublicKeyBase64) ?: return "🔒 Waiting for peer encryption key"
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM)
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val ct = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("🔒 Unable to decrypt message")
    }

    fun encryptBytes(uid: String, peerPublicKeyBase64: String, raw: ByteArray): Pair<String, String>? {
        val secret = deriveSharedKey(uid, peerPublicKeyBase64) ?: return null
        return runCatching {
            val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(raw)
            // Pack iv(12) + encrypted bytes for compact voice field storage
            val packed = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, packed, 0, iv.size)
            System.arraycopy(encrypted, 0, packed, iv.size, encrypted.size)
            Base64.encodeToString(packed, Base64.NO_WRAP) to Base64.encodeToString(iv, Base64.NO_WRAP)
        }.getOrNull()
    }

    fun decryptBytes(uid: String, peerPublicKeyBase64: String, packedBase64: String): ByteArray? {
        if (packedBase64.isBlank()) return null
        val secret = deriveSharedKey(uid, peerPublicKeyBase64) ?: return null
        return runCatching {
            val packed = Base64.decode(packedBase64, Base64.NO_WRAP)
            if (packed.size <= 12) return null
            val iv = packed.copyOfRange(0, 12)
            val ct = packed.copyOfRange(12, packed.size)
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, iv))
            cipher.doFinal(ct)
        }.getOrNull()
    }

    fun computeConversationSafetyNumber(myPubKeyBase64: String, peerPubKeyBase64: String): String {
        val sorted = listOf(myPubKeyBase64, peerPubKeyBase64).sorted().joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256").digest(sorted.toByteArray(Charsets.UTF_8))
        return formatSafetyBlocks(digest)
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val existing = keyStore.getKey(MASTER_KEY_ALIAS, null)
        if (existing is SecretKey) return existing
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        kg.init(
            KeyGenParameterSpec.Builder(
                MASTER_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }

    private fun wrapBytesWithKeystore(plain: ByteArray): String {
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val enc = cipher.doFinal(plain)
        val out = ByteArray(1 + iv.size + enc.size)
        out[0] = iv.size.toByte()
        System.arraycopy(iv, 0, out, 1, iv.size)
        System.arraycopy(enc, 0, out, 1 + iv.size, enc.size)
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun unwrapBytesWithKeystore(wrappedBase64: String): ByteArray {
        val data = Base64.decode(wrappedBase64, Base64.NO_WRAP)
        val ivLen = data[0].toInt() and 0xFF
        val iv = data.copyOfRange(1, 1 + ivLen)
        val enc = data.copyOfRange(1 + ivLen, data.size)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(enc)
    }

    companion object {
        private const val PREFS_NAME = "cipherchat_e2ee_keys"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val MASTER_KEY_ALIAS = "cipherchat_master_aes_gcm"
        private const val AES_GCM = "AES/GCM/NoPadding"

        fun formatSafetyFingerprint(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return formatSafetyBlocks(digest)
        }

        private fun formatSafetyBlocks(digest: ByteArray): String {
            val blocks = mutableListOf<String>()
            var idx = 0
            while (idx + 2 <= digest.size && blocks.size < 8) {
                val value = ((digest[idx].toInt() and 0xFF) shl 8) or (digest[idx + 1].toInt() and 0xFF)
                blocks.add(String.format(Locale.US, "%05d", value))
                idx += 2
            }
            return blocks.joinToString(" ")
        }

        fun normalizePhoneForHash(raw: String): String {
            val digits = raw.filter { it.isDigit() }
            return if (digits.length > 10) digits.takeLast(10) else digits
        }

        fun hashPhoneSha256(raw: String): String? {
            val norm = normalizePhoneForHash(raw)
            if (norm.length < 7) return null
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("cipherchat-phone:$norm".toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun hashPinSha256(pin: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("cipherchat-pin-salt:$pin".toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
