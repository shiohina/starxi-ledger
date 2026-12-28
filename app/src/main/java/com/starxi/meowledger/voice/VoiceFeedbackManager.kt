package com.starxi.meowledger.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.starxi.meowledger.data.LedgerSettings
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.TransactionType
import com.starxi.meowledger.data.VoiceConfig
import java.io.File
import java.util.Calendar
import java.util.Locale

class VoiceFeedbackManager(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null

    @Volatile
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var pendingUtterance: PendingSpeech? = null

    data class VoiceOption(val name: String, val label: String)

    private data class PendingSpeech(
        val text: String,
        val voiceName: String,
        val volume: Float,
        val pitch: Float,
        val speed: Float
    )

    private fun ensureTtsInitialized() {
        if (tts != null) return
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale.CHINA)
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                if (ttsReady) {
                    pendingUtterance?.let { pending ->
                        pendingUtterance = null
                        speakNow(pending)
                    }
                }
            }
        }
    }

    fun listChineseVoices(): List<VoiceOption> {
        ensureTtsInitialized()
        val engine = tts ?: return emptyList()
        return try {
            val voices: Set<Voice> = engine.voices ?: emptySet()
            voices.asSequence()
                .filter { v ->
                    if (v.isNetworkConnectionRequired) return@filter false
                    val lang = v.locale?.language.orEmpty()
                    lang.equals("zh", ignoreCase = true) || lang.startsWith("cmn", ignoreCase = true)
                }
                .distinctBy { it.name }
                .sortedBy { it.name }
                .map { v ->
                    val loc = v.locale
                    val region = when (loc?.country.orEmpty()) {
                        "CN" -> "大陆"
                        "TW" -> "台湾"
                        "HK" -> "香港"
                        "SG" -> "新加坡"
                        else -> loc?.displayLanguage?.ifBlank { "中文" } ?: "中文"
                    }
                    val tail = v.name.substringAfterLast('.')
                    val shortCode = if (tail.length <= 20) tail else v.name.takeLast(20)
                    VoiceOption(
                        name = v.name,
                        label = "中文($region) · $shortCode"
                    )
                }
                .toList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun announceTransaction(
        tx: TransactionEntity,
        settings: LedgerSettings,
        budgetWarningTriggered: Boolean,
        isAuto: Boolean = true
    ) {
        val voice = settings.voice
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (!VoiceTemplateEngine.shouldAnnounce(voice, tx.type, isAuto, budgetWarningTriggered, currentHour)) {
            return
        }

        // 1. 自定义角色语音包优先：仅当开启预算预警时优先放预警音轨，其次收入 / 支出池内随机挑一条有效音频
        val fallbackPool = if (tx.type == TransactionType.INCOME) voice.incomeAudioPaths else voice.expenseAudioPaths
        if (budgetWarningTriggered && voice.triggerBudgetAlert) {
            if (tryPlayRandomFrom(voice.budgetAlertAudioPaths, voice.volume)) return
        }
        if (tryPlayRandomFrom(fallbackPool, voice.volume)) return

        // 2. 无可用自定义音频且开启 TTS 时走本机离线 TTS
        if (!voice.ttsEnabled) return

        val template = voice.customTemplate.ifBlank { VoiceTemplateEngine.presetTemplate(voice.templateStyle) }
        val text = VoiceTemplateEngine.render(
            template = template,
            companionName = settings.skin.companionName.ifBlank { "汐" },
            userTitle = settings.skin.userTitle.ifBlank { "主人" },
            channelLabel = if (tx.channel == PaymentChannel.MANUAL) "" else PaymentChannel.label(tx.channel),
            amountText = MoneyFormat.centsToSpokenChinese(tx.amountCents),
            category = tx.category,
            merchant = tx.merchant
        )
        speak(text, voice)
    }

    fun previewTts(settings: LedgerSettings) {
        val voice = settings.voice
        val template = voice.customTemplate.ifBlank { VoiceTemplateEngine.presetTemplate(voice.templateStyle) }
        val text = VoiceTemplateEngine.render(
            template = template,
            companionName = settings.skin.companionName.ifBlank { "汐" },
            userTitle = settings.skin.userTitle.ifBlank { "主人" },
            channelLabel = PaymentChannel.label(PaymentChannel.WECHAT),
            amountText = MoneyFormat.centsToSpokenChinese(1850L),
            category = "奶茶零食",
            merchant = "瑞幸咖啡"
        )
        // 试听不受开关或免打扰时段限制，方便随时调音色与台词
        speak(text, voice)
    }

    private fun tryPlayRandomFrom(paths: List<String>, volume: Float): Boolean {
        val valid = paths.filter { p ->
            p.isNotBlank() && runCatching { File(p).let { it.isFile && it.canRead() } }.getOrDefault(false)
        }
        if (valid.isEmpty()) return false
        for (candidate in valid.shuffled()) {
            if (playAudioFile(candidate, volume)) return true
        }
        return false
    }

    fun playAudioFile(path: String, volume: Float = 0.85f): Boolean {
        val file = File(path)
        if (!file.exists() || !file.canRead()) return false
        val vol = volume.coerceIn(0f, 1f)
        return try {
            stopMediaPlayer()
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener { player ->
                    runCatching { player.release() }
                    if (mediaPlayer === player) mediaPlayer = null
                }
                prepare()
                setVolume(vol, vol)
                start()
            }
            mediaPlayer = mp
            true
        } catch (_: Exception) {
            stopMediaPlayer()
            false
        }
    }

    private fun speak(text: String, voice: VoiceConfig) {
        speak(PendingSpeech(text, voice.voiceName, voice.volume, voice.ttsPitch, voice.ttsSpeed))
    }

    private fun speak(request: PendingSpeech) {
        ensureTtsInitialized()
        if (ttsReady) {
            speakNow(request)
        } else {
            pendingUtterance = request
        }
    }

    private fun speakNow(request: PendingSpeech) {
        val engine = tts ?: return
        try {
            if (request.voiceName.isNotBlank()) {
                val selected = engine.voices?.firstOrNull { it.name == request.voiceName }
                if (selected != null) engine.voice = selected
            }
            engine.setPitch(request.pitch.coerceIn(0.6f, 1.8f))
            engine.setSpeechRate(request.speed.coerceIn(0.6f, 1.8f))
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, request.volume.coerceIn(0f, 1f))
            }
            engine.speak(request.text, TextToSpeech.QUEUE_FLUSH, params, "starxi_${System.currentTimeMillis()}")
        } catch (_: Exception) {
            // TTS 引擎异常时静默忽略，入账通知仍会正常提示。
        }
    }

    private fun stopMediaPlayer() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    fun release() {
        stopMediaPlayer()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
    }
}
