package com.hurstia.monitor

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** Ключ ECDSA P-256 в Android Keystore: закрытая часть не покидает защищённое хранилище телефона. */
class DeviceKey private constructor(private val secret: PrivateKey, override val spki: ByteArray) : Signer {
    override fun sign(data: ByteArray): ByteArray =
        Signature.getInstance("SHA256withECDSA").run { initSign(secret); update(data); sign() }

    companion object {
        private const val STORE = "AndroidKeyStore"
        private const val ALIAS = "hurstia_device"

        /** Есть ключ — берёт его, нет — null, а с [create] создаёт. */
        fun load(create: Boolean): DeviceKey? {
            val ks = KeyStore.getInstance(STORE).apply { load(null) }
            if (!ks.containsAlias(ALIAS)) {
                if (!create) return null
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE).run {
                    initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                        .setDigests(KeyProperties.DIGEST_SHA256)
                        .build())
                    generateKeyPair()
                }
            }
            return DeviceKey(ks.getKey(ALIAS, null) as PrivateKey, ks.getCertificate(ALIAS).publicKey.encoded)
        }
    }
}
