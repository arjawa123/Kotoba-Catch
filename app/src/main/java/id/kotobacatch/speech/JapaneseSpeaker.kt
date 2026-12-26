package id.kotobacatch.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import id.kotobacatch.i18n.tr
import id.kotobacatch.ui.theme.InkToast
import java.util.Locale

/**
 * Text-to-speech bahasa Jepang untuk membacakan bacaan kata (kana), seperti di Takoboto.
 * Satu instance TextToSpeech dipakai ulang. Saat pertama dipanggil, mesin diinisialisasi dulu
 * dan kalimat yang diminta langsung dibacakan begitu siap.
 */
object JapaneseSpeaker {

    private const val UTTERANCE = "kotoba"

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    fun speak(context: Context, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val engine = tts
        when {
            engine != null && ready -> say(engine, clean)
            // Masih inisialisasi: simpan, dibacakan saat onInit selesai
            engine != null -> pending = clean
            else -> {
                pending = clean
                val app = context.applicationContext
                tts = TextToSpeech(app) { status -> onInit(app, status) }
            }
        }
    }

    private fun onInit(app: Context, status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            fail(app, engine, "Text-to-speech tidak tersedia di perangkat ini")
            return
        }
        val result = engine.setLanguage(Locale.JAPANESE)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            fail(app, engine, tr("Japanese voice isn't installed. Install it in Android's Text-to-speech settings.", "Suara bahasa Jepang belum terpasang. Pasang lewat pengaturan Text-to-speech Android"))
            return
        }
        ready = true
        pending?.let { say(engine, it) }
    }

    private fun say(engine: TextToSpeech, text: String) {
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE)
        pending = null
    }

    private fun fail(app: Context, engine: TextToSpeech, message: String) {
        ready = false
        pending = null
        engine.shutdown()
        tts = null
        InkToast.show(app, message)
    }
}
