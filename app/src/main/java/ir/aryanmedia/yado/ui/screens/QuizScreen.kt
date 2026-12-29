package ir.aryanmedia.yado.ui.screens

import android.content.Context
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import ir.aryanmedia.yado.audio.AudioEngine
import ir.aryanmedia.yado.model.*
import ir.aryanmedia.yado.ui.*
import java.util.Collections
import java.util.Random
import kotlin.math.ceil
import kotlin.math.min

/**
 * Interactive Quiz Play Screen:
 * - Supports 2..6 choices (default 2) arranged symmetrically in 1 or 2 rows.
 * - Supports 3 quiz modes:
 *   1) SOUND_TO_IMAGE: speaks item name + random general question phrase
 *   2) TEXT_TO_IMAGE: speaks ONLY general question phrase (never item name!) and shows item name at bottom
 *   3) JOB_TOOLS: shows 16:9 job tools image at bottom + speaks random job question phrase; child picks matching 1:1 person!
 * - Wrong answer: wrong_buzz SFX + random wrong encouragement voice + gentle shake & fade; child tries again.
 * - Correct answer: correct_chime SFX + random praise voice + pop/glow -> auto-advance.
 * - Completion: fanfare SFX + confetti (~2.2s) -> auto-return to category selection.
 */
class QuizPlayView(
    context: Context,
    private val ui: UiScale,
    private var palette: YadoTheme.Palette,
    private val catalog: Catalog,
    private val cache: AssetCache,
    private val prefs: Prefs,
    private val audio: AudioEngine,
    private val group: CategoryGroup,
    private val mode: QuizMode,
    private val confetti: ConfettiOverlayView,
    private val onFinished: () -> Unit,
    private val onRequestUnmute: (needNarrator: Boolean) -> Unit = {},
    private val introVoiceClip: String? = null
) : FrameLayout(context) {

    private var introPending = !introVoiceClip.isNullOrEmpty()

    private val handler = Handler(Looper.getMainLooper())
    private val rng = Random()
    private val questions: List<ContentItem>
    private val pool: List<ContentItem>
    private var qIndex = 0
    private var lockedInput = false
    private var pendingAdvance = false
    private var advanceDone = false
    private var advanceRunnable: Runnable? = null
    private var questionToken = 0
    private var timerToken = 0

    private val rootLayout: LinearLayout
    private val headerLabel: TextView
    private val soundWarningBanner: LinearLayout
    private val unmuteBtn: NeumorphicCardView
    private val soundWarningCard: NeumorphicCardView
    private val soundWarningText: TextView
    private val choicesContainer: LinearLayout
    private val bottomPromptBox: FrameLayout
    private val choiceViews = ArrayList<NeumorphicCardView>()

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        clipChildren = false
        clipToPadding = false
        val isAnimalSound = mode == QuizMode.ANIMAL_SOUND
        val activeItems = prefs.activeItemsFor(group)
        val filteredQuestions = when (mode) {
            QuizMode.ANIMAL_SOUND -> activeItems.filter { !it.animalSoundAsset.isNullOrEmpty() }
            QuizMode.SOUND_TO_IMAGE -> activeItems.filter { it.voiceClip.isNotEmpty() }
            else -> activeItems
        }
        questions = filteredQuestions.ifEmpty { activeItems }.toMutableList().apply { Collections.shuffle(this, rng) }
        pool = catalog.quizPoolFor(group, prefs, forAnimalSound = isAnimalSound).ifEmpty { questions }

        rootLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setGravity(Gravity.CENTER_HORIZONTAL)
            setPadding(ui.px(18f), ui.px(10f), ui.px(18f), ui.px(12f))
        }
        val root = rootLayout

        headerLabel = TextView(context).apply {
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(36f))
            setTextColor(palette.textSecondary)
            gravity = Gravity.CENTER
            setOnClickListener {
                if (!lockedInput && questions.isNotEmpty()) {
                    SparkleBus.emitViewCenter(this)
                    speakPrompt(questions[qIndex])
                }
            }
        }
        root.addView(headerLabel, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(8f)
        })

        // Warning banner shown when an audio-dependent quiz starts or runs while muted/narrator-off
        val bannerHolder = FrameLayout(context)
        soundWarningCard = NeumorphicCardView(context, ui, palette).apply {
            isFocusable = false
            isClickable = false
            cardRadius = ui.pxF(24f)
            fillColor = YadoTheme.PASTEL_CORAL
        }
        val bannerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            setGravity(Gravity.CENTER)
            setPadding(ui.px(22f), ui.px(10f), ui.px(22f), ui.px(10f))
        }
        soundWarningText = TextView(context).apply {
            text = "برای این بازی صدا را روشن کنید"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(34f))
            setTextColor(YadoTheme.BRAND_NAVY)
            gravity = Gravity.CENTER
        }
        unmuteBtn = NeumorphicCardView(context, ui, palette).apply {
            isFocusable = true
            isClickable = true
            cardRadius = ui.pxF(20f)
            fillColor = YadoTheme.PASTEL_YELLOW
            setOnClickListener {
                playPressBounce()
                onRequestUnmute(mode == QuizMode.SOUND_TO_IMAGE)
                updateSoundWarningBanner()
                if (!lockedInput && questions.isNotEmpty()) {
                    speakPrompt(questions[qIndex])
                }
            }
        }
        val unmuteBtnTv = TextView(context).apply {
            text = "روشن کردن صدا"
            typeface = Fonts.koodak
            setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(30f))
            setTextColor(YadoTheme.BRAND_NAVY)
            gravity = Gravity.CENTER
            maxLines = 1
        }
        val unmuteHolder = FrameLayout(context)
        unmuteHolder.addView(unmuteBtn, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        unmuteHolder.addView(unmuteBtnTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        bannerRow.addView(soundWarningText, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginEnd = ui.px(18f)
        })
        bannerRow.addView(unmuteHolder, LinearLayout.LayoutParams(ui.px(250f), ui.px(64f)))
        bannerHolder.addView(soundWarningCard, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        bannerHolder.addView(bannerRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        soundWarningBanner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setGravity(Gravity.CENTER_HORIZONTAL)
            visibility = GONE
            addView(bannerHolder, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        root.addView(soundWarningBanner, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ui.px(10f)
        })

        choicesContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            setGravity(Gravity.CENTER)
        }
        root.addView(choicesContainer, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        bottomPromptBox = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            visibility = if (mode == QuizMode.SOUND_TO_IMAGE) GONE else VISIBLE
        }
        val promptH = when (mode) {
            QuizMode.JOB_TOOLS, QuizMode.SPORTS_TOOLS -> ui.px(320f)
            QuizMode.TEXT_TO_IMAGE, QuizMode.ANIMAL_SOUND -> ui.px(100f)
            else -> 0
        }
        if (promptH > 0) {
            root.addView(bottomPromptBox, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, promptH).apply {
                topMargin = ui.px(12f)
            })
        }

        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        showQuestion()
    }

    private fun needsSoundPrompt(): Boolean = when (mode) {
        QuizMode.ANIMAL_SOUND -> prefs.muted
        QuizMode.SOUND_TO_IMAGE -> prefs.muted || !prefs.narratorEnabled
        else -> false
    }

    private fun updateSoundWarningBanner() {
        val show = needsSoundPrompt()
        soundWarningBanner.visibility = if (show) VISIBLE else GONE
        if (show) {
            soundWarningText.text = if (mode == QuizMode.SOUND_TO_IMAGE && !prefs.muted && !prefs.narratorEnabled) {
                "برای این بازی صدای گوینده را روشن کنید"
            } else {
                "برای این بازی صدا را روشن کنید"
            }
        }
    }

    fun applyPalette(p: YadoTheme.Palette) {
        palette = p
        headerLabel.setTextColor(p.textSecondary)
        soundWarningCard.applyPalette(p)
        unmuteBtn.applyPalette(p)
        choiceViews.forEach { it.applyPalette(p) }
    }

    private data class QuizMetrics(
        val cols: Int,
        val rows: Int,
        val gap: Int,
        val choiceW: Int,
        val choiceH: Int,
        val toolW: Int,
        val toolH: Int,
        val isAnimalLayered: Boolean
    )

    private fun computeQuizMetrics(optionCount: Int): QuizMetrics {
        val count = optionCount.coerceAtLeast(1)
        val cols = when {
            count <= 3 -> count
            count == 4 -> 2
            else -> 3
        }
        val rows = ceil(count.toDouble() / cols).toInt()
        val gap = ui.px(if (count <= 2) 28f else if (count <= 4) 22f else 16f)
        val availW = (ui.widthPx - ui.sidebarReservedW - ui.mobileRightReserve - ui.px(44f)).coerceAtLeast(ui.px(240f))
        val headerReserve = ui.px(56f)
        val bannerReserve = if (needsSoundPrompt()) ui.px(88f) else 0
        val bodyH = (ui.heightPx - ui.safeY * 2 - ui.px(24f) - headerReserve - bannerReserve).coerceAtLeast(ui.px(260f))

        if (group.domain == Domain.ANIMALS && mode != QuizMode.JOB_TOOLS && mode != QuizMode.SPORTS_TOOLS) {
            val promptReserve = if (mode == QuizMode.SOUND_TO_IMAGE) 0 else ui.px(112f)
            val availH = (bodyH - promptReserve).coerceAtLeast(ui.px(180f))
            val maxW = (availW - gap * (cols - 1)) / cols
            val maxH = (availH - gap * (rows - 1)) / rows
            val pad = ui.pxF(AnimalLayeredCardView.CHROME_PAD_REF)
            val ratio = AnimalLayeredCardView.LAYERED_HEIGHT_RATIO
            val wideW = min(
                (maxW - 2f * pad).coerceAtLeast(1f),
                (maxH - 2f * pad).coerceAtLeast(1f) / ratio
            ) * 0.95f
            val cardW = (wideW + 2f * pad).toInt().coerceAtLeast(ui.px(160f))
            val cardH = (wideW * ratio + 2f * pad).toInt().coerceAtLeast(ui.px(136f))
            val promptH = if (mode == QuizMode.SOUND_TO_IMAGE) 0 else ui.px(100f)
            return QuizMetrics(cols, rows, gap, cardW, cardH, 0, promptH, isAnimalLayered = true)
        }

        return when (mode) {
            QuizMode.JOB_TOOLS, QuizMode.SPORTS_TOOLS -> {
                val midGap = ui.px(14f)
                val choicesBudgetH = ((bodyH - midGap) * if (rows == 1) 0.56f else 0.61f).toInt()
                val maxChoiceW = (availW - gap * (cols - 1)) / cols
                val maxChoiceH = (choicesBudgetH - gap * (rows - 1)) / rows
                val side = (min(maxChoiceW, maxChoiceH) * 0.96f).toInt().coerceAtLeast(ui.px(120f))
                val actualChoicesH = rows * side + (rows - 1) * gap
                val remainH = (bodyH - midGap - actualChoicesH).coerceAtLeast(ui.px(180f))
                var toolH = (remainH * 0.95f).toInt().coerceAtMost(ui.px(470f))
                var toolW = (toolH * 16f / 9f).toInt()
                val maxToolW = (availW - ui.px(16f)).coerceAtLeast(ui.px(240f))
                if (toolW > maxToolW) {
                    toolW = maxToolW
                    toolH = (toolW * 9f / 16f).toInt()
                }
                QuizMetrics(cols, rows, gap, side, side, toolW, toolH, isAnimalLayered = false)
            }
            QuizMode.TEXT_TO_IMAGE, QuizMode.ANIMAL_SOUND -> {
                val promptReserve = ui.px(112f)
                val availH = (bodyH - promptReserve).coerceAtLeast(ui.px(180f))
                val maxW = (availW - gap * (cols - 1)) / cols
                val maxH = (availH - gap * (rows - 1)) / rows
                val side = (min(maxW, maxH) * 0.96f).toInt().coerceAtLeast(ui.px(120f))
                QuizMetrics(cols, rows, gap, side, side, 0, ui.px(100f), isAnimalLayered = false)
            }
            QuizMode.SOUND_TO_IMAGE -> {
                val maxW = (availW - gap * (cols - 1)) / cols
                val maxH = (bodyH - gap * (rows - 1)) / rows
                val side = (min(maxW, maxH) * 0.96f).toInt().coerceAtLeast(ui.px(120f))
                QuizMetrics(cols, rows, gap, side, side, 0, 0, isAnimalLayered = false)
            }
        }
    }

    private fun showQuestion() {
        questionToken++
        timerToken++
        val qToken = questionToken
        lockedInput = false
        pendingAdvance = false
        advanceDone = false
        advanceRunnable = null
        handler.removeCallbacksAndMessages(null)

        val target = questions[qIndex]
        headerLabel.text = "${group.title}   •   سوال ${toPersianDigits(qIndex + 1)} از ${toPersianDigits(questions.size)}"
        updateSoundWarningBanner()

        val choiceCount = prefs.quizChoiceCount.coerceIn(1, min(6, pool.size))
        val options = pickDistinctOptions(target, choiceCount)
        val metrics = computeQuizMetrics(options.size)

        renderChoices(options, target, qToken, metrics)
        renderBottomPrompt(target, qToken, metrics)
        if (needsSoundPrompt()) {
            unmuteBtn.post { unmuteBtn.requestFocus() }
        } else {
            speakPrompt(target)
        }
    }

    private fun scheduleAdvance(advToken: Int, delayMs: Long) {
        if (advToken != timerToken || advanceDone) return
        advanceRunnable?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            if (advToken != timerToken || advanceDone) return@Runnable
            advanceDone = true
            pendingAdvance = false
            advanceRunnable = null
            if (qIndex + 1 < questions.size) {
                qIndex++
                showQuestion()
            } else {
                finishQuiz(advToken)
            }
        }
        advanceRunnable = r
        handler.postDelayed(r, delayMs)
    }

    fun onMutedChanged(muted: Boolean) {
        updateSoundWarningBanner()
        if (muted && pendingAdvance && !advanceDone) {
            scheduleAdvance(timerToken, 350L)
        } else if (!muted && !lockedInput && !needsSoundPrompt() && questions.isNotEmpty()) {
            speakPrompt(questions[qIndex])
        }
    }

    private fun pickDistinctOptions(target: ContentItem, count: Int): List<ContentItem> {
        val candidates = pool.filter { it.id != target.id }.toMutableList()
        Collections.shuffle(candidates, rng)
        val chosen = ArrayList<ContentItem>(count)
        chosen.add(target)

        // Avoid near-identical color families (e.g., قرمز vs عنابی vs آجری) when distinct colors exist
        if (group.domain == Domain.COLORS) {
            val usedFamilies = HashSet<String>()
            usedFamilies.add(normalizeColorFamily(target.colorFamily))
            for (c in candidates) {
                if (chosen.size >= count) break
                val fam = normalizeColorFamily(c.colorFamily)
                if (fam !in usedFamilies) {
                    chosen.add(c)
                    usedFamilies.add(fam)
                }
            }
        }
        for (c in candidates) {
            if (chosen.size >= count) break
            if (chosen.none { it.id == c.id }) chosen.add(c)
        }
        Collections.shuffle(chosen, rng)
        return chosen
    }

    private fun normalizeColorFamily(fam: String?): String = when (fam) {
        "red", "red_dark", "red_brick" -> "reds"
        "blue", "blue_dark", "indigo" -> "blues"
        "green", "green_dark", "jade" -> "greens"
        "purple", "purple_deep", "eggplant" -> "purples"
        else -> fam ?: "other"
    }

    private fun renderChoices(options: List<ContentItem>, target: ContentItem, qToken: Int, metrics: QuizMetrics) {
        choicesContainer.removeAllViews()
        choiceViews.clear()

        val cols = metrics.cols
        val rows = metrics.rows
        val gap = metrics.gap
        val choiceW = metrics.choiceW
        val choiceH = metrics.choiceH
        val useHighRes = choiceW > ui.px(400f)
        val approxSqPx = choiceW * AnimalLayeredCardView.SQ_SIZE_RATIO
        val useHighResSq = approxSqPx > 380f

        val singleShapeColor = YadoTheme.SINGLE_SHAPE_COLORS[
            prefs.shapesSingleColorIdx.coerceIn(0, YadoTheme.SINGLE_SHAPE_COLORS.lastIndex)
        ].color

        var idx = 0
        for (r in 0 until rows) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
                setGravity(Gravity.CENTER)
                layoutDirection = LAYOUT_DIRECTION_RTL
            }
            val inRow = min(cols, options.size - idx)
            for (c in 0 until inRow) {
                val opt = options[idx]
                val wideAsset = opt.wideAsset
                val sqAsset = if (metrics.isAnimalLayered) {
                    if (useHighResSq) (opt.imageAsset ?: opt.thumbAsset) else (opt.thumbAsset ?: opt.imageAsset)
                } else {
                    if (useHighRes) (opt.imageAsset ?: opt.thumbAsset) else (opt.thumbAsset ?: opt.imageAsset)
                }
                val card: NeumorphicCardView = when {
                    opt.domain == Domain.COLORS || opt.domain == Domain.SHAPES -> {
                        val col = if (prefs.shapesSingleColor) singleShapeColor
                        else YadoTheme.SHAPE_PASTELS[(idx + qIndex) % YadoTheme.SHAPE_PASTELS.size]
                        VectorItemCardView(context, ui, palette, opt, col, showLabel = false)
                    }
                    opt.domain == Domain.NUMBERS || opt.domain == Domain.ALPHABET -> {
                        TextItemCardView(context, ui, palette, opt, showLabel = false)
                    }
                    metrics.isAnimalLayered && wideAsset != null && sqAsset != null -> {
                        AnimalLayeredCardView(
                            context,
                            ui,
                            palette,
                            loadWideBitmap = { done -> cache.loadAsync(wideAsset, preferOpaque = true, onReady = done) },
                            loadSquareBitmap = { done -> cache.loadAsync(sqAsset, preferOpaque = true, onReady = done) }
                        )
                    }
                    else -> {
                        ImageCardView(context, ui, palette) { done ->
                            if (sqAsset != null) cache.loadAsync(sqAsset, preferOpaque = true, onReady = done)
                            else done(null)
                        }.apply {
                            titleText = opt.name
                            showBottomLabel = false
                        }
                    }
                }
                var triedWrong = false
                card.setOnClickListener {
                    if (lockedInput || qToken != questionToken || triedWrong) return@setOnClickListener
                    if (opt.id == target.id) {
                        lockedInput = true
                        pendingAdvance = true
                        advanceDone = false
                        val advToken = timerToken
                        card.selectedState = true
                        if (mode == QuizMode.SOUND_TO_IMAGE) {
                            when (card) {
                                is AnimalLayeredCardView -> card.revealedLabel = opt.name
                                is ImageCardView -> {
                                    card.emphasizeBottomLabel = true
                                    card.showBottomLabel = true
                                }
                                is VectorItemCardView -> {
                                    card.emphasizeLabel = true
                                    card.showLabel = true
                                }
                                is TextItemCardView -> {
                                    if (opt.displayText == null || opt.name != opt.displayText) {
                                        card.emphasizeLabel = true
                                        card.showLabel = true
                                    }
                                }
                            }
                        }
                        card.playCorrectPop()
                        audio.playSfx(catalog.correctSfx)
                        val praise = catalog.correctClips[rng.nextInt(catalog.correctClips.size)]
                        val sayNameFirst = mode == QuizMode.TEXT_TO_IMAGE ||
                            mode == QuizMode.ANIMAL_SOUND ||
                            mode == QuizMode.JOB_TOOLS ||
                            mode == QuizMode.SPORTS_TOOLS
                        val feedbackClips = if (sayNameFirst && target.voiceClip.isNotEmpty()) {
                            listOf(target.voiceClip, praise)
                        } else {
                            listOf(praise)
                        }
                        // Safety backup timer guarantees advance even if voice callback is cancelled or fails
                        val backupMs = if (feedbackClips.size > 1) 7200L else 4800L
                        val postDelayMs = if (mode == QuizMode.SOUND_TO_IMAGE) 900L else 400L
                        scheduleAdvance(advToken, backupMs)
                        audio.playSequence(feedbackClips, gapMs = 220L) {
                            if (advToken != timerToken || advanceDone) return@playSequence
                            scheduleAdvance(advToken, postDelayMs)
                        }
                    } else {
                        triedWrong = true
                        card.playWrongShake()
                        audio.playSfx(catalog.wrongSfx)
                        val wrong = catalog.wrongClips[rng.nextInt(catalog.wrongClips.size)]
                        audio.playVoice(wrong)
                    }
                }
                card.alpha = 0f
                card.scaleX = 0.88f
                card.scaleY = 0.88f
                card.animate().alpha(1f).scaleX(1f).scaleY(1f)
                    .setStartDelay(idx * 40L)
                    .setDuration(220)
                    .start()

                choiceViews.add(card)
                val lp = LinearLayout.LayoutParams(choiceW, choiceH)
                if (c < inRow - 1) lp.marginEnd = gap
                row.addView(card, lp)
                idx++
            }
            val rlp = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            if (r < rows - 1) rlp.bottomMargin = gap
            choicesContainer.addView(row, rlp)
        }

        choiceViews.firstOrNull()?.post { choiceViews.firstOrNull()?.requestFocus() }
    }

    private fun renderBottomPrompt(target: ContentItem, qToken: Int, metrics: QuizMetrics) {
        bottomPromptBox.removeAllViews()
        if (metrics.toolH > 0) {
            (bottomPromptBox.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                if (lp.height != metrics.toolH) {
                    lp.height = metrics.toolH
                    bottomPromptBox.layoutParams = lp
                }
            }
        }
        when (mode) {
            QuizMode.TEXT_TO_IMAGE -> {
                val pill = NeumorphicCardView(context, ui, palette).apply {
                    isFocusable = true
                    isClickable = true
                    cardRadius = ui.pxF(28f)
                    setOnClickListener {
                        if (lockedInput || qToken != questionToken) return@setOnClickListener
                        playPressBounce()
                        val q = catalog.generalQuestions[rng.nextInt(catalog.generalQuestions.size)]
                        audio.playVoice(q)
                    }
                }
                val txt = TextView(context).apply {
                    text = target.name
                    typeface = Fonts.koodak
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(58f))
                    setTextColor(palette.textPrimary)
                    gravity = Gravity.CENTER
                    maxLines = 1
                }
                val holder = FrameLayout(context)
                holder.addView(pill, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                holder.addView(txt, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
                bottomPromptBox.addView(holder, LayoutParams(ui.px(520f), ui.px(92f), Gravity.CENTER))
            }
            QuizMode.JOB_TOOLS, QuizMode.SPORTS_TOOLS -> {
                val wideAsset = target.wideAsset
                val toolCard = ImageCardView(context, ui, palette) { done ->
                    if (wideAsset != null) cache.loadAsync(wideAsset, preferOpaque = true, onReady = done)
                    else done(null)
                }.apply {
                    isFocusable = true
                    fullImageAspect = true
                    cardRadius = ui.pxF(28f)
                    setOnClickListener {
                        if (lockedInput || qToken != questionToken) return@setOnClickListener
                        playPressBounce()
                        val pool = if (mode == QuizMode.SPORTS_TOOLS && catalog.sportsQuestions.isNotEmpty()) {
                            catalog.sportsQuestions
                        } else {
                            catalog.jobQuestions
                        }
                        val q = pool[rng.nextInt(pool.size)]
                        audio.playVoice(q)
                    }
                }
                bottomPromptBox.addView(toolCard, LayoutParams(metrics.toolW, metrics.toolH, Gravity.CENTER))
            }
            QuizMode.ANIMAL_SOUND -> {
                val pill = NeumorphicCardView(context, ui, palette).apply {
                    isFocusable = true
                    isClickable = true
                    cardRadius = ui.pxF(30f)
                    fillColor = YadoTheme.PASTEL_YELLOW
                    setOnClickListener {
                        if (lockedInput || qToken != questionToken) return@setOnClickListener
                        playPressBounce()
                        audio.playClip(target.animalSoundAsset)
                    }
                }
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutDirection = LAYOUT_DIRECTION_RTL
                    setGravity(Gravity.CENTER)
                }
                val iconTv = TextView(context).apply {
                    text = FaIcons.VOLUME_UP
                    typeface = Fonts.fa
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(42f))
                    setTextColor(YadoTheme.BRAND_NAVY)
                    setPadding(ui.px(12f), 0, ui.px(12f), 0)
                }
                val txt = TextView(context).apply {
                    text = "صدای کدوم حیوانه؟  (پخش دوباره)"
                    typeface = Fonts.koodak
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.textPx(38f))
                    setTextColor(YadoTheme.BRAND_NAVY)
                    gravity = Gravity.CENTER
                    maxLines = 1
                }
                row.addView(iconTv)
                row.addView(txt)
                val holder = FrameLayout(context)
                holder.addView(pill, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
                holder.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
                bottomPromptBox.addView(holder, LayoutParams(ui.px(660f), ui.px(92f), Gravity.CENTER))
            }
            else -> {}
        }
    }

    private fun speakPrompt(target: ContentItem) {
        val intro = if (introPending && !introVoiceClip.isNullOrEmpty() && prefs.narratorEnabled) {
            introPending = false
            introVoiceClip
        } else {
            introPending = false
            null
        }
        when (mode) {
            QuizMode.SOUND_TO_IMAGE -> {
                val q = catalog.generalQuestions[rng.nextInt(catalog.generalQuestions.size)]
                val seq = listOfNotNull(intro, target.voiceClip, q)
                audio.playSequence(seq, gapMs = if (intro != null) 220L else 150L)
            }
            QuizMode.TEXT_TO_IMAGE -> {
                val q = catalog.generalQuestions[rng.nextInt(catalog.generalQuestions.size)]
                if (intro != null) audio.playSequence(listOf(intro, q), gapMs = 240L)
                else audio.playVoice(q)
            }
            QuizMode.JOB_TOOLS, QuizMode.SPORTS_TOOLS -> {
                val pool = if (mode == QuizMode.SPORTS_TOOLS && catalog.sportsQuestions.isNotEmpty()) {
                    catalog.sportsQuestions
                } else {
                    catalog.jobQuestions
                }
                val q = pool[rng.nextInt(pool.size)]
                if (intro != null) audio.playSequence(listOf(intro, q), gapMs = 240L)
                else audio.playVoice(q)
            }
            QuizMode.ANIMAL_SOUND -> {
                if (intro != null && !target.animalSoundAsset.isNullOrEmpty()) {
                    audio.playClipSequence(listOf(intro, target.animalSoundAsset), gapMs = 240L)
                } else {
                    audio.playClip(target.animalSoundAsset)
                }
            }
        }
    }

    private var isFinishingQuiz = false

    private fun finishQuiz(advToken: Int) {
        isFinishingQuiz = true
        audio.stopVoice()
        audio.playSfx(catalog.fanfareSfx)
        confetti.startCelebration()
        val congrats = catalog.pickQuizComplete(rng)
        if (!congrats.isNullOrEmpty() && prefs.narratorEnabled) {
            handler.postDelayed({
                if (advToken == timerToken && isFinishingQuiz) {
                    audio.playVoice(congrats) {
                        if (advToken == timerToken) {
                            handler.postDelayed({
                                if (advToken == timerToken) {
                                    isFinishingQuiz = false
                                    confetti.stopCelebration()
                                    onFinished()
                                }
                            }, 550L)
                        }
                    }
                }
            }, 350L)
            // Safety backup timer in case narration callback never fires
            handler.postDelayed({
                if (advToken == timerToken && isFinishingQuiz) {
                    isFinishingQuiz = false
                    confetti.stopCelebration()
                    onFinished()
                }
            }, 5600L)
        } else {
            handler.postDelayed({
                if (advToken == timerToken) {
                    isFinishingQuiz = false
                    confetti.stopCelebration()
                    onFinished()
                }
            }, 2300L)
        }
    }

    fun onHostStop() {
        timerToken++
        advanceRunnable = null
        handler.removeCallbacksAndMessages(null)
        confetti.stopCelebration()
    }

    fun onHostStart() {
        when {
            isFinishingQuiz -> {
                isFinishingQuiz = false
                onFinished()
            }
            pendingAdvance && !advanceDone -> {
                advanceDone = true
                pendingAdvance = false
                if (qIndex + 1 < questions.size) {
                    qIndex++
                    showQuestion()
                } else {
                    finishQuiz(++timerToken)
                }
            }
            questions.isNotEmpty() -> {
                updateSoundWarningBanner()
                if (needsSoundPrompt()) {
                    unmuteBtn.post { unmuteBtn.requestFocus() }
                } else {
                    speakPrompt(questions[qIndex])
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        questionToken++
        timerToken++
        advanceRunnable = null
        handler.removeCallbacksAndMessages(null)
        confetti.stopCelebration()
    }

    companion object {
        fun toPersianDigits(n: Int): String {
            val digits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
            return n.toString().map { if (it in '0'..'9') digits[it - '0'] else it }.joinToString("")
        }
    }
}
