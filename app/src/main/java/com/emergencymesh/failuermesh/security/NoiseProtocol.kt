package com.emergencymesh.failuermesh.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class NoiseProtocol {
    companion object {
        private const val KEY_SIZE = 256
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH = 16
        private const val KEY_ALIAS = "EmergencyMeshKey"
    }

    private var keyPair: KeyPair? = null
    private var sharedSecret: ByteArray? = null
    private val random = SecureRandom()

    fun generateKeyPair(): KeyPair {
        val keyPairGenerator = KeyPairGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_EC,
            "AndroidKeyStore"
        )

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_AGREE_KEY or KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .build()

        keyPairGenerator.initialize(spec)
        keyPair = keyPairGenerator.generateKeyPair()
        return keyPair!!
    }

    fun performKeyExchange(peerPublicKey: java.security.PublicKey): ByteArray {
        val keyAgreement = KeyAgreement.getInstance("ECDH")
        val privateKey = keyPair?.private ?: throw IllegalStateException("Key pair not generated")
        
        keyAgreement.init(privateKey)
        keyAgreement.doPhase(peerPublicKey, true)
        sharedSecret = keyAgreement.generateSecret()
        return sharedSecret!!
    }

    fun encryptMessage(message: ByteArray): EncryptedMessage {
        val iv = ByteArray(GCM_IV_LENGTH)
        random.nextBytes(iv)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = SecretKeySpec(sharedSecret!!, "AES")
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH * 8, iv)

        cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec)
        val encryptedData = cipher.doFinal(message)

        return EncryptedMessage(
            encryptedData = encryptedData,
            iv = iv,
            tag = encryptedData.takeLast(GCM_TAG_LENGTH).toByteArray()
        )
    }

    fun decryptMessage(encryptedMessage: EncryptedMessage): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val keySpec = SecretKeySpec(sharedSecret!!, "AES")
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH * 8, encryptedMessage.iv)

        cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec)
        return cipher.doFinal(encryptedMessage.encryptedData)
    }

    fun getPublicKey(): java.security.PublicKey? {
        return keyPair?.public
    }

    fun isInitialized(): Boolean {
        return keyPair != null && sharedSecret != null
    }
}

data class EncryptedMessage(
    val encryptedData: ByteArray,
    val iv: ByteArray,
    val tag: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as EncryptedMessage

        if (!encryptedData.contentEquals(other.encryptedData)) return false
        if (!iv.contentEquals(other.iv)) return false
        if (!tag.contentEquals(other.tag)) return false

        return true
    }

    override fun hashCode(): Int {
        var result = encryptedData.contentHashCode()
        result = 31 * result + iv.contentHashCode()
        result = 31 * result + tag.contentHashCode()
        return result
    }
} 