package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.media.MediaImportEngine
import com.example.startup.NetworkResiliencePolicy
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

private const val TAG = "AiStudioRepository"

data class AiCaptionCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class AiStoryboardScene(
    val title: String,
    val caption: String,
    val durationSec: Int,
    val mood: String
)

data class AiReframeRecommendation(
    val offsetX: Float,
    val offsetY: Float,
    val scale: Float,
    val reasoning: String
)

class AiStudioRepository(
    private val context: Context,
    private val mediaImportEngine: MediaImportEngine
) {
    private val textModel by lazy {
        Firebase.ai.generativeModel(modelName = "gemini-3.8-flash")
    }

    private val captionsModel by lazy {
        val schema = Schema.obj(
            properties = mapOf(
                "captions" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "startMs" to Schema.integer("Start timestamp in milliseconds"),
                            "endMs" to Schema.integer("End timestamp in milliseconds"),
                            "text" to Schema.string("Short caption phrase")
                        )
                    )
                )
            )
        )
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
            }
        )
    }

    private val storyboardModel by lazy {
        val schema = Schema.obj(
            properties = mapOf(
                "scenes" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string("Short scene title"),
                            "caption" to Schema.string("On-screen narrator subtitle"),
                            "durationSec" to Schema.integer("Scene duration in seconds between 2 and 6"),
                            "mood" to Schema.enumeration(listOf("NEON", "CINEMATIC", "CYBER", "SUNSET"))
                        )
                    )
                )
            )
        )
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
            }
        )
    }

    private val reframeModel by lazy {
        val schema = Schema.obj(
            properties = mapOf(
                "offsetX" to Schema.double("Horizontal framing shift between -0.35 and 0.35"),
                "offsetY" to Schema.double("Vertical framing shift between -0.35 and 0.35"),
                "scale" to Schema.double("Recommended zoom scale between 1.0 and 1.6"),
                "reasoning" to Schema.string("Concise explanation of subject focus")
            )
        )
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
            }
        )
    }

    private val imageGenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    suspend fun generateAutoCaptions(
        promptOrTranscript: String,
        frameBitmap: Bitmap?,
        totalDurationMs: Long
    ): Result<List<AiCaptionCue>> = runAiSafely("Auto Captions", NetworkResiliencePolicy.AI_TEXT_TIMEOUT_MS) {
        val duration = totalDurationMs.coerceIn(3000L, 120_000L)
        val response = if (frameBitmap != null) {
            captionsModel.generateContent(
                content {
                    image(frameBitmap)
                    text(
                        "Create timecoded video subtitles spanning 0 to $duration ms for this video context: $promptOrTranscript. " +
                            "Return 3 to 6 crisp, punchy subtitle cues with non-overlapping startMs and endMs."
                    )
                }
            )
        } else {
            captionsModel.generateContent(
                "Convert this narration/context into 3 to 6 timecoded video captions spanning 0 to $duration ms: $promptOrTranscript"
            )
        }
        val raw = response.text ?: throw IllegalStateException("Gemini returned empty caption JSON.")
        val json = JSONObject(raw)
        val arr = json.getJSONArray("captions")
        val cues = mutableListOf<AiCaptionCue>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val start = obj.optLong("startMs", i * 1500L).coerceIn(0L, duration)
            val end = obj.optLong("endMs", start + 1500L).coerceAtLeast(start + 400L)
            val txt = obj.optString("text", "").trim()
            if (txt.isNotEmpty()) cues.add(AiCaptionCue(start, end, txt))
        }
        cues
    }

    suspend fun translateSubtitles(
        cues: List<String>,
        targetLanguage: String
    ): Result<List<String>> = runAiSafely("Subtitle Translation", NetworkResiliencePolicy.AI_TEXT_TIMEOUT_MS) {
        val schema = Schema.obj(
            properties = mapOf(
                "translations" to Schema.array(items = Schema.string("Translated subtitle in same order"))
            )
        )
        val translator = Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
            }
        )
        val joined = cues.mapIndexed { idx, s -> "${idx + 1}. $s" }.joinToString("\n")
        val response = translator.generateContent(
            "Translate each subtitle line into $targetLanguage while preserving concise on-screen timing:\n$joined"
        )
        val raw = response.text ?: throw IllegalStateException("Empty translation response.")
        val arr = JSONObject(raw).getJSONArray("translations")
        (0 until arr.length()).map { arr.getString(it) }
    }

    suspend fun generateScriptToVideoStoryboard(scriptPrompt: String): Result<List<AiStoryboardScene>> =
        runAiSafely("Script to Video", NetworkResiliencePolicy.AI_TEXT_TIMEOUT_MS) {
            val response = storyboardModel.generateContent(
                "Break this video concept into 3 to 5 sequential scenes for a mobile video editor timeline: $scriptPrompt"
            )
            val raw = response.text ?: throw IllegalStateException("Empty storyboard response.")
            val arr = JSONObject(raw).getJSONArray("scenes")
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                AiStoryboardScene(
                    title = obj.optString("title", "Scene ${i + 1}"),
                    caption = obj.optString("caption", ""),
                    durationSec = obj.optInt("durationSec", 3).coerceIn(2, 6),
                    mood = obj.optString("mood", "NEON")
                )
            }
        }

    suspend fun generateAiImage(prompt: String): Result<Bitmap> =
        runAiSafely("AI Image Generation", NetworkResiliencePolicy.AI_IMAGE_TIMEOUT_MS) {
            val response = imageGenModel.generateContent(prompt)
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Model did not return an image.")
        }

    suspend fun editImageWithAi(
        sourceBitmap: Bitmap,
        instruction: String
    ): Result<Bitmap> = runAiSafely("AI Image Edit", NetworkResiliencePolicy.AI_IMAGE_TIMEOUT_MS) {
        val response = imageGenModel.generateContent(
            content {
                image(sourceBitmap)
                text(instruction)
            }
        )
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()
        imagePart?.image ?: throw IllegalStateException("Model did not return an edited image.")
    }

    suspend fun analyzeAutoReframe(
        frameBitmap: Bitmap,
        targetAspectRatio: String
    ): Result<AiReframeRecommendation> = runAiSafely("AI Auto Reframe", NetworkResiliencePolicy.AI_TEXT_TIMEOUT_MS) {
        val response = reframeModel.generateContent(
            content {
                image(frameBitmap)
                text(
                    "Analyze the main subject in this video frame and recommend pan/zoom framing to crop cleanly for $targetAspectRatio aspect ratio."
                )
            }
        )
        val json = JSONObject(response.text ?: throw IllegalStateException("Empty reframe response."))
        AiReframeRecommendation(
            offsetX = json.optDouble("offsetX", 0.0).toFloat().coerceIn(-0.35f, 0.35f),
            offsetY = json.optDouble("offsetY", 0.0).toFloat().coerceIn(-0.35f, 0.35f),
            scale = json.optDouble("scale", 1.15).toFloat().coerceIn(1.0f, 1.6f),
            reasoning = json.optString("reasoning", "Centered on primary subject.")
        )
    }

    suspend fun analyzeSmartCutAdvice(
        clipTitle: String,
        durationMs: Long,
        silentSegmentsCount: Int
    ): Result<String> = runAiSafely("AI Smart Cut", NetworkResiliencePolicy.AI_TEXT_TIMEOUT_MS) {
        val response = textModel.generateContent(
            "Give a 2-sentence editing recommendation for trimming clip '$clipTitle' (${durationMs / 1000}s) with $silentSegmentsCount detected quiet segments for high viewer retention."
        )
        response.text ?: "Trim dead air pauses and tighten opening hook."
    }

    /**
     * Synthesizes a REAL playable WAV voiceover file on-device via Android TextToSpeech.synthesizeToFile.
     */
    suspend fun synthesizeSpeechToWav(
        projectId: String,
        text: String,
        speechRate: Float = 1.0f
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val outFile = File(
                mediaImportEngine.projectMediaDir(projectId),
                "tts_${UUID.randomUUID().toString().take(8)}.wav"
            )
            val utteranceId = UUID.randomUUID().toString()
            val success = withTimeout(30_000L) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    var ttsRef: TextToSpeech? = null
                    ttsRef = TextToSpeech(context) { status ->
                        val tts = ttsRef
                        if (status != TextToSpeech.SUCCESS || tts == null) {
                            if (cont.isActive) cont.resume(false)
                            return@TextToSpeech
                        }
                        tts.language = Locale.US
                        tts.setSpeechRate(speechRate.coerceIn(0.6f, 1.6f))
                        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(id: String?) {}
                            override fun onDone(id: String?) {
                                tts.shutdown()
                                if (cont.isActive) cont.resume(true)
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(id: String?) {
                                tts.shutdown()
                                if (cont.isActive) cont.resume(false)
                            }
                        })
                        val res = tts.synthesizeToFile(text, null, outFile, utteranceId)
                        if (res != TextToSpeech.SUCCESS) {
                            tts.shutdown()
                            if (cont.isActive) cont.resume(false)
                        }
                    }
                    cont.invokeOnCancellation {
                        runCatching { ttsRef?.shutdown() }
                    }
                }
            }
            if (success && outFile.exists() && outFile.length() > 44L) {
                Result.success(outFile)
            } else {
                Result.failure(IllegalStateException("On-device TTS engine did not produce audio on this emulator/device."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "TTS synthesis failed", e)
            Result.failure(e)
        }
    }

    private suspend inline fun <T> runAiSafely(
        label: String,
        timeoutMs: Long = NetworkResiliencePolicy.AI_TEXT_TIMEOUT_MS,
        crossinline block: suspend () -> T
    ): Result<T> = withContext(Dispatchers.IO) {
        try {
            Result.success(withTimeout(timeoutMs) { block() })
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "$label timed out after ${timeoutMs}ms")
            Result.failure(
                IllegalStateException(
                    "$label timed out after ${timeoutMs / 1000}s. Local editing remains fully available."
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$label unavailable: ${e::class.java.simpleName}")
            Result.failure(e)
        }
    }
}
