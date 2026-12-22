private fun startWifiCall(
    isCaller: Boolean,
    localKeypair: EphemeralKeyPair,
    peerPublicKey: ByteArray
) {
    val sessionKeys = NativeKeyExchange.deriveSessionKeys(
        isCaller = isCaller,
        local = localKeypair,
        peerPublicKey = peerPublicKey
    )

    VoiceCallService.start(
        context = this,
        localPort = 45000,
        peerIp = "192.168.1.50",
        peerPort = 45000,
        txKey32 = sessionKeys.txKey,
        rxKey32 = sessionKeys.rxKey
    )
    sessionKeys.wipe()
}
