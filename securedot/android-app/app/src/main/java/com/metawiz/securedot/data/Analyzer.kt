package com.metawiz.securedot.data

import com.google.gson.JsonObject
import com.metawiz.securedot.ml.TFLiteGatekeeper
import com.metawiz.securedot.security.*
import com.metawiz.securedot.service.Hit
import com.metawiz.securedot.service.LivePolicy
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

data class Scan(val type: String, val score: Int, val reasons: List<String>, val explanation: String,
                val actions: List<String>, val source: String, val gate: String?, val uncertain: Boolean = false) {
    val threat get() = type != "legitimate"
}

private interface Api {
    @GET suspend fun get(@Url url: String): JsonObject
    @POST suspend fun analyze(@Url url: String, @Body body: Map<String, @JvmSuppressWildcards Any?>): JsonObject
}

class Analyzer(private val engine: SecurityEngine, private val gate: TFLiteGatekeeper) {
    private val http = OkHttpClient.Builder().callTimeout(3, TimeUnit.SECONDS).followRedirects(false)
        .followSslRedirects(false).retryOnConnectionFailure(false).build()
    private val api = Retrofit.Builder().baseUrl("https://localhost/").client(http)
        .addConverterFactory(GsonConverterFactory.create(com.google.gson.GsonBuilder().serializeNulls().create()))
        .build().create(Api::class.java)

    private suspend fun endpoint(opts: Options): String {
        val remote = opts.config
        val target = if (remote.isBlank()) opts.base else {
            require(validEndpoint(remote))
            val address = api.get(remote)["base_url"].asString
            require(address.toHttpUrl().isHttps)
            address
        }
        require(validEndpoint(target))
        return target.trimEnd('/')
    }

    private suspend fun <T> timed(block: suspend () -> T): T? = try {
        withTimeoutOrNull(3000) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) { null }

    suspend fun health(opts: Options): String = timed {
        val data = api.get(endpoint(opts) + "/health")
        val backend = data["backend"].asString
        if (data["ready"].asBoolean) "Connected · $backend" else "Connected · rules fallback"
    } ?: "Connection failed. Offline checks remain available."

    // Screen and notification scans have a separate, closed-vocabulary wire format.
    suspend fun liveVerdict(local: Analysis, tags: Set<String>, channel: String, opts: Options): Hit? {
        if (!opts.live || !opts.liveServer || opts.mode == Protection.OFF ||
            (opts.base.isBlank() && opts.config.isBlank())) return null
        val body = LivePolicy.summarize(local, tags, channel, opts.lang)
        return timed {
            val result = api.analyze(endpoint(opts) + "/v1/analyze", body)
            val label = result["scam_type"].asString
            val score = result["risk_score"].asInt
            require(label in engine.rules.actions && label != "legitimate")
            require(result["is_scam"].asBoolean && score in 50..100)
            require(label == result["voice_clip_key"].asString)
            Hit(label, maxOf(score, local.score), local.flags + "server_review")
        }
    }

    suspend fun scan(raw: String, channel: String, opts: Options, localOnly: Boolean = false): Scan =
        withContext(Dispatchers.Default) {
            val upi = Regex("""(?i)upi://pay/?\?\S+""")
            val payloads = upi.findAll(raw).map { it.value }.distinct().toList()
            val text = upi.replace(raw, " ").trim()
            val local = if (payloads.isEmpty()) engine.analyze(text)
                else payloads.map { engine.analyze(text, it) }.maxBy { it.score }
            val clean = PiiScrubber.scrub(text)
            val kind = if (payloads.isEmpty()) channel else "qr"
            val decision = gate.predict(kind, clean, local, payloads.isNotEmpty())?.label
            val offline = fallback(local, decision, opts.lang)
            if (localOnly || (opts.base.isBlank() && opts.config.isBlank()) || decision == "safe_ignore")
                return@withContext offline

            // Send only the host for links. Strip VPA, payee, notes and references.
            val minimized = UrlRiskAnalyzer.links.replace(clean, "[URL]")
                .replace(Regex("""[\w.-]+@[\w.-]+"""), "[VPA]")
                .replace(Regex("""\b\d{4,}\b"""), "[NUMBER]")
            val hosts = local.urls.mapNotNull { url ->
                runCatching { url.toHttpUrl() }.getOrNull()?.let {
                    val host = if (':' in it.host) "[" + it.host + "]" else it.host
                    it.scheme + "://" + host
                }
            }.distinct().take(32)
            val body = mapOf("request_id" to UUID.randomUUID().toString(), "channel" to kind,
                "preferred_language" to opts.lang, "scrubbed_text" to minimized.take(16384),
                "urls" to hosts, "upi_payload" to if (payloads.isEmpty()) null else "upi://pay?pa=masked@example",
                "helpline_flags" to local.flags.filter { it == "unverified_helpline" },
                "local_risk_score" to local.score)
            timed {
                val result = api.analyze(endpoint(opts) + "/v1/analyze", body)
                val label = result["scam_type"].asString
                val score = result["risk_score"].asInt
                require(label in engine.rules.actions && label == result["voice_clip_key"].asString)
                require(result["is_scam"].asBoolean == (label != "legitimate"))
                require(score in 0..100 && (score >= 50) == (label != "legitimate"))
                if (offline.threat && label != local.type) return@timed offline.copy(score = maxOf(score,local.score))
                Scan(label, maxOf(local.score,score),
                    (local.flags + result["red_flags"].asJsonArray.map { it.asString }).toList(),
                    result["explanations"].asJsonObject[opts.lang].asString,
                    engine.rules.actions.getValue(label), result["source"].asString, decision,
                    label == "legitimate" && (decision == "obvious_scam" || local.score > 0))
            } ?: offline
        }

    private fun fallback(local: Analysis, gate: String?, lang: String): Scan {
        val unsure = local.type == "legitimate" && (local.score > 0 || gate != "safe_ignore")
        val lines = when {
            local.type == "qr_pay_trap" -> listOf("This QR asks you to pay. Never approve it to receive money.",
                "यह कोड भुगतान के लिए है। पैसे लेने के लिए पिन न डालें।","हा कोड पैसे पाठवण्यासाठी आहे. पैसे घेण्यासाठी पिन टाकू नका.")
            local.type != "legitimate" -> listOf("Stop and verify through the official app before taking action.",
                "रुकें और आधिकारिक ऐप में जाँच करें।","थांबा आणि अधिकृत अ‍ॅपमध्ये तपासा.")
            unsure -> listOf("Offline checks are inconclusive. Verify the sender before acting.",
                "पहले भेजने वाले की पुष्टि करें।","आधी पाठवणाऱ्याची खात्री करा.")
            else -> listOf("No clear scam signs found. Check details before paying.",
                "भुगतान से पहले विवरण जाँचें।","पैसे पाठवण्याआधी तपशील तपासा.")
        }
        val explanation = lines[when (lang) { "hi" -> 1; "mr" -> 2; else -> 0 }]
        return Scan(local.type, local.score, local.flags.toList(), explanation,
            engine.rules.actions.getValue(local.type), "rules_only_offline", gate, unsure)
    }
}
