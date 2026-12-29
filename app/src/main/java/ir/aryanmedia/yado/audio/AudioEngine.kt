package ir.aryanmedia.yado.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import ir.aryanmedia.yado.model.Catalog
import ir.aryanmedia.yado.model.Prefs
import java.util.Random

class AudioEngine(private val context: Context, private val prefs: Prefs) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val rng = Random()

    private val soundPool: SoundPool
    private val sfxIds = HashMap<String, Int>()
    private var player: MediaPlayer? = null
    private var sequenceToken = 0

    init {
        soundPool = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
        } else {
            @Suppress("DEPRECATION")
            SoundPool(4, AudioManager.STREAM_MUSIC, 0)
        }
    }

    fun preloadSfx(catalog: Catalog) {
        val all = catalog.clickSfx + listOf(
            catalog.wrongSfx,
            catalog.correctSfx,
            catalog.transitionSfx,
            catalog.fanfareSfx
        )
        for (path in all) {
            try {
                context.assets.openFd(path).use { afd ->
                    sfxIds[path] = soundPool.load(afd, 1)
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun playRandomClick(catalog: Catalog) {
        if (catalog.clickSfx.isEmpty()) return
        val pick = catalog.clickSfx[rng.nextInt(catalog.clickSfx.size)]
        playSfx(pick)
    }

    fun playSfx(assetPath: String) {
        if (prefs.muted || !prefs.sfxEnabled) return
        val id = sfxIds[assetPath] ?: return
        soundPool.play(id, 0.82f, 0.82f, 1, 0, 1.0f)
    }

    fun stopVoice() {
        sequenceToken++
        mainHandler.removeCallbacksAndMessages(null)
        try {
            player?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        } catch (_: Throwable) {
        }
        player = null
    }

    fun playVoice(assetPath: String?, onComplete: (() -> Unit)? = null) {
        stopVoice()
        if (assetPath.isNullOrEmpty() || prefs.muted || !prefs.narratorEnabled) {
            if (onComplete != null) {
                mainHandler.post { onComplete() }
            }
            return
        }
        val token = sequenceToken
        startMediaClip(assetPath) {
            if (token == sequenceToken) onComplete?.invoke()
        }
    }

    fun playSequence(
        clips: List<String>,
        gapMs: Long = 140L,
        onComplete: (() -> Unit)? = null
    ) {
        stopVoice()
        val valid = clips.filter { it.isNotEmpty() }
        if (valid.isEmpty() || prefs.muted || !prefs.narratorEnabled) {
            if (onComplete != null) mainHandler.post { onComplete() }
            return
        }
        val token = sequenceToken
        playStep(valid, 0, gapMs, token, onComplete)
    }

    /**
     * Plays an arbitrary ordered list of asset clips (voice or animal sound) regardless of
     * narratorEnabled — callers filter clips according to user prefs beforehand.
     */
    fun playClipSequence(
        clips: List<String>,
        gapMs: Long = 200L,
        onComplete: (() -> Unit)? = null
    ) {
        stopVoice()
        val valid = clips.filter { it.isNotEmpty() }
        if (valid.isEmpty() || prefs.muted) {
            if (onComplete != null) mainHandler.post { onComplete() }
            return
        }
        val token = sequenceToken
        playStep(valid, 0, gapMs, token, onComplete)
    }

    /**
     * Plays a single non-narrator sound clip (such as a real animal sound) respecting only mute.
     */
    fun playClip(assetPath: String?, onComplete: (() -> Unit)? = null) {
        stopVoice()
        if (assetPath.isNullOrEmpty() || prefs.muted) {
            if (onComplete != null) mainHandler.post { onComplete() }
            return
        }
        val token = sequenceToken
        startMediaClip(assetPath) {
            if (token == sequenceToken) onComplete?.invoke()
        }
    }

    /**
     * Plays [clip] repeated [repeatCount] times with [pauseBetweenMs] silence between repeats.
     */
    fun playRepeated(
        clip: String,
        repeatCount: Int,
        pauseBetweenMs: Long,
        onAllDone: () -> Unit
    ) {
        val clips = if (clip.isNotEmpty() && prefs.narratorEnabled) listOf(clip) else emptyList()
        playRepeatedClips(clips, repeatCount, pauseBetweenMs, gapWithinMs = 200L, onAllDone = onAllDone)
    }

    /**
     * Plays [clips] (e.g. [item name, real animal sound]) repeated [repeatCount] times
     * with [pauseBetweenMs] silence between full repeats.
     */
    fun playRepeatedClips(
        clips: List<String>,
        repeatCount: Int,
        pauseBetweenMs: Long,
        gapWithinMs: Long = 220L,
        onAllDone: () -> Unit
    ) {
        stopVoice()
        val token = sequenceToken
        val count = repeatCount.coerceIn(1, 10)
        val valid = clips.filter { it.isNotEmpty() }
        if (valid.isEmpty() || prefs.muted) {
            val estimatedMs = if (count <= 1) 1200L else (count * 1200L) + ((count - 1) * pauseBetweenMs)
            mainHandler.postDelayed({
                if (token == sequenceToken) onAllDone()
            }, estimatedMs)
            return
        }
        playRepeatClipsStep(valid, 0, count, gapWithinMs, pauseBetweenMs, token, onAllDone)
    }

    private fun playRepeatClipsStep(
        clips: List<String>,
        index: Int,
        total: Int,
        gapWithinMs: Long,
        pauseBetweenMs: Long,
        token: Int,
        onAllDone: () -> Unit
    ) {
        if (token != sequenceToken) return
        playStep(clips, 0, gapWithinMs, token) {
            if (token != sequenceToken) return@playStep
            if (index + 1 >= total) {
                onAllDone()
            } else {
                mainHandler.postDelayed({
                    if (token == sequenceToken) {
                        playRepeatClipsStep(clips, index + 1, total, gapWithinMs, pauseBetweenMs, token, onAllDone)
                    }
                }, pauseBetweenMs)
            }
        }
    }

    private fun playStep(
        clips: List<String>,
        index: Int,
        gapMs: Long,
        token: Int,
        onComplete: (() -> Unit)?
    ) {
        if (token != sequenceToken) return
        if (index >= clips.size) {
            onComplete?.invoke()
            return
        }
        startMediaClip(clips[index]) {
            if (token != sequenceToken) return@startMediaClip
            if (index + 1 >= clips.size) {
                onComplete?.invoke()
            } else {
                mainHandler.postDelayed({
                    if (token == sequenceToken) {
                        playStep(clips, index + 1, gapMs, token, onComplete)
                    }
                }, gapMs)
            }
        }
    }

    private fun startMediaClip(assetPath: String, onFinished: () -> Unit) {
        val token = sequenceToken
        try {
            val mp = MediaPlayer()
            context.assets.openFd(assetPath).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            } else {
                @Suppress("DEPRECATION")
                mp.setAudioStreamType(AudioManager.STREAM_MUSIC)
            }
            mp.setOnCompletionListener {
                if (token == sequenceToken) {
                    try { it.reset(); it.release() } catch (_: Throwable) {}
                    if (player === it) player = null
                    onFinished()
                }
            }
            mp.setOnErrorListener { _, _, _ ->
                if (token == sequenceToken) {
                    try { mp.reset(); mp.release() } catch (_: Throwable) {}
                    if (player === mp) player = null
                    onFinished()
                }
                true
            }
            mp.prepare()
            player = mp
            mp.start()
        } catch (_: Throwable) {
            onFinished()
        }
    }

    fun pause() {
        stopVoice()
        try {
            soundPool.autoPause()
        } catch (_: Throwable) {
        }
    }

    fun resume() {
        try {
            soundPool.autoResume()
        } catch (_: Throwable) {
        }
    }

    fun release() {
        stopVoice()
        soundPool.release()
    }
}
