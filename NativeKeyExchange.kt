package com.example.wifivoice

class SessionKeys(
    val txKey: ByteArray,
    val rxKey: ByteArray
) {
    fun wipe() {
        txKey.fill(0)
        rxKey.fill(0)
    }
}

class EphemeralKeyPair(
    val publicKey: ByteArray,
    val secretKey: ByteArray
) {
    fun wipeSecret() {
        secretKey.fill(0)
    }
}

object NativeKeyExchange {
    init {
        System.loadLibrary("wifi_voice")
    }

    fun generateKeypair(): EphemeralKeyPair {
        val raw = nativeGenerateKeypair()
            ?: error("No se pudo generar el par de claves X25519")
        val pk = raw.copyOfRange(0, 32)
        val sk = raw.copyOfRange(32, 64)
        raw.fill(0)
        return EphemeralKeyPair(pk, sk)
    }

    fun deriveSessionKeys(
        isCaller: Boolean,
        local: EphemeralKeyPair,
        peerPublicKey: ByteArray
    ): SessionKeys {
        require(peerPublicKey.size == 32) { "La clave pública remota debe medir 32 bytes" }
        val raw = nativeDeriveSessionKeys(
            isCaller = isCaller,
            myPk = local.publicKey,
            mySk = local.secretKey,
            peerPk = peerPublicKey
        ) ?: error("Clave pública remota rechazada por crypto_kx")
        local.wipeSecret()
        val tx = raw.copyOfRange(0, 32)
        val rx = raw.copyOfRange(32, 64)
        raw.fill(0)
        return SessionKeys(txKey = tx, rxKey = rx)
    }

    private external fun nativeGenerateKeypair(): ByteArray?
    private external fun nativeDeriveSessionKeys(
        isCaller: Boolean,
        myPk: ByteArray,
        mySk: ByteArray,
        peerPk: ByteArray
    ): ByteArray?
}
