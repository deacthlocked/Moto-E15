import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

private fun callPeerOverWifi(peerIp: String) {
    lifecycleScope.launch {
        val result = TcpKeyHandshake.initiateAsCaller(peerIp = peerIp, controlPort = 45001)
        showVerificationCode(result.verificationCode) // p. ej. "482910"
        VoiceCallService.start(
            context = this@CallActivity,
            localPort = 45000,
            peerIp = result.peerIp,
            peerPort = 45000,
            txKey32 = result.sessionKeys.txKey,
            rxKey32 = result.sessionKeys.rxKey
        )
        result.sessionKeys.wipe()
    }
}

private fun waitForIncomingWifiCall() {
    lifecycleScope.launch {
        val result = TcpKeyHandshake.acceptAsCallee(controlPort = 45001)
        showVerificationCode(result.verificationCode)
        VoiceCallService.start(
            context = this@CallActivity,
            localPort = 45000,
            peerIp = result.peerIp,
            peerPort = 45000,
            txKey32 = result.sessionKeys.txKey,
            rxKey32 = result.sessionKeys.rxKey
        )
        result.sessionKeys.wipe()
    }
}
