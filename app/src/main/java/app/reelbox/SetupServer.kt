package app.reelbox

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * "Set up from your phone": while that screen is open on the TV, a tiny web page runs on the TV
 * (home network only). Your phone opens it, by the QR code or the address, and sends the sign-in,
 * and from the StreamMe app also your profiles, My List and settings. A one-time code shown on the
 * TV protects it; it stops after 10 minutes, after it's used, or after five wrong codes.
 */
class SetupServer(private val onSetup: (String) -> Unit) {
    private var sock: ServerSocket? = null
    @Volatile private var running = false
    private var wrong = 0
    val code: String = (SecureRandom().nextInt(900000) + 100000).toString()
    var port = 0; private set

    fun start(): Boolean {
        for (p in (8790..8799) + 0) {
            try { sock = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(p)) }; break } catch (_: Exception) {}
        }
        val s = sock ?: return false
        port = s.localPort
        running = true
        Thread {
            val until = System.currentTimeMillis() + 10 * 60_000L
            s.soTimeout = 1000
            while (running && System.currentTimeMillis() < until) {
                val c = try { s.accept() } catch (_: java.net.SocketTimeoutException) { continue } catch (_: Exception) { break }
                try { handle(c) } catch (_: Exception) {} finally { try { c.close() } catch (_: Exception) {} }
            }
            stop()
        }.apply { isDaemon = true }.start()
        return true
    }

    fun stop() { running = false; try { sock?.close() } catch (_: Exception) {}; sock = null }

    private fun same(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    private fun handle(c: Socket) {
        c.soTimeout = 8000
        val inp = BufferedInputStream(c.getInputStream())
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n") && head.length < 8192) { val b = inp.read(); if (b < 0) break; head.append(b.toChar()) }
        val lines = head.toString().split("\r\n")
        val req = lines.firstOrNull()?.split(" ") ?: return
        val method = req.getOrNull(0) ?: return
        val path = req.getOrNull(1) ?: "/"
        val len = lines.firstOrNull { it.startsWith("Content-Length:", true) }?.substringAfter(":")?.trim()?.toIntOrNull() ?: 0
        val out = c.getOutputStream()
        when {
            method == "OPTIONS" -> send(out, 204, "text/plain", "")
            method == "GET" && (path == "/" || path.startsWith("/?")) -> send(out, 200, "text/html; charset=utf-8", page())
            method == "POST" && path.startsWith("/setup") -> {
                if (len <= 0 || len > 4_000_000) { send(out, 400, "application/json", "{\"ok\":false}"); return }
                val body = ByteArray(len); var got = 0
                while (got < len) { val n = inp.read(body, got, len - got); if (n < 0) break; got += n }
                val o = try { JSONObject(String(body, 0, got, Charsets.UTF_8)) } catch (_: Exception) { null }
                if (o == null || !same(o.optString("code"), code)) {
                    wrong++
                    send(out, 403, "application/json", "{\"ok\":false,\"why\":\"code\"}")
                    if (wrong >= 5) stop()
                    return
                }
                o.remove("code")
                send(out, 200, "application/json", "{\"ok\":true}")
                stop()
                onSetup(o.toString())
            }
            else -> send(out, 404, "text/plain", "Not found")
        }
    }

    private fun send(out: OutputStream, status: Int, type: String, body: String) {
        val b = body.toByteArray(Charsets.UTF_8)
        val msg = when (status) { 200 -> "OK"; 204 -> "No Content"; 400 -> "Bad Request"; 403 -> "Forbidden"; else -> "Not Found" }
        out.write(("HTTP/1.1 $status $msg\r\nContent-Type: $type\r\nContent-Length: ${b.size}\r\nCache-Control: no-store\r\n" +
            "Access-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: POST, GET, OPTIONS\r\nAccess-Control-Allow-Headers: Content-Type\r\nConnection: close\r\n\r\n").toByteArray())
        out.write(b); out.flush()
    }

    /** the page your phone opens: sign in here, or hand over to the StreamMe app on the phone */
    private fun page(): String {
        val sv = L.sv
        fun t(en: String, s: String) = if (sv) s else en
        val app = "streamme://setup?h=" + java.net.URLEncoder.encode("${address()}:$port", "UTF-8") + "&c=" + code
        return """<!DOCTYPE html><html lang="${if (sv) "sv" else "en"}"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>StreamMe</title>
<style>body{margin:0;background:#0a0a0d;color:#ececf1;font:16px system-ui,-apple-system,Segoe UI,Roboto,sans-serif}main{max-width:460px;margin:0 auto;padding:28px 20px}
h1{font-size:24px;margin:0 0 6px}h1 b{color:#ef2d56}p{color:#9b9bab;line-height:1.5;margin:0 0 18px}label{display:block;font-size:13px;color:#9b9bab;margin:14px 0 6px}
input{width:100%;box-sizing:border-box;padding:13px 14px;border-radius:10px;border:1px solid #2a2a35;background:#18181f;color:#fff;font-size:16px}
button,a.b{display:block;width:100%;box-sizing:border-box;margin-top:20px;padding:14px;border:0;border-radius:12px;background:#ef2d56;color:#fff;font-size:16px;font-weight:700;text-align:center;text-decoration:none}
a.b{background:#22222b}.or{text-align:center;margin:26px 0 0;font-size:13px;color:#6b6b7b}#msg{margin-top:16px;font-weight:600}</style></head><body><main>
<h1>Stream<b>Me</b></h1><p>${t("Sign in on the TV from here. It goes straight to the TV over your home network.", "Logga in på TV:n härifrån. Det går direkt till TV:n via ditt hemnätverk.")}</p>
<a class="b" href="$app">${t("I have StreamMe on this phone: send my sign-in and settings", "Jag har StreamMe på telefonen: skicka min inloggning och mina inställningar")}</a>
<div class="or">${t("or type it in", "eller skriv in den")}</div>
<form id="f"><label>${t("Server address", "Serveradress")}</label><input name="server" placeholder="http://provider.com:8080" autocomplete="off" autocapitalize="off" required>
<label>${t("Username", "Användarnamn")}</label><input name="user" autocomplete="username" autocapitalize="off" required>
<label>${t("Password", "Lösenord")}</label><input name="pass" type="password" autocomplete="current-password" required>
<label>${t("Code on the TV", "Koden på TV:n")}</label><input name="code" inputmode="numeric" maxlength="6" value="" required>
<button>${t("Send to the TV", "Skicka till TV:n")}</button><div id="msg"></div></form></main>
<script>var q=new URLSearchParams(location.search);if(q.get('c'))f.code.value=q.get('c');
f.onsubmit=function(e){e.preventDefault();var d={server:f.server.value.trim(),user:f.user.value.trim(),pass:f.pass.value,code:f.code.value.trim()};
fetch('/setup',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(d)}).then(function(r){msg.textContent=r.ok?'${t("Done. The TV is signing in.", "Klart. TV:n loggar in.")}':'${t("That code didn\'t match. Check the code on the TV.", "Koden stämde inte. Kontrollera koden på TV:n.")}';}).catch(function(){msg.textContent='${t("Couldn\'t reach the TV. Is the setup screen still open?", "Kunde inte nå TV:n. Är inställningsskärmen fortfarande öppen?")}';});};</script></body></html>"""
    }

    companion object {
        /** this device's address on the home network */
        fun address(): String = try {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .sortedBy { if (it.name.startsWith("eth") || it.name.startsWith("wlan")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress ?: ""
        } catch (_: Exception) { "" }

        /** a QR code as SVG, for the page to show */
        fun qrSvg(text: String): String {
            val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2))
            val sb = StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ${m.width} ${m.height}\" shape-rendering=\"crispEdges\"><rect width=\"100%\" height=\"100%\" fill=\"#fff\"/><path fill=\"#000\" d=\"")
            for (y in 0 until m.height) for (x in 0 until m.width) if (m.get(x, y)) sb.append("M$x ${y}h1v1h-1z")
            return sb.append("\"/></svg>").toString()
        }
    }
}
