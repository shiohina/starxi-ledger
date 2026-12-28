package com.starxi.meowledger.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import com.starxi.meowledger.data.LedgerSettings
import com.starxi.meowledger.data.MoneyFormat
import com.starxi.meowledger.data.PaymentChannel
import com.starxi.meowledger.data.TransactionEntity
import com.starxi.meowledger.data.TransactionType
import java.io.File
import java.util.Locale

class VoiceFeedbackManager(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var pendingUtterance: Triple<String, Float, Float>? = null

    private fun ensureTtsInitialized() {
        if (tts != null) return
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale.CHINA)
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                if (ttsReady) {
                    pendingUtterance?.let { (text, pitch, speed) ->
                        pendingUtterance = null
                        speakNow(text, pitch, speed)
                    }
                }
            }
        }
    }

    fun announceTransaction(
        tx: TransactionEntity,
        settings: LedgerSettings,
        budgetWarningTriggered: Boolean
    ) {
        val voice = settings.voice

        // 1. Check custom audio clip priority: budget alert > income > expense
        val customPath = when {
            budgetWarningTriggered && voice.customBudgetAlertAudioPath.isNotBlank() ->
                voice.customBudgetAlertAudioPath
            tx.type == TransactionType.INCOME && voice.customIncomeAudioPath.isNotBlank() ->
                voice.customIncomeAudioPath
            tx.type == TransactionType.EXPENSE && voice.customExpenseAudioPath.isNotBlank() ->
                voice.customExpenseAudioPath
            else -> ""
        }

        if (customPath.isNotBlank() && playAudioFile(customPath)) {
            return
        }

        // 2. Fallback to offline local Android TTS if enabled
        if (!voice.ttsEnabled) return

        val spokenMoney = MoneyFormat.centsToSpokenChinese(tx.amountCents)
        val direction = if (tx.type == TransactionType.INCOME) "收入" else "支出"
        val channelName = if (tx.channel == PaymentChannel.MANUAL) "" else PaymentChannel.label(tx.channel)
        val companion = settings.skin.companionName.ifBlank { "汐" }
        val userTitle = settings.skin.userTitle.ifBlank { "主人" }

        val text = if (settings.animeCompanionMode) {
            when {
                budgetWarningTriggered ->
                    "喂喂${userTitle}，本月预算快见底啦，刚刚${channelName}${direction}${spokenMoney}，分类${tx.category}"
                tx.type == TransactionType.INCOME ->
                    "回血啦${userTitle}，${companion}记好${channelName}${direction}${spokenMoney}，分类${tx.category}"
                else ->
                    "${companion}记好啦，${channelName}${direction}${spokenMoney}，分类${tx.category}"
            }
        } else {
            "已记录${channelName}${direction}${spokenMoney}，分类${tx.category}"
        }

        speak(text, voice.ttsPitch, voice.ttsSpeed)
    }

    fun previewTts(settings: LedgerSettings) {
        val companion = settings.skin.companionName.ifBlank { "汐" }
        val userTitle = settings.skin.userTitle.ifBlank { "主人" }
        val sample = if (settings.animeCompanionMode) {
            "${companion}记好啦，${userTitle}今天喝瑞幸咖啡支出十八块五，分类奶茶零食喵"
        } else {
            "已记录微信支付支出十八块五，分类奶茶零食"
        }
        speak(sample, settings.voice.ttsPitch, settings.voice.ttsSpeed)
    }

    fun playAudioFile(path: String): Boolean {
        val file = File(path)
        if (!file.exists() || !file.canRead()) return false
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
                start()
            }
            mediaPlayer = mp
            true
        } catch (_: Exception) {
            stopMediaPlayer()
            false
        }
    }

    private fun speak(text: String, pitch: Float, speed: Float) {
        ensureTtsInitialized()
        if (ttsReady) {
            speakNow(text, pitch, speed)
        } else {
            pendingUtterance = Triple(text, pitch, speed)
        }
    }

    private fun speakNow(text: String, pitch: Float, speed: Float) {
        val engine = tts ?: return
        engine.setPitch(pitch.coerceIn(0.6f, 1.8f))
        engine.setSpeechRate(speed.coerceIn(0.6f, 1.8f))
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "starxi_${System.currentTimeMillis()}")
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
