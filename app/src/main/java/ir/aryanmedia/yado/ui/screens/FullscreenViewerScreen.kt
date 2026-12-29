package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import ir.aryanmedia.yado.audio.AudioEngine
import ir.aryanmedia.yado.model.AssetCache
import ir.aryanmedia.yado.model.CategoryGroup
import ir.aryanmedia.yado.model.ContentItem
import ir.aryanmedia.yado.model.Domain
import ir.aryanmedia.yado.model.Prefs
import ir.aryanmedia.yado.ui.*
import java.util.Collections
import kotlin.math.abs
import kotlin.math.min

/**
 * Fullscreen card viewer and Slideshow player styled in Kids Claymorphism:
 * - Jobs (1:1 person + 16:9 workplace): side-by-side layered clay spread with 1:1 square on the LEFT overlapping the 16:9 card on the RIGHT.
 * - Other wide 16:9 images (Animals): full-bleed inside the viewer canvas.
 * - 1:1 square images (Fruits/Veg) / Colors / Shapes: centered inside a puffy 3D clay frame over a soft frosted backdrop.
 * - Supports D-pad, Air Mouse, Left/Right clay edge buttons, touch swipe left/right, and tap left/center/right zones.
 * - Single-line auto-fitting puffy clay title pill at the bottom (6 sizes including 2× and 3× XXL modes).
 */
