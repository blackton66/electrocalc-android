package ru.electrocalc.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** HTTP-ошибка сервера (политики/ключ/таблица): обходные слои не помогут. */
class HttpStatusException(val code: Int, body: String) :
    IOException("Supabase HTTP $code: ${body.take(180)}")

/**
 * Анонимная сессия Supabase (GoTrue). Publishable-ключ сам по себе не читает данные:
 * нужен Bearer-токен авторизованной (anon) сессии. Токен кэшируется в SharedPreferences.
 */
object CloudAuth {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private const val PREFS = "electrocalc_cloud"
    private const val KEY_TOKEN = "anon_token"

    suspend fun token(ctx: Context, baseUrl: String, apiKey: String): String = withContext(Dispatchers.IO) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        val fresh = signup(baseUrl, apiKey)
        prefs.edit().putString(KEY_TOKEN, fresh).apply()
        fresh
    }

    fun invalidate(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_TOKEN).apply()
    }

    private fun signup(baseUrl: String, apiKey: String): String {
        val conn = URL("$baseUrl/auth/v1/signup").openConnection() as HttpsURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 8_000
        conn.readTimeout = 20_000
        conn.doOutput = true
        conn.setRequestProperty("apikey", apiKey)
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write("{}".toByteArray()) }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) throw HttpStatusException(code, body)
        return json.parseToJsonElement(body).jsonObject["access_token"]?.jsonPrimitive?.contentOrNull
            ?: throw IOException("GoTrue signup: нет access_token в ответе")
    }
}

/**
 * HTTPS для облака ElectroCalc: direct → DoH-резолв + перебор IP (SNI/Host).
 * exchange() поддерживает GET/POST/DELETE с телом; get() — обёртка GET.
 */
object CloudHttp {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val ipv4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    private data class DnsResult(val ips: List<String>, val responded: Boolean)

    fun get(endpoint: String, headers: Map<String, String> = emptyMap()): String =
        exchange("GET", endpoint, headers, null)

    fun exchange(
        method: String,
        endpoint: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
    ): String {
        val url = URL(endpoint)
        val host = url.host
        val port = if (url.port > 0) url.port else 443
        val errors = mutableListOf<String>()

        try {
            return request(url, method, headers, body, sni = null, port = port)
        } catch (e: HttpStatusException) {
            throw e
        } catch (e: Exception) {
            errors += "direct: ${e.javaClass.simpleName}"
        }

        val dns = resolveAll(host)
        for (ip in dns.ips) {
            try {
                return request(
                    URL("https://$ip:$port${url.file}"),
                    method,
                    headers + ("Host" to host),
                    body,
                    sni = host,
                    port = port,
                )
            } catch (e: HttpStatusException) {
                throw e
            } catch (e: Exception) {
                errors += "ip $ip: ${e.javaClass.simpleName}"
            }
        }
        if (dns.ips.isEmpty()) {
            errors += if (dns.responded)
                "DNS: имя $host не существует (NXDOMAIN) — проверьте ref поддомена Supabase в URL"
            else "DNS: ни один резолвер не ответил"
        }

        throw IOException("Облако недоступно (${errors.joinToString("; ")}).")
    }

    private fun request(
        url: URL,
        method: String,
        headers: Map<String, String>,
        body: String?,
        sni: String?,
        port: Int,
    ): String {
        val conn = url.openConnection() as HttpsURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 8_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("Accept", "application/json")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        if (sni != null) {
            conn.sslSocketFactory = SniFactory(url.host, sni, port)
            conn.hostnameVerifier = HostnameVerifier { _, session ->
                HttpsURLConnection.getDefaultHostnameVerifier().verify(sni, session)
            }
        }
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = conn.responseCode
        val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) throw HttpStatusException(code, resp)
        return resp
    }

    private fun resolveAll(host: String): DnsResult {
        val providers = listOf(
            "https://dns.yandex.ru/dns-query?name=$host&type=A",
            "https://dns.alidns.com/resolve?name=$host&type=A",
            "https://1.1.1.1/dns-query?name=$host&type=A",
            "https://8.8.8.8/resolve?name=$host&type=A",
            "https://9.9.9.9/dns-query?name=$host&type=A",
            "https://223.5.5.5/resolve?name=$host&type=A",
        )
        val out = LinkedHashSet<String>()
        var responded = false
        for (p in providers) {
            try {
                val conn = URL(p).openConnection() as HttpsURLConnection
                conn.connectTimeout = 5_000
                conn.readTimeout = 5_000
                conn.setRequestProperty("Accept", "application/dns-json")
                val code = conn.responseCode
                if (code !in 200..299) { conn.disconnect(); continue }
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                responded = true
                val answers = json.parseToJsonElement(text).jsonObject["Answer"]?.jsonArray ?: continue
                for (a in answers) {
                    val o = a.jsonObject
                    if (o["type"]?.jsonPrimitive?.intOrNull == 1) {
                        val data = o["data"]?.jsonPrimitive?.contentOrNull
                        if (data != null && ipv4.matches(data)) out += data
                    }
                }
            } catch (_: Exception) {
                // следующий провайдер
            }
        }
        return DnsResult(out.toList(), responded)
    }

    private class SniFactory(
        private val ip: String,
        private val sni: String,
        private val port: Int,
    ) : SSLSocketFactory() {
        private val delegate: SSLSocketFactory = getDefault() as SSLSocketFactory

        private fun prep(s: Socket): Socket {
            if (s is SSLSocket) {
                val p = s.sslParameters
                p.serverNames = listOf(SNIHostName(sni))
                s.sslParameters = p
            }
            return s
        }

        private fun raw(): Socket = Socket().apply { connect(InetSocketAddress(ip, port), 8_000) }

        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
        override fun createSocket(): Socket = delegate.createSocket()
        override fun createSocket(host: String, port: Int): Socket =
            prep(delegate.createSocket(raw(), sni, port, true))
        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            prep(delegate.createSocket(raw(), sni, port, true))
        override fun createSocket(host: InetAddress, port: Int): Socket =
            prep(delegate.createSocket(raw(), sni, port, true))
        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
            prep(delegate.createSocket(raw(), sni, port, true))
        override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket =
            prep(delegate.createSocket(s, sni, port, autoClose))
    }
}