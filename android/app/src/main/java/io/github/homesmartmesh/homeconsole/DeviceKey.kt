package io.github.homesmartmesh.homeconsole

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** The key that identifies this phone to Silent. */
internal interface DeviceKey {
    /** The public half, X.509 DER. */
    fun public(): ByteArray

    /** ECDSA with SHA-256, DER. */
    fun sign(data: ByteArray): ByteArray
}

/**
 * Made once in the secure hardware of the phone, which never gives the private half out, not even to this app.
 * An app update keeps it. A new installation makes another one.
 */
internal object PhoneKey : DeviceKey {
    private const val Store = "AndroidKeyStore"
    private const val Alias = "silent-device"

    @Synchronized
    override fun public(): ByteArray {
        val store = KeyStore.getInstance(Store).apply { load(null) }
        store.getCertificate(Alias)?.let { return it.publicKey.encoded }
        return try {
            make(strongBox = true)
        } catch (_: StrongBoxUnavailableException) {
            make(strongBox = false)
        }
    }

    override fun sign(data: ByteArray): ByteArray {
        val store = KeyStore.getInstance(Store).apply { load(null) }
        return Signature.getInstance("SHA256withECDSA").run {
            initSign(store.getKey(Alias, null) as PrivateKey)
            update(data)
            sign()
        }
    }

    private fun make(strongBox: Boolean): ByteArray {
        val wanted = KeyGenParameterSpec.Builder(Alias, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setIsStrongBoxBacked(strongBox)
            .build()
        return KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, Store).run {
            initialize(wanted)
            generateKeyPair().public.encoded
        }
    }
}

/** The code of a public key, computed the same way on Silent. The owner types it there to approve the phone. */
internal fun deviceCode(key: ByteArray): String {
    val letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    val hash = MessageDigest.getInstance("SHA-256").digest(key)
    return (0 until 12).map { place ->
        val bit = place * 5
        val pair = (hash[bit / 8].toInt() and 0xFF shl 8) or (hash[bit / 8 + 1].toInt() and 0xFF)
        letters[pair shr (11 - bit % 8) and 31]
    }.joinToString("").chunked(4).joinToString("-")
}
