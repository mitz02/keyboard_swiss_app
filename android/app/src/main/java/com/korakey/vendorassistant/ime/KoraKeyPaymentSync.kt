package com.korakey.vendorassistant.ime

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** A newly seen inbound credit. */
data class KoraPaymentEvent(
    val reference: String,
    val amountNaira: Long,
    val sender: String
)

/**
 * Natively polls Supabase for new inbound credits while the keyboard is visible.
 *
 * This runs entirely on a background thread in the IME process, independent of
 * the React Native JS runtime (which is usually paused when the vendor is typing
 * inside another app). It authenticates with the same Supabase session the app
 * mirrors into [KoraKeyPrefs], refreshing the access token itself when it
 * expires.
 */
object KoraKeyPaymentSync {
    private const val POLL_INTERVAL_SECONDS = 20L
    private const val FETCH_LIMIT = 10
    private const val TAG = "KoraKeyPaymentSync"

    private val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, TAG).apply { isDaemon = true }
    }

    @Volatile private var future: ScheduledFuture<*>? = null
    @Volatile private var onEvent: ((KoraPaymentEvent) -> Unit)? = null

    fun start(context: Context, listener: (KoraPaymentEvent) -> Unit) {
        onEvent = listener
        if (future != null) return
        val app = context.applicationContext
        future = executor.scheduleWithFixedDelay(
            {
                try {
                    pollOnce(app)
                } catch (_: Exception) {
                    // Network blips are expected; try again next tick.
                }
            },
            1L,
            POLL_INTERVAL_SECONDS,
            TimeUnit.SECONDS
        )
    }

    fun stop() {
        future?.cancel(false)
        future = null
        onEvent = null
    }

    private fun pollOnce(context: Context) {
        var session = KoraKeyPrefs.getPaymentSession(context)
        if (!session.isUsable) return

        var response = httpGet(latestCreditsUrl(session), session.accessToken, session.anonKey)
        if (response.first == HttpURLConnection.HTTP_UNAUTHORIZED && session.refreshToken.isNotBlank()) {
            val refreshed = refreshSession(context, session) ?: return
            session = refreshed
            response = httpGet(latestCreditsUrl(session), session.accessToken, session.anonKey)
        }
        if (response.first !in 200..299) return

        val rows = parseRows(response.second)
        val seen = KoraKeyPrefs.getSeenPaymentRef(context)
        if (rows.isEmpty()) {
            if (seen.isBlank()) {
                KoraKeyPrefs.saveSeenPaymentRef(context, "__EMPTY__")
            }
            return
        }

        val newestRef = rows.first().reference

        if (seen.isBlank()) {
            // First ever poll — adopt the current head without replaying history.
            KoraKeyPrefs.saveSeenPaymentRef(context, newestRef)
            return
        }
        if (newestRef == seen) return

        val seenIndex = rows.indexOfFirst { it.reference == seen }
        val fresh = if (seenIndex >= 0) rows.subList(0, seenIndex) else listOf(rows.first())
        // rows are newest-first; deliver oldest-first.
        for (event in fresh.asReversed()) {
            onEvent?.invoke(event)
        }
        KoraKeyPrefs.saveSeenPaymentRef(context, newestRef)
    }

    private fun latestCreditsUrl(session: KoraPaymentSession): String {
        val base = session.supabaseUrl.trimEnd('/')
        return "$base/rest/v1/payment_transactions" +
            "?select=transaction_reference,amount_kobo,counterparty_name,created_at,type" +
            "&vendor_id=eq.${session.vendorId}" +
            "&type=eq.credit" +
            "&order=created_at.desc" +
            "&limit=$FETCH_LIMIT"
    }

    private fun parseRows(body: String): List<KoraPaymentEvent> {
        return try {
            val arr = JSONArray(body)
            val list = mutableListOf<KoraPaymentEvent>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val reference = o.optString("transaction_reference", "")
                if (reference.isBlank()) continue
                val kobo = o.optLong("amount_kobo", 0L)
                list.add(
                    KoraPaymentEvent(
                        reference = reference,
                        amountNaira = kobo / 100L,
                        sender = o.optString("counterparty_name", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun refreshSession(context: Context, session: KoraPaymentSession): KoraPaymentSession? {
        val base = session.supabaseUrl.trimEnd('/')
        val endpoint = "$base/auth/v1/token?grant_type=refresh_token"
        val payload = JSONObject().put("refresh_token", session.refreshToken).toString()
        val (code, body) = httpPostJson(endpoint, session.anonKey, payload)
        if (code !in 200..299) return null
        return try {
            val o = JSONObject(body)
            val access = o.optString("access_token", "")
            val refresh = o.optString("refresh_token", session.refreshToken)
            if (access.isBlank()) return null
            val updated = session.copy(
                accessToken = access,
                refreshToken = refresh,
                updatedAt = System.currentTimeMillis()
            )
            KoraKeyPrefs.savePaymentSession(context, updated)
            updated
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGet(url: String, accessToken: String, anonKey: String): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            Pair(code, stream?.let { readAll(it) } ?: "")
        } catch (_: Exception) {
            Pair(0, "")
        } finally {
            conn?.disconnect()
        }
    }

    private fun httpPostJson(url: String, anonKey: String, json: String): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("apikey", anonKey)
                setRequestProperty("Authorization", "Bearer $anonKey")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }
            conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            Pair(code, stream?.let { readAll(it) } ?: "")
        } catch (_: Exception) {
            Pair(0, "")
        } finally {
            conn?.disconnect()
        }
    }

    private fun readAll(stream: java.io.InputStream): String {
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            val sb = StringBuilder()
            var line = reader.readLine()
            while (line != null) {
                sb.append(line)
                line = reader.readLine()
            }
            sb.toString()
        }
    }
}
