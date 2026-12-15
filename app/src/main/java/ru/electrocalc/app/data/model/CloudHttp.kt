package ru.electrocalc.app.data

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
 * HTTPS-GET для облака ElectroCalc:
 *  1) прямое соединение по имени;
 *  2) при сбое DNS/трассы — резолв через DoH (RU-достижимые имена + IP-литералы),
 *     перебор всех A-записей, соединение по IP с Host-заголовком, SNI и проверкой
 *     сертификата исходного имени;
 *  3) зеркало на Home Assistant (/local/, без авторизации).
 * Диагностика различает: NXDOMAIN (имя не существует — ошибка в URL),
 * недоступность резолверов/трассы и HTTP-ошибки сервера.
 */
object CloudHttp {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val ipv4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    private data class DnsResult(val ips: List<String>, val responded: Boolean)

    fun get(
        endpoint: String,
        headers: Map<String, String> = emptyMap(),
        fallbackUrl: String? = null,
    ): String {
        val url = URL(endpoint)
        val host = url.host
        val port = if (url.port > 0) url.port else 443
        val errors = mutableListOf<String>()

        // 1) прямое соединение
        try {
            return request(url, headers, sni = null, port = port)
        } catch (e: HttpStatusException) {
            throw e
        } catch (e: Exception) {
            errors += "direct: ${e.javaClass.simpleName}"
        }

        // 2) DoH + перебор IP
        val dns = resolveAll(host)
        for (ip in dns.ips) {
            try {
                return request(
                    URL("https://$ip:$port${url.file}"),
                    headers + ("Host" to host),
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

        // 3) зеркало HA
        if (fallbackUrl != null) {
            try {
                return request(URL(fallbackUrl), emptyMap(), sni = null, port = 443)
            } catch (e: HttpStatusException) {
                errors += "mirror HTTP ${e.code}"
            } catch (e: Exception) {
                errors += "mirror: ${e.javaClass.simpleName}"
            }
        }

        throw IOException("Облако недоступно (${errors.joinToString("; ")}).")
    }

    private fun request(url: URL, headers: Map<String, String>, sni: String?, port: Int): String {
        val conn = url.openConnection() as HttpsURLConnection
        conn.requestMethod = "GET"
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
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) throw HttpStatusException(code, body)
        return body
    }

    /** Все A-записи имени со всех доступных DoH-провайдеров (без дублей). */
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

    /** Фабрика сокетов: TCP к IP, TLS-рукопожатие с SNI исходного имени. */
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