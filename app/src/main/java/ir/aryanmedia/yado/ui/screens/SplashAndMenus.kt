package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import ir.aryanmedia.yado.model.AssetCache
import ir.aryanmedia.yado.ui.*
import kotlin.math.ceil
import kotlin.math.min

/**
 * Brand splash screen playing the bundled `assets/splash_video.mp4` on a TextureView
 * with fallback pastel emblem underneath so zero black-frame flash occurs on slow TVs.
 */
class SplashView(
    context: Context,
    ui: UiScale,
    private val muted: Boolean,
    private val onFinished: () -> Unit
) : FrameLayout(context) {

    private val handler = Handler(Looper.getMainLooper())
    private val textureView: TextureView
    private var mediaPlayer: MediaPlayer? = null
    private var videoSurface: Surface? = null
    private var finished = false
    private val fallbackTimeout = Runnable { finishOnce() }

    init {
        setBackgroundColor(Color.parseColor("#E1DCE2"))
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        isFocusable = true
        isFocusableInTouchMode = true
        isClickable = true

        // Fallback static emblem visible instantaneously before frame 1 decodes
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setGravity(Gravity.CENTER)
        }
        val logo = ImageView(context).apply {
            val bmp = try {
                BitmapFactory.decodeStream(
                    context.resources.openRawResource(
                        context.resources.getIdentifier("ic_launcher_foreground", "mipmap", context.packageName)
                    )
                )
            } catch (_: Throwable) {
                null
            }
            if (bmp != null) setImageBitmap(bmp)
            scaleX = 0.8f
            scaleY = 0.8f
            alpha = 0f
            animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(380)
                .setInterpolator(OvershootInterpolator(1.4f))
                .start()
        }
        val size = ui.px(230f)
        box.addView(logo, LinearLayout.LayoutParams(size, size))

        val title = TextView(context).apply {
            text = "یادو ۲"
            typeface = Fonts.koodak
            setTextColor(Color.parseColor("#2B3A55"))
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(80f))
            gravity = Gravity.CENTER
            alpha = 0f
            animate().alpha(1f).setStartDelay(100).setDuration(280).start()
        }
        box.addView(title, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = ui.px(10f)
        })
        addView(box, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        textureView = TextureView(context).apply {
            alpha = 0f
            isOpaque = false
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    startVideo(surface, width, height)
                }

                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                    mediaPlayer?.let { mp ->
                        if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                            applyVideoTransform(width, height, mp.videoWidth, mp.videoHeight)
                        }
                    }
                }

                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                    releasePlayer()
                    return true
                }

                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                    if (this@apply.alpha < 0.01f) {
                        this@apply.animate().alpha(1f).setDuration(180).start()
                    }
                }
            }
        }
        addView(textureView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Safety watchdog: never block app startup longer than ~11.5s even if video decoder stalls
        handler.postDelayed(fallbackTimeout, 11500L)
    }

    private fun startVideo(surfaceTexture: SurfaceTexture, vw: Int, vh: Int) {
        if (finished) return
        try {
            val afd = context.assets.openFd("splash_video.mp4")
            val surf = Surface(surfaceTexture)
            videoSurface = surf
            val mp = MediaPlayer().apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build()
                    )
                } else {
                    @Suppress("DEPRECATION")
                    setAudioStreamType(AudioManager.STREAM_MUSIC)
                }
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setSurface(surf)
                setOnVideoSizeChangedListener { _, vidW, vidH ->
                    if (vidW > 0 && vidH > 0) {
                        applyVideoTransform(textureView.width.coerceAtLeast(vw), textureView.height.coerceAtLeast(vh), vidW, vidH)
                    }
                }
                setOnPreparedListener { player ->
                    if (finished) {
                        releasePlayer()
                        return@setOnPreparedListener
                    }
                    if (player.videoWidth > 0 && player.videoHeight > 0) {
                        applyVideoTransform(textureView.width.coerceAtLeast(vw), textureView.height.coerceAtLeast(vh), player.videoWidth, player.videoHeight)
                    }
                    val vol = if (muted) 0f else 0.9f
                    player.setVolume(vol, vol)
                    player.start()
                    textureView.animate().alpha(1f).setDuration(220).start()
                }
                setOnCompletionListener { finishOnce() }
                setOnErrorListener { _, _, _ ->
                    finishOnce()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (_: Throwable) {
            handler.postDelayed(fallbackTimeout, 950L)
        }
    }

    private fun applyVideoTransform(viewW: Int, viewH: Int, vidW: Int, vidH: Int) {
        if (viewW <= 0 || viewH <= 0 || vidW <= 0 || vidH <= 0) return
        val sx = viewW.toFloat() / vidW.toFloat()
        val sy = viewH.toFloat() / vidH.toFloat()
        val scale = min(sx, sy)
        val scaledW = vidW * scale
        val scaledH = vidH * scale
        val matrix = Matrix().apply {
            setScale(scaledW / viewW.toFloat(), scaledH / viewH.toFloat(), viewW / 2f, viewH / 2f)
        }
        textureView.setTransform(matrix)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) {
            finishOnce()
        }
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            finishOnce()
        }
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        return when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE -> super.dispatchKeyEvent(event)
            else -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    finishOnce()
                }
                true
            }
        }
    }

    private fun finishOnce() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { finishOnce() }
            return
        }
        if (finished) return
        finished = true
        handler.removeCallbacks(fallbackTimeout)
        releasePlayer()
        onFinished()
    }

    fun releasePlayer() {
        handler.removeCallbacks(fallbackTimeout)
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        } catch (_: Throwable) {
        }
        mediaPlayer = null
        try {
            videoSurface?.release()
        } catch (_: Throwable) {
        }
        videoSurface = null
    }

    override fun onDetachedFromWindow() {
        releasePlayer()
        super.onDetachedFromWindow()
    }
}

