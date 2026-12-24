package com.metawiz.securedot.audio

import android.content.Context
import com.metawiz.securedot.ui.strings.words
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Playback(val playing: Boolean = false, val progress: Float = 0f, val message: String = "")

/** Prefer a packaged recording. Otherwise read the same fixed script with an offline system voice. */
class HumanVoiceAlertPlayer(private val context: Context, private val scope: CoroutineScope) {
    private val updates = MutableStateFlow(Playback())
    val state = updates.asStateFlow()
    private var task: Job? = null
    private val speech = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    fun toggle(type: String, lang: String, uncertain: Boolean = false, onNotice: (String) -> Unit = {}) {
        if (task?.isActive == true) return stop()
        val audio = context.getSystemService(AudioManager::class.java)
        if (audio?.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            val message = lang.words("Media volume is off. Turn it up and tap Listen again.", "मीडिया की आवाज़ बढ़ाकर फिर सुनें।", "मीडियाचा आवाज वाढवून पुन्हा ऐका.")
            stop(message)
            onNotice(message)
            return
        }
        val key = AlertScripts.key(type, uncertain)
        task = scope.launch {
            updates.value = Playback(playing = true)
            val ok = try {
                withTimeoutOrNull(30_000) {
                    playRecording(key, lang) || speak(key, lang, onNotice)
                } == true
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                false
            }
            ensureActive()
            val message = if (ok) "" else lang.words("Voice unavailable. Install an offline voice in Android Text-to-speech settings.", "Android की टेक्स्ट-टू-स्पीच सेटिंग में ऑफ़लाइन आवाज़ जोड़ें।", "Android च्या टेक्स्ट-टू-स्पीच सेटिंग्जमध्ये ऑफलाइन आवाज जोडा.")
            updates.value = Playback(message = message)
            if (!ok) onNotice(message)
        }
    }

    private suspend fun playRecording(key: String, lang: String): Boolean {
        val id = context.resources.getIdentifier("${key}_$lang", "raw", context.packageName)
        if (id == 0) return false
        val player = try {
            MediaPlayer.create(context, id, speech, AudioManager.AUDIO_SESSION_ID_GENERATE)
        } catch (_: RuntimeException) { null } ?: return false
        val done = CompletableDeferred<Boolean>()
        return try {
            player.setOnCompletionListener { done.complete(true) }
            player.setOnErrorListener { _, _, _ -> done.complete(false); true }
            player.start()
            while (!done.isCompleted) {
                updates.value = Playback(true, player.currentPosition.toFloat() / player.duration.coerceAtLeast(1))
                delay(70)
            }
            done.await()
        } catch (_: IllegalStateException) {
            false
        } finally {
            player.release()
        }
    }

    private suspend fun speak(key: String, lang: String, onNotice: (String) -> Unit): Boolean {
        val ready = CompletableDeferred<Int>()
        val tts = TextToSpeech(context.applicationContext) { ready.complete(it) }
        try {
            if (withTimeoutOrNull(8_000) { ready.await() } != TextToSpeech.SUCCESS) return false
            tts.setAudioAttributes(speech)
            val voices = tts.voices.orEmpty().filter {
                !it.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
            }
            for (language in listOf(lang, "en").distinct()) {
                val line = AlertScripts.line(key, language) ?: continue
                val voice = voices.filter { it.locale.language == language }
                    .maxByOrNull { it.quality + if (it.locale.country == "IN") 1 else 0 } ?: continue
                if (tts.setVoice(voice) != TextToSpeech.SUCCESS) continue
                val notice = if (language != lang) lang.words("Using English because the selected offline voice is unavailable.", "चुनी हुई आवाज़ उपलब्ध नहीं है। अंग्रेज़ी में सुनें।", "निवडलेला आवाज उपलब्ध नाही. इंग्रजीत ऐका.") else ""
                updates.value = Playback(playing = true, message = notice)
                if (notice.isNotEmpty()) onNotice(notice)
                if (readLine(tts, line, language)) return true
            }
            return false
        } finally {
            tts.stop()
            tts.shutdown()
        }
    }

    private suspend fun readLine(tts: TextToSpeech, line: String, id: String): Boolean {
        val done = CompletableDeferred<Boolean>()
        val progress = MutableStateFlow(0f)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                if (utteranceId == id) done.complete(true)
            }
            override fun onError(utteranceId: String?) {
                if (utteranceId == id) done.complete(false)
            }
            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId == id) done.complete(false)
            }
            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (utteranceId == id) progress.value = start.toFloat() / line.length
            }
        })
        if (tts.speak(line, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) return false
        while (!done.isCompleted) {
            updates.value = updates.value.copy(progress = progress.value)
            delay(70)
        }
        return done.await()
    }

    fun stop(message: String = "") {
        task?.cancel()
        task = null
        updates.value = Playback(message = message)
    }
}
