package com.example.wifivoice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest

data class HandshakeOutcome(
    val peerIp: String,
    val sessionKeys: SessionKeys,
    val verificationCode: String
)

object TcpKeyHandshake {
    private const val PROTOCOL_VERSION: Byte = 1
    private const val ROLE_CALLER: Byte = 1
    private const val ROLE_CALLEE: Byte = 2
    private const val FRAME_SIZE = 38 // 4 magic + 1 ver + 1 role + 32 pubkey
    private const val IO_TIMEOUT_MS = 10_000
    private val MAGIC = byteArrayOf('W'.code.toByte(), 'V'.code.toByte(), 'K'.code.toByte(), '1'.code.toByte())

    suspend fun initiateAsCaller(
        peerIp: String,
        controlPort: Int = 45001
    ): HandshakeOutcome = withContext(Dispatchers.IO) {
        val local = NativeKeyExchange.generateKeypair()
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(peerIp, controlPort), IO_TIMEOUT_MS)
                socket.soTimeout = IO_TIMEOUT_MS
                socket.tcpNoDelay = true

                val out = DataOutputStream(socket.getOutputStream())
                val input = DataInputStream(socket.getInputStream())

                out.write(encodeFrame(ROLE_CALLER, local.publicKey))
                out.flush()

                val peerPk = readAndValidateFrame(input, expectedRole = ROLE_CALLEE)
                val keys = NativeKeyExchange.deriveSessionKeys(
                    isCaller = true,
                    local = local,
                    peerPublicKey = peerPk
                )
                HandshakeOutcome(
                    peerIp = peerIp,
                    sessionKeys = keys,
                    verificationCode = computeShortCode(local.publicKey, peerPk)
                )
            }
        } finally {
            local.wipeSecret()
        }
    }

    suspend fun acceptAsCallee(
        controlPort: Int = 45001
    ): HandshakeOutcome = withContext(Dispatchers.IO) {
        val local = NativeKeyExchange.generateKeypair()
        try {
            ServerSocket().use { server ->
                server.reuseAddress = true
                server.bind(InetSocketAddress(controlPort))
                server.soTimeout = 60_000

                server.accept().use { socket ->
                    socket.soTimeout = IO_TIMEOUT_MS
                    socket.tcpNoDelay = true

                    val input = DataInputStream(socket.getInputStream())
                    val out = DataOutputStream(socket.getOutputStream())

                    val peerPk = readAndValidateFrame(input, expectedRole = ROLE_CALLER)
                    out.write(encodeFrame(ROLE_CALLEE, local.publicKey))
                    out.flush()

                    val remoteIp = socket.inetAddress.hostAddress
                        ?: error("No se pudo obtener la IP remota")
                    val keys = NativeKeyExchange.deriveSessionKeys(
                        isCaller = false,
                        local = local,
                        peerPublicKey = peerPk
                    )
                    HandshakeOutcome(
                        peerIp = remoteIp,
                        sessionKeys = keys,
                        verificationCode = computeShortCode(local.publicKey, peerPk)
                    )
                }
            }
        } finally {
            local.wipeSecret()
        }
    }

    private fun encodeFrame(role: Byte, publicKey32: ByteArray): ByteArray {
        require(publicKey32.size == 32) { "La clave pública debe medir 32 bytes" }
        return ByteBuffer.allocate(FRAME_SIZE)
            .put(MAGIC)
            .put(PROTOCOL_VERSION)
            .put(role)
            .put(publicKey32)
            .array()
    }

    private fun readAndValidateFrame(input: DataInputStream, expectedRole: Byte): ByteArray {
        val buf = ByteArray(FRAME_SIZE)
        input.readFully(buf)

        for (i in MAGIC.indices) {
            if (buf[i] != MAGIC[i]) {
                error("Cabecera de señalización inválida")
            }
        }
        if (buf[4] != PROTOCOL_VERSION) {
            error("Versión de protocolo incompatible: ${buf[4]}")
        }
        if (buf[5] != expectedRole) {
            error("Rol remoto inesperado: ${buf[5]}")
        }
        return buf.copyOfRange(6, FRAME_SIZE)
    }

    /* Orden lexicográfico para que ambos equipos calculen exactamente el mismo código */
    private fun computeShortCode(pkA: ByteArray, pkB: ByteArray): String {
        val aFirst = compareUnsigned(pkA, pkB) <= 0
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(if (aFirst) pkA else pkB)
        digest.update(if (aFirst) pkB else pkA)
        val hash = digest.digest()
        val num = ByteBuffer.wrap(hash, 0, 4).int.toLong() and 0x7FFF_FFFFL
        return (num % 1_000_000L).toString().padStart(6, '0')
    }

    private fun compareUnsigned(a: ByteArray, b: ByteArray): Int {
        for (i in a.indices) {
            val diff = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
            if (diff != 0) return diff
        }
        return 0
    }
}
