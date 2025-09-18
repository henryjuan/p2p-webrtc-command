package com.example.p2pwebrtc

import android.util.Base64
import org.bouncycastle.crypto.AsymmetricCipherKeyPair
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class EncryptionManager {
    private val secureRandom = SecureRandom()
    private var keyPair: AsymmetricCipherKeyPair? = null
    private var sharedKey: ByteArray? = null

    fun ensureLocalKey(): String {
        if (keyPair == null) {
            keyPair = generateKeyPair()
        }
        val publicKey = keyPair!!.public as X25519PublicKeyParameters
        return Base64.encodeToString(publicKey.encoded, Base64.NO_WRAP)
    }

    fun regenerateLocalKey(): String {
        keyPair = null
        clearSharedSecret()
        return ensureLocalKey()
    }

    fun resetRemoteKey(remoteKeyBase64: String) {
        val currentKeyPair = keyPair ?: throw IllegalStateException("Local key pair missing")
        val remoteBytes = Base64.decode(remoteKeyBase64, Base64.NO_WRAP)
        val agreement = X25519Agreement()
        agreement.init(currentKeyPair.private)
        val sharedSecret = ByteArray(agreement.agreementSize)
        agreement.calculateAgreement(X25519PublicKeyParameters(remoteBytes, 0), sharedSecret, 0)
        sharedKey = deriveKey(sharedSecret)
    }

    fun clearSharedSecret() {
        sharedKey?.fill(0)
        sharedKey = null
    }

    fun encrypt(plainText: String): String {
        val key = sharedKey ?: throw IllegalStateException("Shared key not established")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val nonce = ByteArray(12)
        secureRandom.nextBytes(nonce)
        val gcmSpec = GCMParameterSpec(128, nonce)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), gcmSpec)
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(nonce.size + cipherBytes.size)
        System.arraycopy(nonce, 0, payload, 0, nonce.size)
        System.arraycopy(cipherBytes, 0, payload, nonce.size, cipherBytes.size)
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    fun decrypt(payloadBase64: String): String {
        val key = sharedKey ?: throw IllegalStateException("Shared key not established")
        val payload = Base64.decode(payloadBase64, Base64.NO_WRAP)
        require(payload.size > 12) { "Payload too short" }
        val nonce = payload.copyOfRange(0, 12)
        val cipherBytes = payload.copyOfRange(12, payload.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(128, nonce)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), gcmSpec)
        val plainBytes = cipher.doFinal(cipherBytes)
        return plainBytes.toString(Charsets.UTF_8)
    }

    private fun generateKeyPair(): AsymmetricCipherKeyPair {
        val generator = X25519KeyPairGenerator()
        generator.init(X25519KeyGenerationParameters(secureRandom))
        return generator.generateKeyPair()
    }

    private fun deriveKey(sharedSecret: ByteArray): ByteArray {
        val hkdf = HKDFBytesGenerator(SHA256Digest())
        hkdf.init(HKDFParameters(sharedSecret, null, "p2p-webrtc-chat".toByteArray()))
        val derivedKey = ByteArray(32)
        hkdf.generateBytes(derivedKey, 0, derivedKey.size)
        return derivedKey
    }
}
