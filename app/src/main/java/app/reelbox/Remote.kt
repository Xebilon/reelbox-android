package app.reelbox

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Play on your TV. StreamMe on an Android TV box listens on the home network while the feature is on and
 * StreamMe is running; StreamMe on a phone finds it and sends what you're watching, with the position.
 * The first time, the TV shows a 4-digit code that you type on the phone; after that the phone has a key,
 * so nobody else on the network can start things on your TV.
 */
object Remote {
    private const val TYPE = "_streamme._tcp."
    private val main = Handler(Looper.getMainLooper())

    /* ---------------- the TV ---------------- */
    private var sock: ServerSocket? = null
    @Volatile private var running = false
    private var nsd: NsdManager? = null
    private var reg: NsdManager.RegistrationListener? = null
    @Volatile private var code: String? = null
    private var codeUntil = 0L
    private var wrong = 0
    /** what the phone sent (JSON), to the page */
    var onPlay: ((String) -> Unit)? = null
    /** the pairing code, to show on the TV */
    var onCode: ((String) -> Unit)? = null
    private var app: Context? = null

    fun deviceName(c: Context): String =
        (try { Settings.Global.getString(c.contentResolver, "device_name") } catch (_: Exception) { null })?.ifEmpty { null } ?: Build.MODEL ?: "Android TV"

    fun isOn() = running

