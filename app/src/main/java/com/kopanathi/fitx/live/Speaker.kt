package com.kopanathi.fitx.live

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.kopanathi.fitx.core.Lang
import com.kopanathi.fitx.data.Settings
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The coach's voice. It uses the phone's own speech engine, so it is free, private and works offline. */
class Speaker(private val app: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var first: Pair<String, Boolean>? = null
    private var s = Settings()
    private var applied = ""
    private val _talking = MutableStateFlow(false)
    val talking: StateFlow<Boolean> = _talking.asStateFlow()
    private val _missing = MutableStateFlow<Lang?>(null)

    /** Set when the phone has no voice for the chosen language. */
    val missing: StateFlow<Lang?> = _missing.asStateFlow()
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focus: AudioFocusRequest? = null
    private var n = 0

    fun setup(settings: Settings) {
        s = settings
        if (tts == null) tts = TextToSpeech(app) { ok ->
            ready = ok == TextToSpeech.SUCCESS
            if (ready) {
                tts?.setAudioAttributes(
                    AudioAttributes.Builder().setUsage(
                        AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
                    ).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                )
                tts?.setOnUtteranceProgressListener(listener)
                tune()
                first?.let { say(it.first, it.second) }
                first = null
            } else _missing.value = s.lang
        } else if (ready) tune()
    }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(id: String?) {
            _talking.value = true
        }

        override fun onDone(id: String?) = end(id)

        @Deprecated("Deprecated in Java")
        override fun onError(id: String?) = end(id)

        override fun onError(id: String?, code: Int) = end(id)

        override fun onStop(id: String?, interrupted: Boolean) = end(id)
    }

    private fun end(id: String?) {
        if (id == null || id == "f$n") {
            _talking.value = false
            release()
        }
    }

    private fun tune() {
        val t = tts ?: return
        val key = "${s.lang}|${s.femaleVoice}|${s.style}|${s.rate}"
        if (key == applied) return
        val loc = Locale.forLanguageTag(s.lang.tag)
        val r = t.setLanguage(loc)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            _missing.value = s.lang
            t.setLanguage(Locale.forLanguageTag(Lang.EN.tag))
        } else _missing.value = null
        // Android has no official "male or female" flag, so known voice names are used and pitch fills the gap
        val voices = runCatching {
            t.voices?.filter {
                it.locale.language == loc.language &&
                    !it.isNetworkConnectionRequired &&
                    "notInstalled" !in (it.features ?: emptySet())
            }
        }.getOrNull().orEmpty()
        val want = if (s.femaleVoice) FEMALE else MALE
        val pick = voices.sortedBy {
            if (it.locale.country == loc.country) 0 else 1
        }.firstOrNull { v -> want.any { v.name.contains(it, true) } }
        if (pick != null) runCatching { t.voice = pick }
        t.setPitch(s.style.pitch * if (pick == null && !s.femaleVoice) .78f else 1f)
        t.setSpeechRate((s.style.rate * s.rate).toFloat())
        applied = key
    }

    /** `now` replaces whatever is being said. Otherwise the line waits its turn. */
    fun say(text: String, now: Boolean = true) {
        if (s.silent || text.isBlank() || _missing.value == s.lang) return
        val t = tts
        if (t == null || !ready) {
            first = text to now
            return
        }
        hold()
        n++
        t.speak(
            text,
            if (now) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
            Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, s.volume.toFloat())
            },
            "f$n"
        )
    }

    fun hush() {
        first = null
        tts?.stop()
        _talking.value = false
        release()
    }

    private fun hold() {
        if (Build.VERSION.SDK_INT >= 26) {
            if (focus == null) {
                focus = AudioFocusRequest.Builder(
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                ).setAudioAttributes(
                    AudioAttributes.Builder().setUsage(
                        AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
                    ).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
                ).build()
                audio.requestAudioFocus(focus!!)
            }
        }
    }

    private fun release() {
        if (Build.VERSION.SDK_INT >= 26) {
            focus?.let { audio.abandonAudioFocusRequest(it) }
            focus = null
        }
    }

    fun close() {
        hush()
        tts?.shutdown()
        tts = null
        ready = false
        applied = ""
    }

    companion object {
        private val FEMALE = listOf("ena-", "enc-", "hia-", "hic-", "tef-", "tpf-", "sfg-", "female", "#f")
        private val MALE =
            listOf("end-", "ene-", "hid-", "hie-", "tem-", "teg-", "tpd-", "iom-", "male_", "-male", "#m")
    }
}
