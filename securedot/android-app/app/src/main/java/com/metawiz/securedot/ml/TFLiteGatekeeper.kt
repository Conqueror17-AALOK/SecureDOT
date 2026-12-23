package com.metawiz.securedot.ml

import android.content.res.AssetManager
import com.google.gson.JsonParser
import com.metawiz.securedot.security.Analysis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.DataType
import java.io.Closeable
import java.io.FileInputStream
import java.nio.channels.FileChannel
import kotlin.math.exp

enum class ModelState { LOADING, READY, MISSING, FAILED }
data class GateDecision(val label: String, val probabilities: List<Double>)

class TFLiteGatekeeper(private val assets: AssetManager) : Closeable {
    private val _stateFlow = MutableStateFlow(ModelState.LOADING)
    val stateFlow: StateFlow<ModelState> = _stateFlow.asStateFlow()

    @Volatile var state = ModelState.LOADING
        private set(value) {
            field = value
            _stateFlow.value = value
        }
    private var model: Interpreter? = null
    private lateinit var tokenizer: WordPiece
    private lateinit var labels: List<String>
    private lateinit var caution: List<String>
    private var threshold = 1.0

    @Synchronized fun load() {
        if (model != null) return
        try {
            val meta = assets.open("gatekeeper_vocab.json").bufferedReader().use {
                JsonParser.parseReader(it).asJsonObject
            }
            require(meta["max_length"].asInt == 64 && !meta["lowercase"].asBoolean)
            tokenizer = WordPiece(meta["vocab"].asJsonObject.entrySet().associate { it.key to it.value.asInt })
            labels = meta["labels"].asJsonArray.map { it.asString }
            require(labels == listOf("safe_ignore","suspicious_escalate","obvious_scam"))
            threshold = meta["safe_threshold"].asDouble
            caution = meta["caution_substrings"].asJsonArray.map { it.asString }
            val file = assets.openFd("gatekeeper_int8.tflite").use { fd ->
                FileInputStream(fd.fileDescriptor).channel.use {
                    it.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
                }
            }
            val interpreter = Interpreter(file, Interpreter.Options().setNumThreads(2))
            model = interpreter
            val input = interpreter.getInputTensor(0)
            val output = interpreter.getOutputTensor(0)
            require(input.dataType() == DataType.INT32 && input.shape().contentEquals(intArrayOf(1,64)))
            require(output.dataType() == DataType.INT8 && output.shape().contentEquals(intArrayOf(1,3)))
            require(output.quantizationParams().scale > 0)
            state = ModelState.READY
        } catch (_: java.io.FileNotFoundException) {
            state = ModelState.MISSING
        } catch (_: Exception) {
            failed()
        } catch (_: LinkageError) {
            failed()
        }
    }

    private fun failed() {
        close()
        state = ModelState.FAILED
    }

    @Synchronized fun predict(channel: String, text: String, local: Analysis, hasUpi: Boolean): GateDecision? {
        val runner = model ?: return null
        return try {
            val out = arrayOf(ByteArray(3))
            runner.run(arrayOf(tokenizer.ids("$channel: $text")), out)
            val q = runner.getOutputTensor(0).quantizationParams()
            val logits = out[0].map { (it.toInt() - q.zeroPoint) * q.scale.toDouble() }
            val weights = logits.map { exp(it - logits.max()) }
            val p = weights.map { it / weights.sum() }
            val eligible = local.score == 0 && local.urls.isEmpty() && !hasUpi &&
                channel !in setOf("call","qr","url") && caution.none { text.contains(it, ignoreCase = true) }
            val index = when {
                local.score >= 80 -> 2
                eligible && p[0] >= threshold -> 0
                p[2] >= 0.5 -> 2
                else -> 1
            }
            GateDecision(labels[index], p)
        } catch (_: Exception) {
            failed()
            null
        }
    }

    @Synchronized override fun close() {
        model?.close()
        model = null
    }
}