    fun startTv(c: Context): Boolean {
        if (running) return true
        app = c.applicationContext
        for (p in 47631..47639) {
            try { sock = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(p)) }; break } catch (_: Exception) {}
        }
        val s = sock ?: return false
        running = true
        Thread {
            s.soTimeout = 1000
            while (running) {
                val cl = try { s.accept() } catch (_: java.net.SocketTimeoutException) { continue } catch (_: Exception) { break }
                Thread { try { handle(cl) } catch (_: Exception) {} finally { try { cl.close() } catch (_: Exception) {} } }.start()
            }
        }.apply { isDaemon = true }.start()
        try {
            val m = c.getSystemService(Context.NSD_SERVICE) as NsdManager
            val info = NsdServiceInfo().apply { serviceName = "StreamMe on ${deviceName(c)}"; serviceType = TYPE; port = s.localPort }
            val l = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(i: NsdServiceInfo) {}
                override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) {}
                override fun onServiceUnregistered(i: NsdServiceInfo) {}
                override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
            }
            m.registerService(info, NsdManager.PROTOCOL_DNS_SD, l)
            nsd = m; reg = l
        } catch (_: Exception) {}
        return true
    }

    fun stopTv() {
        running = false
        try { sock?.close() } catch (_: Exception) {}
        sock = null
        try { reg?.let { nsd?.unregisterService(it) } } catch (_: Exception) {}
        reg = null
    }

    private fun prefs() = app!!.getSharedPreferences("remote", Context.MODE_PRIVATE)
    private fun tokens(): Set<String> = prefs().getStringSet("tokens", emptySet()) ?: emptySet()
    private fun same(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    private fun handle(c: Socket) {
        c.soTimeout = 8000
        val inp = BufferedInputStream(c.getInputStream())
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n") && head.length < 8192) { val b = inp.read(); if (b < 0) break; head.append(b.toChar()) }
        val lines = head.toString().split("\r\n")
        val req = lines.firstOrNull()?.split(" ") ?: return
        val hdr = lines.drop(1).mapNotNull { l -> l.indexOf(':').takeIf { it > 0 }?.let { i -> l.substring(0, i).trim().lowercase() to l.substring(i + 1).trim() } }.toMap()
        val len = (hdr["content-length"]?.toIntOrNull() ?: 0).coerceIn(0, 64_000)
        val body = ByteArray(len).also { b -> var r = 0; while (r < len) { val n = inp.read(b, r, len - r); if (n < 0) break; r += n } }.toString(Charsets.UTF_8)
        val token = hdr["x-token"] ?: ""
        val known = token.isNotEmpty() && tokens().any { same(it, token) }
        val out = c.getOutputStream()
        fun reply(status: Int, j: JSONObject) {
            val b = j.toString().toByteArray()
            out.write(("HTTP/1.1 $status ${if (status == 200) "OK" else "Error"}\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray())
            out.write(b); out.flush()
        }
        when ("${req.getOrNull(0)} ${req.getOrNull(1)?.substringBefore('?')}") {
            "GET /info" -> reply(200, JSONObject().put("app", "StreamMe").put("name", deviceName(app!!)).put("paired", known))
            "POST /pair" -> {
                val given = try { JSONObject(body).optString("code") } catch (_: Exception) { "" }
                val now = System.currentTimeMillis()
                val cur = code
                if (given.isEmpty() || cur == null || now > codeUntil) {
                    // show a new code on the TV for two minutes
                    val n = (SecureRandom().nextInt(9000) + 1000).toString()
                    code = n; codeUntil = now + 120_000; wrong = 0
                    main.post { onCode?.invoke(n) }
                    reply(401, JSONObject().put("need", "code"))
                } else if (same(given, cur)) {
                    val t = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
                    prefs().edit().putStringSet("tokens", (tokens() + t).toList().takeLast(12).toSet()).apply()
                    code = null; main.post { onCode?.invoke("") }
                    reply(200, JSONObject().put("token", t).put("name", deviceName(app!!)))
                } else {
                    if (++wrong >= 5) { code = null; main.post { onCode?.invoke("") } }
                    reply(403, JSONObject().put("error", "wrong code"))
                }
            }
            "POST /play" -> {
                if (!known) { reply(403, JSONObject().put("error", "not paired")); return }
                main.post { onPlay?.invoke(body) }
                reply(200, JSONObject().put("ok", true))
            }
            else -> reply(404, JSONObject().put("error", "not found"))
        }
    }

    /* ---------------- the phone ---------------- */

    /** looks for StreamMe on TVs on the home network for [ms], then calls [cb] with [{name, host, port}] */
    fun discover(c: Context, ms: Long, cb: (JSONArray) -> Unit) {
        val m = c.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
        val found = JSONArray(); val queue = ArrayDeque<NsdServiceInfo>(); var resolving = false
        fun next() {
            if (resolving) return
            val s = queue.removeFirstOrNull() ?: return
            resolving = true
            try {
                @Suppress("DEPRECATION")
                m.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(i: NsdServiceInfo, e: Int) { main.post { resolving = false; next() } }
                    override fun onServiceResolved(i: NsdServiceInfo) {
                        @Suppress("DEPRECATION") val host = i.host?.hostAddress
                        main.post {
                            if (host != null && (0 until found.length()).none { k -> found.getJSONObject(k).optString("host") == host })
                                found.put(JSONObject().put("name", i.serviceName.removePrefix("StreamMe on ")).put("host", host).put("port", i.port))
                            resolving = false; next()
                        }
                    }
                })
            } catch (_: Exception) { resolving = false }
        }
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, e: Int) {}
            override fun onStopDiscoveryFailed(t: String, e: Int) {}
            override fun onServiceFound(s: NsdServiceInfo) { main.post { queue.addLast(s); next() } }
            override fun onServiceLost(s: NsdServiceInfo) {}
        }
        try { m.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, l) } catch (_: Exception) { cb(found); return }
        main.postDelayed({ try { m.stopServiceDiscovery(l) } catch (_: Exception) {}; cb(found) }, ms)
    }

    /** a request to StreamMe on the TV; [cb] on the main thread with the status (0 = no answer) and the reply */
    fun post(url: String, body: String, token: String?, cb: (Int, String) -> Unit) {
        Thread {
            var st = 0; var txt = ""
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 4000; c.readTimeout = 6000
                c.requestMethod = if (body.isEmpty() && url.endsWith("/info")) "GET" else "POST"
                if (!token.isNullOrEmpty()) c.setRequestProperty("X-Token", token)
                if (c.requestMethod == "POST") { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
                st = c.responseCode
                txt = (if (st in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            } catch (_: Exception) {}
            main.post { cb(st, txt) }
        }.start()
    }
}
