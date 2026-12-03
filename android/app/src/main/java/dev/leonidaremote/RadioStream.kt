package dev.leonidaremote

import android.net.Network
import dev.leonidaremote.research.RadioPcm
import java.io.BufferedInputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.InetAddress
import java.net.Socket
import java.util.Locale

/** Limited RTSP/RTP sender for the original pinned LeonidaVI receiver. */
internal class RadioStream(private val network: Network, private val host: String) : AutoCloseable {
    private val socket: Socket = network.socketFactory.createSocket()
    private val udp = DatagramSocket(null)
    private lateinit var input: BufferedInputStream
    private var cseq = 0
    private var session: String? = null
    private var port = 0
    private var sequence = 0
    private var timestamp = 0L
    private var first = true
    private val ssrc = java.security.SecureRandom().nextInt()
    private val url = "rtsp://$host/1"

    private fun request(method: String, headers: Map<String,String> = emptyMap(), body: String = "", target: String = url): Map<String,String> {
        val bytes = body.toByteArray(Charsets.US_ASCII)
        val id = ++cseq
        val text = buildString {
            append("$method $target RTSP/1.0\r\nCSeq: $id\r\nUser-Agent: LeonidaRemote/1\r\n")
            session?.let { append("Session: $it\r\n") }
            for ((k,v) in headers) append("$k: $v\r\n")
            append("Content-Length: ${bytes.size}\r\n\r\n")
        }
        socket.getOutputStream().apply { write(text.toByteArray(Charsets.US_ASCII)); write(bytes); flush() }
        fun line(): String {
            val out = java.io.ByteArrayOutputStream()
            while (out.size() < 4096) {
                val b = input.read()
                check(b >= 0) { "Radio receiver closed connection" }
                if (b == 10) return out.toString("US-ASCII").trimEnd('\r')
                out.write(b)
            }
            error("Oversized RTSP header")
        }
        val status = line()
        check(status.startsWith("RTSP/1.0 200 ")) { "Radio $method rejected: ${status.take(80)}" }
        val fields = linkedMapOf<String,String>()
        var ended = false
        repeat(64) {
            if (!ended) {
                val raw = line()
                if (raw.isEmpty()) ended = true else {
                    val at = raw.indexOf(':')
                    check(at > 0)
                    fields[raw.substring(0,at).lowercase(Locale.US)] = raw.substring(at+1).trim()
                }
            }
        }
        check(ended && fields["cseq"]?.toIntOrNull() == id) { "Invalid RTSP response" }
        val length = fields["content-length"]?.toIntOrNull() ?: 0
        check(length in 0..65536)
        var left = length
        val buf = ByteArray(4096)
        while (left > 0) { val n = input.read(buf,0,minOf(left,buf.size)); check(n > 0); left -= n }
        return fields
    }

    fun start() {
        socket.soTimeout = 2500
        socket.connect(InetSocketAddress(host, 5000), 2500)
        input = BufferedInputStream(socket.getInputStream())
        val options = request("OPTIONS", target = "*")
        check(options["server"]?.startsWith("AirTunes/") == true &&
            options["public"]?.contains("ANNOUNCE") == true) { "Expected original AirTunes-compatible receiver" }
        network.bindSocket(udp)
        udp.bind(InetSocketAddress(0))
        request("ANNOUNCE", mapOf("Content-Type" to "application/sdp"), RadioPcm.announcement(socket.localAddress.hostAddress ?: error("No local address")))
        // The pinned receiver explicitly accepts absent/zero sender timing and control ports.
        val setup = request("SETUP", mapOf("Transport" to "RTP/AVP/UDP;unicast;mode=record;control_port=0;timing_port=0"))
        session = setup["session"]?.substringBefore(';')?.trim()?.takeIf { it == "1" } ?: error("Unexpected receiver session")
        port = Regex("(?:^|;)server_port=(\\d+)").find(setup["transport"].orEmpty())?.groupValues?.get(1)?.toIntOrNull()
            ?.takeIf { it in 1..65535 } ?: error("Missing receiver audio port")
        udp.connect(InetAddress.getByName(host),port)
        request("RECORD", mapOf("Range" to "npt=0-", "RTP-Info" to "seq=0;rtptime=0"))
        request("SET_PARAMETER", mapOf("Content-Type" to "text/parameters"), "volume: -20.000000\r\n")
    }

    fun send(pcm: ByteArray) {
        check(port > 0)
        val packet = RadioPcm.packet(sequence, timestamp, ssrc, pcm, first)
        udp.send(DatagramPacket(packet, packet.size))
        sequence = (sequence + 1) and 65535
        timestamp = (timestamp + RadioPcm.FRAMES) and 0xffffffffL
        first = false
    }
    override fun close() {
        try { if (session != null) runCatching { request("TEARDOWN") } }
        finally { udp.close(); socket.close() }
    }
}