data class MenuCardSpec(
    val id: String,
    val title: String,
    val cardAsset: String?,
    val fallbackIcon: String?,
    val accentColor: Int,
    val voiceClip: String?,
    val locked: Boolean = false,
    val onSelect: () -> Unit
)

/**
 * Centered symmetric card-menu grid supporting:
 * - Main menu (2x4)
 * - Sub-category / level menus (2 -> 1x2, 3 -> 1x3, 4 -> 2x2, 6 -> 2x3, 8 -> 2x4)
 * Cards are generously sized and cleanly centered horizontally & vertically.
 */
class SymmetricMenuGridView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val cache: AssetCache,
    private val headerTitle: String?,
    private val cards: List<MenuCardSpec>,
    private val isMainMenu: Boolean = false
) : FrameLayout(context) {

    private data class MenuTileEntry(
        val card: ImageCardView,
        val label: TextView,
        val accentColor: Int
    )

    private val entries = ArrayList<MenuTileEntry>()
    private val titleView: TextView?

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        clipChildren = false
        clipToPadding = false
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setGravity(Gravity.CENTER)
            setPadding(ui.px(24f), ui.px(12f), ui.px(24f), ui.px(12f))
        }

        if (!headerTitle.isNullOrEmpty()) {
            titleView = TextView(context).apply {
                text = headerTitle
                typeface = Fonts.koodak
                setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(44f))
                setTextColor(palette.textPrimary)
                gravity = Gravity.CENTER
            }
            root.addView(titleView, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ui.px(14f)
            })
        } else {
            titleView = null
        }

        val isWide = ui.widthPx >= ui.heightPx
        val cols = when {
            cards.size <= 3 -> cards.size.coerceAtLeast(1)
            cards.size == 4 -> 2
            cards.size <= 6 -> 3
            cards.size == 10 && isWide -> 5
            cards.size >= 9 && !isWide -> 3
            else -> 4
        }
        val rows = ceil(cards.size.toDouble() / cols).toInt()

        // Reserve dedicated space beneath each clay card frame for its crisp Persian title
        val rightReserve = if (isMainMenu) 0 else ui.mobileRightReserve
        val availW = ui.widthPx - ui.sidebarReservedW - rightReserve - ui.px(44f)
        val availH = ui.heightPx - ui.safeY * 2 - ui.px(if (headerTitle != null) 114f else 34f)
        val colGap = ui.px(if (isMainMenu) 22f else 20f)
        val rowGap = ui.px(if (isMainMenu) 14f else 16f)
        val labelTopGap = ui.px(6f)
        val labelHeight = ui.px(if (rows >= 3) 38f else 46f)
        val labelSlotH = labelTopGap + labelHeight

        val maxCardW = (availW - colGap * (cols - 1)) / cols
        val maxCardH = (availH - rowGap * (rows - 1)) / rows - labelSlotH
        val capSize = ui.px(
            when {
                rows == 1 && cols <= 2 -> 560f
                rows == 1 -> 460f
                rows == 2 && cols <= 3 -> 390f
                else -> 320f
            }
        )
        val cardSize = (min(maxCardW, maxCardH).coerceAtMost(capSize) * 0.96f)
            .toInt()
            .coerceAtLeast(ui.px(108f))
        val cardW = cardSize
        val cardH = cardSize
        val labelMaxW = cardW
        val baseLabelPx = (cardSize * 0.145f).coerceIn(ui.textPx(20f), ui.textPx(36f))
        val minLabelPx = ui.textPx(15f)

        val gridContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setGravity(Gravity.CENTER)
        }

        var idx = 0
        for (r in 0 until rows) {
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
                setGravity(Gravity.CENTER)
                layoutDirection = LAYOUT_DIRECTION_RTL
            }
            val itemsInRow = min(cols, cards.size - idx)
            for (c in 0 until itemsInRow) {
                val spec = cards[idx]
                val cellBox = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    clipChildren = false
                    clipToPadding = false
                    setGravity(Gravity.CENTER_HORIZONTAL)
                }

                val labelView = TextView(context).apply {
                    text = spec.title
                    typeface = Fonts.koodak
                    setTextColor(palette.textPrimary)
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    includeFontPadding = false
                    var sz = baseLabelPx
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, sz)
                    while (paint.measureText(spec.title) > labelMaxW && sz > minLabelPx) {
                        sz -= 1.2f
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, sz)
                    }
                }

                val cardView = ImageCardView(context, ui, palette) { done ->
                    val asset = spec.cardAsset
                    if (asset != null) cache.loadAsync(asset, preferOpaque = true, onReady = done)
                    else done(null)
                }.apply {
                    fallbackIcon = spec.fallbackIcon
                    titleText = spec.title
                    contentDescription = spec.title
                    accentTint = spec.accentColor
                    fillColor = YadoTheme.blendColor(palette.surface, spec.accentColor, if (palette.dark) 0.24f else 0.16f)
                    locked = spec.locked
                    showQuizBadge = spec.id.startsWith("quiz_") || spec.id.startsWith("q_")
                    imageFillOnly = false
                    showBottomLabel = false
                    fullImageAspect = true
                    cardRadius = (cardSize * 0.22f).coerceIn(ui.pxF(22f), ui.pxF(44f))
                    setOnClickListener {
                        playPressBounce()
                        spec.onSelect()
                    }
                    setOnFocusChangeListener { _, hasFocus ->
                        labelView.animate()
                            .scaleX(if (hasFocus) 1.07f else 1f)
                            .scaleY(if (hasFocus) 1.07f else 1f)
                            .setDuration(150)
                            .start()
                        labelView.setTextColor(
                            if (hasFocus) {
                                if (palette.dark) spec.accentColor else YadoTheme.BRAND_NAVY
                            } else {
                                palette.textPrimary
                            }
                        )
                    }
                }

                cellBox.addView(cardView, LinearLayout.LayoutParams(cardW, cardH))
                cellBox.addView(
                    labelView,
                    LinearLayout.LayoutParams(labelMaxW, labelHeight).apply {
                        topMargin = labelTopGap
                    }
                )

                // Staggered subtle entrance pop on the whole menu tile (card + label below)
                cellBox.alpha = 0f
                cellBox.translationY = ui.pxF(18f)
                cellBox.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay((idx * 30L).coerceAtMost(240L))
                    .setDuration(240)
                    .start()

                entries.add(MenuTileEntry(cardView, labelView, spec.accentColor))
                val lp = LinearLayout.LayoutParams(cardW, LayoutParams.WRAP_CONTENT)
                if (c < itemsInRow - 1) lp.marginEnd = colGap
                rowLayout.addView(cellBox, lp)
                idx++
            }
            val rlp = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            if (r < rows - 1) rlp.bottomMargin = rowGap
            gridContainer.addView(rowLayout, rlp)
        }

        root.addView(gridContainer, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
    }

    fun requestInitialFocus() {
        entries.firstOrNull()?.card?.post { entries.firstOrNull()?.card?.requestFocus() }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        titleView?.setTextColor(p.textPrimary)
        entries.forEach { entry ->
            entry.card.fillColor = YadoTheme.blendColor(p.surface, entry.accentColor, if (p.dark) 0.24f else 0.16f)
            entry.card.applyPalette(p)
            entry.label.setTextColor(
                if (entry.card.isFocused) {
                    if (p.dark) entry.accentColor else YadoTheme.BRAND_NAVY
                } else {
                    p.textPrimary
                }
            )
        }
    }
}
