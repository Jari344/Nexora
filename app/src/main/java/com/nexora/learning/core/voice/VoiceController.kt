package com.nexora.learning.core.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceUiState(
    val ttsReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val activeSentenceIndex: Int = -1,
    val totalSentences: Int = 0,
    val speed: Float = 1.0f,
    val selectedVoiceName: String = "",
    val availableVoices: List<String> = emptyList(),
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val amplitude: Float = 0f, // 0f..1f from real mic RMS or speech pulse
    val error: String? = null,
)

/**
 * Real Android SpeechRecognizer + TextToSpeech controller with:
 * - Sentence-by-sentence narration & active-sentence highlighting
 * - Play, Pause, Resume, Stop
 * - Adjustable speed (0.75x - 2.0x) and device voice selection
 * - Live microphone RMS amplitude for waveform visualization
 * Properly cleans up all resources on release() to prevent memory leaks.
 */
class VoiceController(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var voicesByName: Map<String, Voice> = emptyMap()
    private var sentences: List<String> = emptyList()
    private var currentIdx: Int = 0
    private var recognizer: SpeechRecognizer? = null
    private var pulseRunnable: Runnable? = null

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return@TextToSpeech
                engine.language = Locale.US
                val englishVoices = runCatching {
                    engine.voices
                        ?.filter { it.locale.language == Locale.ENGLISH.language && !it.isNetworkConnectionRequired }
                        ?.sortedBy { it.name }
                        .orEmpty()
                }.getOrDefault(emptyList())
                voicesByName = englishVoices.associateBy { it.name }
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        val idx = utteranceId?.removePrefix("s_")?.toIntOrNull() ?: return
                        mainHandler.post {
                            _state.value = _state.value.copy(isSpeaking = true, isPaused = false, activeSentenceIndex = idx)
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        val idx = utteranceId?.removePrefix("s_")?.toIntOrNull() ?: return
                        mainHandler.post {
                            if (!_state.value.isPaused && idx == currentIdx) {
                                currentIdx += 1
                                speakCurrentSentence()
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            _state.value = _state.value.copy(isSpeaking = false, error = "Text-to-speech playback failed.")
                            stopSpeechPulse()
                        }
                    }
                })
                _state.value = _state.value.copy(
                    ttsReady = true,
                    availableVoices = englishVoices.map { it.name }.take(12),
                )
            } else {
                _state.value = _state.value.copy(ttsReady = false, error = "Device TTS engine unavailable.")
            }
        }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.6f, 2.0f)
        tts?.setSpeechRate(clamped)
        _state.value = _state.value.copy(speed = clamped)
    }

    fun selectVoice(voiceName: String) {
        val v = voicesByName[voiceName]
        if (v != null) {
            tts?.voice = v
            _state.value = _state.value.copy(selectedVoiceName = voiceName)
        }
    }

    fun speakSentences(items: List<String>, startIndex: Int = 0) {
        val clean = items.map { stripMarkdownForSpeech(it) }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return
        if (!_state.value.ttsReady) {
            _state.value = _state.value.copy(error = "Voice engine is initializing. Try again in a moment.")
            return
        }
        sentences = clean
        currentIdx = startIndex.coerceIn(0, clean.lastIndex)
        _state.value = _state.value.copy(totalSentences = clean.size, isPaused = false, error = null)
        speakCurrentSentence()
    }

    fun speakText(text: String) {
        speakSentences(splitIntoSentences(text), 0)
    }

    fun pause() {
        tts?.stop()
        stopSpeechPulse()
        _state.value = _state.value.copy(isSpeaking = false, isPaused = true)
    }

    fun resume() {
        if (sentences.isNotEmpty() && currentIdx < sentences.size) {
            _state.value = _state.value.copy(isPaused = false, error = null)
            speakCurrentSentence()
        }
    }

    fun stopSpeaking() {
        tts?.stop()
        stopSpeechPulse()
        currentIdx = 0
        _state.value = _state.value.copy(isSpeaking = false, isPaused = false, activeSentenceIndex = -1, amplitude = 0f)
    }

    private fun speakCurrentSentence() {
        if (currentIdx >= sentences.size) {
            stopSpeechPulse()
            _state.value = _state.value.copy(isSpeaking = false, isPaused = false, activeSentenceIndex = -1, amplitude = 0f)
            return
        }
        val engine = tts ?: return
        engine.setSpeechRate(_state.value.speed)
        startSpeechPulse()
        val params = Bundle()
        engine.speak(sentences[currentIdx], TextToSpeech.QUEUE_FLUSH, params, "s_$currentIdx")
    }

    private fun startSpeechPulse() {
        if (pulseRunnable != null) return
        var tick = 0
        pulseRunnable = object : Runnable {
            override fun run() {
                if (!_state.value.isSpeaking) {
                    pulseRunnable = null
                    return
                }
                tick += 1
                val amp = (0.35f + 0.45f * kotlin.math.abs(kotlin.math.sin(tick * 0.65))).toFloat()
                _state.value = _state.value.copy(amplitude = amp)
                mainHandler.postDelayed(this, 120L)
            }
        }
        mainHandler.post(pulseRunnable!!)
    }

    private fun stopSpeechPulse() {
        pulseRunnable?.let { mainHandler.removeCallbacks(it) }
        pulseRunnable = null
    }

    fun startListening(onFinalResult: (String) -> Unit) {
        mainHandler.post {
            stopSpeaking()
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _state.value = _state.value.copy(error = "Speech recognition service is not installed on this device.")
                return@post
            }
            recognizer?.destroy()
            val sr = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = _state.value.copy(isListening = true, partialTranscript = "", error = null)
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1f)
                    _state.value = _state.value.copy(amplitude = norm)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _state.value = _state.value.copy(isListening = false, amplitude = 0f)
                }

                override fun onError(error: Int) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Microphone recording error."
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — try speaking closer to the mic."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice input."
                        else -> "Voice input error ($error)."
                    }
                    _state.value = _state.value.copy(isListening = false, amplitude = 0f, error = msg)
                }

                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    _state.value = _state.value.copy(isListening = false, partialTranscript = "", amplitude = 0f)
                    if (spoken.isNotBlank()) onFinalResult(spoken)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (partial.isNotBlank()) _state.value = _state.value.copy(partialTranscript = partial)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            }
            sr.startListening(intent)
        }
    }

    fun stopListening() {
        mainHandler.post {
            recognizer?.stopListening()
            _state.value = _state.value.copy(isListening = false, amplitude = 0f)
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    fun release() {
        stopSpeechPulse()
        mainHandler.post {
            recognizer?.destroy()
            recognizer = null
            tts?.stop()
            tts?.shutdown()
            tts = null
        }
    }

    companion object {
        fun splitIntoSentences(raw: String): List<String> =
            raw.replace(Regex("```[\\s\\S]*?```"), " (code example omitted) ")
                .replace(Regex("\\$\\$?[\\s\\S]*?\\$\\$?"), " (equation) ")
                .split(Regex("(?<=[.!?])\\s+|\\n{2,}"))
                .map { stripMarkdownForSpeech(it) }
                .filter { it.length >= 4 }

        private fun stripMarkdownForSpeech(raw: String): String =
            raw.replace(Regex("[*_`#>]+"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
    }
}
