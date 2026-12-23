package com.metawiz.securedot.ml

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

interface OfflineAsrEngine {
    val engineName: String
    val isReady: Boolean
    val status: String
    suspend fun transcribe(uri: Uri): Result<String>
}

/** Optional Vosk adapter. A decoder must read the content URI, decode to mono PCM
 * and run recognition locally. Never send audio files to the analysis API. */
fun interface VoskDecoder {
    fun recognize(modelDirectory: File, audio: Uri): String
}

class VoskAsrEngine(
    private val directory: File,
    private val decoder: VoskDecoder? = null,
) : OfflineAsrEngine {
    override val engineName: String = "Vosk"
    private val hasWeights: Boolean get() = directory.resolve("am/final.mdl").isFile

    override val isReady: Boolean get() = hasWeights && decoder != null

    override val status: String
        get() = when {
            !hasWeights -> "Offline speech weights (Vosk) are not bundled yet. Paste a call transcript instead."
            decoder == null -> "Vosk decoder runtime is not wired yet. Paste a call transcript instead."
            else -> "Offline speech model ready (Vosk)"
        }

    override suspend fun transcribe(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(uri.scheme == "content") { "Only local content:// audio URIs are supported." }
            check(isReady && decoder != null) { status }
            decoder.recognize(directory, uri)
        }
    }
}

/** Optional Whisper.cpp / ExecuTorch offline scaffold.
 * Keeps audio 100% on-device; never uploads recordings over the network. */
fun interface WhisperDecoder {
    fun recognize(modelFile: File, audio: Uri): String
}

class WhisperAsrEngine(
    private val modelFile: File,
    private val decoder: WhisperDecoder? = null,
) : OfflineAsrEngine {
    override val engineName: String = "Whisper"
    private val hasWeights: Boolean get() = modelFile.isFile && modelFile.length() > 0L

    override val isReady: Boolean get() = hasWeights && decoder != null

    override val status: String
        get() = when {
            !hasWeights -> "Offline Whisper model file is not bundled yet. Paste a call transcript instead."
            decoder == null -> "Whisper decoder runtime is not wired yet. Paste a call transcript instead."
            else -> "Offline speech model ready (Whisper)"
        }

    override suspend fun transcribe(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(uri.scheme == "content") { "Only local content:// audio URIs are supported." }
            check(isReady && decoder != null) { status }
            decoder.recognize(modelFile, uri)
        }
    }
}