class FullscreenViewerView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val cache: AssetCache,
    private val prefs: Prefs,
    private val audio: AudioEngine,
    private val group: CategoryGroup,
    startIndex: Int,
    private val isSlideshow: Boolean,
    private val backdropBitmap: Bitmap?,
    playSeeAndHearFirst: Boolean,
    private val onClose: () -> Unit,
    itemsOverride: List<ContentItem>? = null,
    randomOverride: Boolean? = null
) : FrameLayout(context) {

    private val handler = Handler(Looper.getMainLooper())
    private val effectiveItems: List<ContentItem> = itemsOverride ?: group.items
    private val order: List<Int>
    private var pos = 0
    private var currentBitmap: Bitmap? = null
    private var currentWideBitmap: Bitmap? = null
    private var isWideMode = false
    private var isJobSplitMode = false
    private var activeToken = 0

    private val canvasView: ViewerCanvasView
    private val leftArrowBtn: ArrowEdgeButton
    private val rightArrowBtn: ArrowEdgeButton

    init {
        layoutDirection = LAYOUT_DIRECTION_LTR
        isFocusable = true
        isFocusableInTouchMode = true

        if (isSlideshow) {
            val useRandom = randomOverride ?: prefs.slideshowRandom
            order = if (itemsOverride != null) {
                effectiveItems.indices.toList()
            } else {
                val activeItems = prefs.activeItemsFor(group)
                val activeIndices = activeItems.mapNotNull { act ->
                    val i = effectiveItems.indexOfFirst { it.id == act.id }
                    if (i >= 0) i else null
                }.ifEmpty { effectiveItems.indices.toList() }
                if (useRandom) {
                    activeIndices.toMutableList().apply { Collections.shuffle(this) }
                } else {
                    activeIndices
                }
            }
            pos = 0
        } else {
            order = effectiveItems.indices.toList()
            pos = order.indexOf(startIndex).coerceAtLeast(0)
        }

        canvasView = ViewerCanvasView(context)
        addView(canvasView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        val arrowW = ui.arrowW
        val arrowH = ui.arrowH
        leftArrowBtn = ArrowEdgeButton(context, ui, palette, FaIcons.CHEVRON_LEFT) {
            stepBy(-1, slideDir = +1)
        }
        rightArrowBtn = ArrowEdgeButton(context, ui, palette, FaIcons.CHEVRON_RIGHT) {
            stepBy(+1, slideDir = -1)
        }
        addView(leftArrowBtn, LayoutParams(arrowW, arrowH, Gravity.LEFT or Gravity.CENTER_VERTICAL).apply {
            leftMargin = ui.px(12f)
        })
        addView(rightArrowBtn, LayoutParams(arrowW, arrowH, Gravity.RIGHT or Gravity.CENTER_VERTICAL).apply {
            rightMargin = ui.px(16f)
        })

        showCurrent(initialSeeAndHear = playSeeAndHearFirst, slideDir = 0)
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        leftArrowBtn.applyPalette(p)
        rightArrowBtn.applyPalette(p)
        canvasView.invalidate()
    }

    private fun currentItem(): ContentItem = effectiveItems[order[pos]]

    private fun buildItemClips(item: ContentItem, includeSeeAndHear: Boolean = false): List<String> {
        val list = ArrayList<String>(3)
        if (includeSeeAndHear && prefs.narratorEnabled) {
            val clipSee = (context.applicationContext as ir.aryanmedia.yado.YadoApp).catalog.pickSeeAndHear()
            if (clipSee.isNotEmpty()) list.add(clipSee)
        }
        if (prefs.narratorEnabled && item.voiceClip.isNotEmpty()) {
            list.add(item.voiceClip)
        }
        if (prefs.animalSoundsEnabled && !item.animalSoundAsset.isNullOrEmpty()) {
            list.add(item.animalSoundAsset)
        }
        return list
    }

    private fun replayCurrentAudio() {
        val clips = buildItemClips(currentItem(), includeSeeAndHear = false)
        audio.playClipSequence(clips, gapMs = 220L)
    }

    private fun stepBy(delta: Int, slideDir: Int = if (delta > 0) -1 else +1) {
        pos = (pos + delta + order.size) % order.size
        showCurrent(initialSeeAndHear = false, slideDir = slideDir)
    }

    private fun showCurrent(initialSeeAndHear: Boolean, slideDir: Int) {
        activeToken++
        val myToken = activeToken
        handler.removeCallbacksAndMessages(null)
        audio.stopVoice()

        val item = currentItem()
        val wide = item.wideAsset
        val sq = item.imageAsset ?: item.thumbAsset

        if ((item.domain == Domain.JOBS || item.domain == Domain.SPORTS) && sq != null && wide != null) {
            isJobSplitMode = true
            isWideMode = false
            currentBitmap = null
            currentWideBitmap = null
            canvasView.animateCardIn(slideDir)

            cache.loadAsync(sq, preferOpaque = true) { bmp ->
                post {
                    if (myToken == activeToken) {
                        currentBitmap = bmp
                        canvasView.invalidate()
                    }
                }
            }
            cache.loadAsync(wide, preferOpaque = true) { bmp ->
                post {
                    if (myToken == activeToken) {
                        currentWideBitmap = bmp
                        canvasView.invalidate()
                    }
                }
            }
        } else {
            isJobSplitMode = false
            currentWideBitmap = null
            val assetToLoad = wide ?: sq
            isWideMode = wide != null

            if (assetToLoad != null) {
                cache.loadAsync(assetToLoad, preferOpaque = true) { bmp ->
                    post {
                        if (myToken == activeToken) {
                            currentBitmap = bmp
                            canvasView.animateCardIn(slideDir)
                        }
                    }
                }
            } else {
                currentBitmap = null
                canvasView.animateCardIn(slideDir)
            }
        }

        val nextItem = effectiveItems[order[(pos + 1) % order.size]]
        if (nextItem.domain == Domain.JOBS || nextItem.domain == Domain.SPORTS) {
            cache.preload(nextItem.imageAsset ?: nextItem.thumbAsset, preferOpaque = true)
            cache.preload(nextItem.wideAsset, preferOpaque = true)
        } else {
            cache.preload(nextItem.wideAsset ?: nextItem.imageAsset ?: nextItem.thumbAsset, preferOpaque = true)
        }

        if (isSlideshow) {
            val repeats = prefs.slideshowRepeats
            val pauseMs = prefs.slideshowRepeatPauseSec * 1000L
            val intervalMs = prefs.slideshowIntervalSec * 1000L
            val startMs = System.currentTimeMillis()
            val clips = buildItemClips(item, includeSeeAndHear = false)
            audio.playRepeatedClips(clips, repeats, pauseMs, gapWithinMs = 240L) {
                if (myToken != activeToken) return@playRepeatedClips
                if (repeats <= 1) {
                    val elapsed = System.currentTimeMillis() - startMs
                    val remain = (intervalMs - elapsed).coerceAtLeast(450L)
                    handler.postDelayed({
                        if (myToken == activeToken) stepBy(+1, slideDir = -1)
                    }, remain)
                } else {
                    handler.postDelayed({
                        if (myToken == activeToken) stepBy(+1, slideDir = -1)
                    }, 900L)
                }
            }
        } else {
            val clips = buildItemClips(item, includeSeeAndHear = initialSeeAndHear)
            audio.playClipSequence(clips, gapMs = if (initialSeeAndHear) 180L else 220L)
        }
    }

    fun onHostStop() {
        activeToken++
        handler.removeCallbacksAndMessages(null)
    }

    fun onHostStart() {
        showCurrent(initialSeeAndHear = false, slideDir = 0)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        activeToken++
        handler.removeCallbacksAndMessages(null)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (!rightArrowBtn.isFocused && !leftArrowBtn.isFocused) {
                        stepBy(+1, slideDir = -1)
                        return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (!rightArrowBtn.isFocused && !leftArrowBtn.isFocused) {
                        stepBy(-1, slideDir = +1)
                        return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    if (!rightArrowBtn.isFocused && !leftArrowBtn.isFocused) {
                        SparkleBus.emitViewCenter(canvasView)
                        replayCurrentAudio()
                        return true
                    }
                }
                KeyEvent.KEYCODE_BACK -> {
                    onClose()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private inner class ViewerCanvasView(context: Context) : View(context) {
        private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val frostPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Fonts.koodak
            textAlign = Paint.Align.CENTER
        }
        private val clipPath = Path()
        private val rect = RectF()

        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
        private var downX = 0f
        private var downY = 0f
        private var downTime = 0L
        private var draggingHoriz = false

        fun animateCardIn(slideDir: Int = 0) {
            animate().cancel()
            alpha = 0.80f
            scaleX = 0.95f
            scaleY = 0.95f
            translationX = if (slideDir != 0) -slideDir * ui.pxF(56f) else 0f
            animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationX(0f)
                .setDuration(240)
                .setInterpolator(OvershootInterpolator(1.3f))
                .start()
            invalidate()
        }

        private fun playTapBounce(rawX: Float, rawY: Float) {
            animate().cancel()
            scaleX = 1.035f
            scaleY = 0.95f
            animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(OvershootInterpolator(2.0f)).start()
            SparkleBus.emitScreen(rawX, rawY)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    downX = event.x
                    downY = event.y
                    downTime = event.eventTime
                    draggingHoriz = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - downX
                    val dy = event.y - downY
                    if (!draggingHoriz && abs(dx) > touchSlop && abs(dx) > abs(dy) * 1.15f) {
                        draggingHoriz = true
                    }
                    if (draggingHoriz) {
                        translationX = dx * 0.45f
                        val prog = (abs(dx) / (width.coerceAtLeast(1) * 0.55f)).coerceIn(0f, 1f)
                        alpha = 1f - prog * 0.25f
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    val dx = event.x - downX
                    val dy = event.y - downY
                    val dt = (event.eventTime - downTime).coerceAtLeast(1L)
                    val vx = abs(dx) / dt
                    val w = width.toFloat().coerceAtLeast(1f)
                    val swipeDistThreshold = min(w * 0.12f, ui.pxF(170f))

                    when {
                        abs(dx) > swipeDistThreshold || (abs(dx) > ui.pxF(64f) && vx > 0.45f) -> {
                            if (dx < 0f) stepBy(+1, slideDir = -1)
                            else stepBy(-1, slideDir = +1)
                        }
                        !draggingHoriz && abs(dx) <= touchSlop * 1.6f && abs(dy) <= touchSlop * 1.6f -> {
                            when {
                                event.x < w * 0.27f -> stepBy(-1, slideDir = +1)
                                event.x > w * 0.73f -> stepBy(+1, slideDir = -1)
                                else -> {
                                    playTapBounce(event.rawX, event.rawY)
                                    replayCurrentAudio()
                                }
                            }
                        }
                        else -> {
                            animate().translationX(0f).alpha(1f).setDuration(180).start()
                        }
                    }
                    draggingHoriz = false
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    draggingHoriz = false
                    animate().translationX(0f).alpha(1f).setDuration(180).start()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        private fun drawFrostedBackdrop(canvas: Canvas, w: Float, h: Float) {
            if (backdropBitmap != null && !backdropBitmap.isRecycled) {
                rect.set(0f, 0f, w, h)
                canvas.drawBitmap(backdropBitmap, null, rect, backdropPaint)
                frostPaint.color = NeumorphicCardView.withAlpha(palette.bg, if (palette.dark) 188 else 182)
                canvas.drawRect(rect, frostPaint)
            } else {
                canvas.drawColor(palette.bg)
            }
        }

        private fun drawFramedBitmapCard(
            canvas: Canvas,
            cardRect: RectF,
            rad: Float,
            bmp: Bitmap?,
            accentBorder: Int?,
            cropMode: Boolean
        ) {
            val lip = ui.pxF(8f)
            ClayDraw.drawClaySurface(
                canvas = canvas,
                bounds = cardRect,
                radius = rad,
                fillColor = palette.surface,
                palette = palette,
                ui = ui,
                lipDepth = lip,
                accentBorderColor = accentBorder,
                showSpecularPill = false
            )

            val inset = ui.pxF(12f)
            val inner = RectF(cardRect.left + inset, cardRect.top + inset, cardRect.right - inset, cardRect.bottom - lip - inset)
            if (bmp != null && !bmp.isRecycled) {
                canvas.save()
                clipPath.reset()
                clipPath.addRoundRect(inner, maxOf(ui.pxF(12f), rad - inset * 0.8f), maxOf(ui.pxF(12f), rad - inset * 0.8f), Path.Direction.CW)
                canvas.clipPath(clipPath)
                val s = if (cropMode) {
                    maxOf(inner.width() / bmp.width, inner.height() / bmp.height)
                } else {
                    min(inner.width() / bmp.width, inner.height() / bmp.height)
                }
                val dw = bmp.width * s
                val dh = bmp.height * s
                val dst = RectF(inner.centerX() - dw / 2f, inner.centerY() - dh / 2f, inner.centerX() + dw / 2f, inner.centerY() + dh / 2f)
                canvas.drawBitmap(bmp, null, dst, bmpPaint)
                canvas.restore()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val item = currentItem()
            val bmp = currentBitmap
            val previewScale = prefs.previewCardScalePct / 100f

            if (isJobSplitMode) {
                drawFrostedBackdrop(canvas, w, h)

                val padL = ui.arrowW + ui.pxF(28f)
                val padR = ui.arrowW + ui.pxF(32f)
                val padT = ui.pxF(24f)
                val padB = if (prefs.showFullscreenTitle) ui.pxF(104f) else ui.pxF(24f)
                val availW = (w - padL - padR).coerceAtLeast(ui.pxF(260f))
                val availH = (h - padT - padB).coerceAtLeast(ui.pxF(200f))
                val centerX = padL + availW / 2f
                val centerY = padT + availH / 2f

                val wideHeightRatio = 0.88f
                val overlapRatio = 0.18f
                val wideWidthFactor = wideHeightRatio * (16f / 9f)
                val totalFactor = 1f + wideWidthFactor - overlapRatio

                val baseSqSide = min(availW / totalFactor, availH * 0.94f)
                val maxSqSide = min((w - ui.pxF(32f)) / totalFactor, h * 0.96f)
                val sqSide = (baseSqSide * previewScale).coerceIn(min(w, h) * 0.28f, maxSqSide)
                val wideH = sqSide * wideHeightRatio
                val wideW = wideH * (16f / 9f)
                val overlap = sqSide * overlapRatio
                val totalW = sqSide + wideW - overlap

                val groupLeft = centerX - totalW / 2f
                val sqRect = RectF(groupLeft, centerY - sqSide / 2f, groupLeft + sqSide, centerY + sqSide / 2f)
                val wideLeft = sqRect.right - overlap
                val wideRect = RectF(wideLeft, centerY - wideH / 2f, wideLeft + wideW, centerY + wideH / 2f)

                drawFramedBitmapCard(
                    canvas = canvas,
                    cardRect = wideRect,
                    rad = ui.pxF(32f),
                    bmp = currentWideBitmap,
                    accentBorder = null,
                    cropMode = true
                )

                drawFramedBitmapCard(
                    canvas = canvas,
                    cardRect = sqRect,
                    rad = ui.pxF(34f),
                    bmp = bmp,
                    accentBorder = if (palette.dark) NeumorphicCardView.withAlpha(palette.focusRing, 145) else Color.WHITE,
                    cropMode = false
                )
            } else if (isWideMode && bmp != null && !bmp.isRecycled) {
                if (prefs.previewCardScalePct < 100) {
                    drawFrostedBackdrop(canvas, w, h)
                    val targetW = w * previewScale
                    val targetH = targetW * (9f / 16f)
                    val fitScale = min(1f, (h * 0.90f) / targetH)
                    val cw = targetW * fitScale
                    val ch = targetH * fitScale
                    val cy = h / 2f - (if (prefs.showFullscreenTitle) ui.pxF(18f) else 0f)
                    val cardRect = RectF(w / 2f - cw / 2f, cy - ch / 2f, w / 2f + cw / 2f, cy + ch / 2f)
                    drawFramedBitmapCard(
                        canvas = canvas,
                        cardRect = cardRect,
                        rad = ui.pxF(32f),
                        bmp = bmp,
                        accentBorder = null,
                        cropMode = true
                    )
                } else {
                    canvas.drawColor(Color.BLACK)
                    val zoom = (previewScale).coerceIn(1f, 1.25f)
                    val scale = maxOf(w / bmp.width, h / bmp.height) * zoom
                    val dw = bmp.width * scale
                    val dh = bmp.height * scale
                    rect.set((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f)
                    canvas.drawBitmap(bmp, null, rect, bmpPaint)
                }
            } else {
                drawFrostedBackdrop(canvas, w, h)

                val baseSide = min(w * 0.72f, h * 0.76f)
                val maxSide = min(w * 0.92f, h * 0.93f)
                val side = (baseSide * previewScale).coerceIn(min(w, h) * 0.36f, maxSide)
                val cx = w / 2f
                val cy = h / 2f - (if (prefs.showFullscreenTitle) ui.pxF(20f) else 0f)
                val cardRect = RectF(cx - side / 2f, cy - side / 2f, cx + side / 2f, cy + side / 2f)
                val rad = ui.pxF(38f)
                val lip = ui.pxF(9f)

                ClayDraw.drawClaySurface(
                    canvas = canvas,
                    bounds = cardRect,
                    radius = rad,
                    fillColor = palette.surface,
                    palette = palette,
                    ui = ui,
                    lipDepth = lip,
                    showSpecularPill = true
                )

                val inset = ui.pxF(18f)
                val inner = RectF(cardRect.left + inset, cardRect.top + inset, cardRect.right - inset, cardRect.bottom - lip - inset)
                when (item.domain) {
                    Domain.COLORS -> VectorItemCardView.drawColorFullscreen(canvas, inner, item)
                    Domain.SHAPES -> {
                        val singleCol = YadoTheme.SINGLE_SHAPE_COLORS[
                            prefs.shapesSingleColorIdx.coerceIn(0, YadoTheme.SINGLE_SHAPE_COLORS.lastIndex)
                        ].color
                        val col = if (prefs.shapesSingleColor) singleCol
                        else YadoTheme.SHAPE_PASTELS[order[pos] % YadoTheme.SHAPE_PASTELS.size]
                        VectorItemCardView.drawShapeVector(canvas, inner, item.shapeKind ?: "circle", col, palette)
                    }
                    Domain.NUMBERS, Domain.ALPHABET -> TextItemCardView.drawTextFullscreen(canvas, inner, item)
                    else -> if (bmp != null && !bmp.isRecycled) {
                        canvas.save()
                        clipPath.reset()
                        clipPath.addRoundRect(inner, rad - ui.pxF(10f), rad - ui.pxF(10f), Path.Direction.CW)
                        canvas.clipPath(clipPath)
                        val s = min(inner.width() / bmp.width, inner.height() / bmp.height)
                        val dw = bmp.width * s
                        val dh = bmp.height * s
                        val dst = RectF(inner.centerX() - dw / 2f, inner.centerY() - dh / 2f, inner.centerX() + dw / 2f, inner.centerY() + dh / 2f)
                        canvas.drawBitmap(bmp, null, dst, bmpPaint)
                        canvas.restore()
                    }
                }
            }

            if (prefs.showFullscreenTitle) {
                drawTitlePill(canvas, w, h, item.name)
            }
        }

        private fun drawTitlePill(canvas: Canvas, w: Float, h: Float, name: String) {
            val baseSizes = floatArrayOf(34f, 44f, 56f, 68f, 136f, 204f)
            val level = prefs.fullscreenTextSizeLevel.coerceIn(0, baseSizes.lastIndex)
            var sz = ui.pxF(baseSizes[level])
            val maxTextW = w - ui.pxF(if (level >= 4) 110f else 240f)
            textPaint.textSize = sz
            while (textPaint.measureText(name) > maxTextW && sz > ui.pxF(22f)) {
                sz -= 2f
                textPaint.textSize = sz
            }

            val tw = textPaint.measureText(name)
            val padH = (sz * 0.55f).coerceIn(ui.pxF(34f), ui.pxF(76f))
            val padV = (sz * 0.18f).coerceIn(ui.pxF(14f), ui.pxF(26f))
            val fm = textPaint.fontMetrics
            val textH = fm.descent - fm.ascent
            val pillW = (tw + padH * 2f).coerceAtMost(w - ui.pxF(24f))
            val pillH = textH + padV * 2f
            val bottomMargin = ui.safeY.toFloat() + ui.pxF(10f)
            val pillBottom = h - bottomMargin
            val pillTop = (pillBottom - pillH).coerceAtLeast(ui.safeY.toFloat())
            val pillRect = RectF(w / 2f - pillW / 2f, pillTop, w / 2f + pillW / 2f, pillBottom)

            val bgCol = YadoTheme.BG_COLOR_PRESETS[
                prefs.fullscreenBgColorIdx.coerceIn(0, YadoTheme.BG_COLOR_PRESETS.lastIndex)
            ].color
            if (Color.alpha(bgCol) > 0) {
                val cornerR = min(pillRect.height() / 2f, ui.pxF(72f))
                ClayDraw.drawClaySurface(
                    canvas = canvas,
                    bounds = pillRect,
                    radius = cornerR,
                    fillColor = bgCol,
                    palette = palette,
                    ui = ui,
                    lipDepth = ui.pxF(5f),
                    showSpecularPill = false
                )
            }

            val txtCol = YadoTheme.TEXT_COLOR_PRESETS[
                prefs.fullscreenTextColorIdx.coerceIn(0, YadoTheme.TEXT_COLOR_PRESETS.lastIndex)
            ].color
            textPaint.color = txtCol
            val baseline = (pillRect.centerY() - ui.pxF(2f)) - (fm.ascent + fm.descent) / 2f
            canvas.drawText(name, w / 2f, baseline, textPaint)
        }
    }
}

private class ArrowEdgeButton(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val icon: String,
    private val onPress: () -> Unit
) : View(context) {

    private var hovered = false
    private var pressedFrac = 0f
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.fa
        textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    init {
        isFocusable = true
        isFocusableInTouchMode = false
        isClickable = true
        setOnClickListener {
            animate().cancel()
            scaleX = 1.07f
            scaleY = 0.90f
            animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(210)
                .setInterpolator(OvershootInterpolator(2.2f))
                .start()
            onPress()
        }
        setOnHoverListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_HOVER_ENTER -> { hovered = true; invalidate(); true }
                MotionEvent.ACTION_HOVER_EXIT -> { hovered = false; invalidate(); true }
                else -> false
            }
        }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        invalidate()
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { pressedFrac = 1f; invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { pressedFrac = 0f; invalidate() }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val pad = ui.pxF(5f)
        rect.set(pad, pad, width - pad, height - pad)
        val active = isFocused || hovered
        val rad = ui.pxF(28f)
        val fill = NeumorphicCardView.withAlpha(
            if (active) YadoTheme.PASTEL_BLUE else palette.surface,
            if (active) 248 else 215
        )
        val lip = ui.pxF(5f)
        ClayDraw.drawClaySurface(
            canvas = canvas,
            bounds = rect,
            radius = rad,
            fillColor = fill,
            palette = palette,
            ui = ui,
            lipDepth = lip,
            pressedFraction = pressedFrac,
            showSpecularPill = false
        )
        if (active) {
            ClayDraw.drawClayFocusHalo(canvas, rect, rad, palette.focusRing, 1f, ui)
        }

        iconPaint.color = if (active) YadoTheme.BRAND_NAVY else palette.textPrimary
        iconPaint.textSize = min(width, height) * 0.42f
        val fm = iconPaint.fontMetrics
        val shiftY = (lip * 0.65f) * pressedFrac - lip * 0.45f
        canvas.drawText(icon, rect.centerX(), rect.centerY() + shiftY - (fm.ascent + fm.descent) / 2f, iconPaint)
    }
}
