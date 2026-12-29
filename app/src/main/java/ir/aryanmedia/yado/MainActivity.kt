package ir.aryanmedia.yado

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import ir.aryanmedia.yado.model.*
import ir.aryanmedia.yado.ui.*
import ir.aryanmedia.yado.ui.screens.*

class MainActivity : Activity() {

    private sealed class Route {
        object MainMenu : Route()
        object AnimalsMenu : Route()
        object PlantsMenu : Route()
        object FruitsMenu : Route()
        object VegMenu : Route()
        object FoodsMenu : Route()
        object VehiclesMenu : Route()
        object ClothesMenu : Route()
        object JobsMenu : Route()
        object SportsMenu : Route()
        object ShapesColorsMenu : Route()
        object ColorsMenu : Route()
        object ShapesMenu : Route()
        object NumbersMenu : Route()
        object AlphabetMenu : Route()
        data class ItemGrid(val group: CategoryGroup) : Route()
        data class Fullscreen(
            val group: CategoryGroup,
            val startIndex: Int,
            val isSlideshow: Boolean,
            val backdrop: Bitmap?,
            val seeAndHearFirst: Boolean,
            val itemsOverride: List<ContentItem>? = null,
            val randomOverride: Boolean? = null
        ) : Route()

        object GroupSlideshowPicker : Route()
        object QuizMainMenu : Route()
        object QuizAnimalsMenu : Route()
        object QuizPlantsMenu : Route()
        object QuizFruitsMenu : Route()
        object QuizVegMenu : Route()
        object QuizFoodsMenu : Route()
        object QuizVehiclesMenu : Route()
        object QuizClothesMenu : Route()
        object QuizJobsMenu : Route()
        object QuizSportsMenu : Route()
        object QuizShapesColorsMenu : Route()
        object QuizColorsMenu : Route()
        object QuizShapesMenu : Route()
        object QuizNumbersMenu : Route()
        object QuizAlphabetMenu : Route()
        data class QuizModePicker(val group: CategoryGroup) : Route()
        data class QuizPlay(val group: CategoryGroup, val mode: QuizMode, val introVoiceClip: String? = null) : Route()
        object Settings : Route()
        object CategoryFilterList : Route()
        data class CategoryCardPicker(val group: CategoryGroup) : Route()
        object Help : Route()
        object Onboarding : Route()
        data class Paywall(val blockedGroupTitle: String? = null, val bypassParentGate: Boolean = false) : Route()
        object ScreenTimeBreak : Route()
        object AboutPrivacy : Route()
    }

    private lateinit var app: YadoApp
    private lateinit var ui: UiScale
    private lateinit var palette: YadoTheme.Palette

    private lateinit var rootFrame: FrameLayout
    private lateinit var shellRow: LinearLayout
    private lateinit var sidebar: SidebarView
    private lateinit var scrollRail: ScrollRailView
    private lateinit var contentHost: FrameLayout
    private lateinit var confetti: ConfettiOverlayView
    private lateinit var sparkleOverlay: SparkleOverlayView
    private var mobileBackBtn: MobileBackButton? = null
    private var splashView: SplashView? = null

    private val handler = Handler(Looper.getMainLooper())
    private val backStack = ArrayList<Route>()
    private var currentRoute: Route = Route.MainMenu
    private var currentScreenView: View? = null
    private var seenSeeAndHearInCurrentGrid = false
    private var lastBackPressMs = 0L
    private var exiting = false
    private var hasStoppedOnce = false
    private var splashRunnable: Runnable? = null
    private lateinit var screenTimeTracker: ScreenTimeTracker
    private var screenTimeWarningShown = false
    private val screenTimeCheckRunnable = object : Runnable {
        override fun run() {
            if (!exiting && !isFinishing && ::screenTimeTracker.isInitialized) {
                val now = System.currentTimeMillis()
                val exempt = currentRoute is Route.ScreenTimeBreak ||
                    currentRoute is Route.Onboarding ||
                    currentRoute is Route.Settings ||
                    currentRoute is Route.Paywall ||
                    currentRoute is Route.AboutPrivacy
                if (!exempt && screenTimeTracker.isExpired(now)) {
                    screenTimeWarningShown = false
                    app.audio.stopVoice()
                    app.audio.playVoice(app.catalog.pickGoodbye())
                    navigateTo(Route.ScreenTimeBreak, pushToStack = false, playTransitionSfx = false)
                } else if (!exempt && !screenTimeWarningShown && screenTimeTracker.isNearExpiry(now)) {
                    screenTimeWarningShown = true
                    Toast.makeText(
                        this@MainActivity,
                        "یک دقیقه تا زمان استراحت یادو ۲ باقی مانده است.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            if (!exiting && !isFinishing) {
                handler.postDelayed(this, 15_000L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        app = application as YadoApp
        // Each fresh launch starts a new session from zero with the parent's latest configured limit
        app.prefs.screenTimeSessionStartMs = 0L
        app.prefs.screenTimeExtraMs = 0L
        screenTimeTracker = ScreenTimeTracker(
            limitMinutes = app.prefs.screenTimeLimitMin,
            nowMs = System.currentTimeMillis()
        )
        handler.postDelayed(screenTimeCheckRunnable, 15_000L)
        app.billing.connect(onAutoUnlocked = {
            if (!isFinishing && !exiting) {
                (currentScreenView as? PaywallView)?.refreshStatus()
            }
        })
        app.audio.preloadSfx(app.catalog)
        app.audio.resume()

        val isTv = app.prefs.resolveIsTv(resources.configuration, packageManager)
        if (!isTv && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        ui = UiScale(resources.displayMetrics, isTv = isTv)
        palette = YadoTheme.palette(app.prefs.darkMode)

        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(palette.bg)
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }

        shellRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(ui.safeX, ui.safeY, ui.safeX, ui.safeY)
        }

        if (!isTv && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            rootFrame.setOnApplyWindowInsetsListener { _, insets ->
                val cutout = insets.displayCutout
                val left = maxOf(ui.safeX, cutout?.safeInsetLeft ?: 0)
                val top = maxOf(ui.safeY, cutout?.safeInsetTop ?: 0)
                val right = maxOf(ui.safeX, cutout?.safeInsetRight ?: 0)
                val bottom = maxOf(ui.safeY, cutout?.safeInsetBottom ?: 0)
                shellRow.setPadding(left, top, right, bottom)
                mobileBackBtn?.let { btn ->
                    (btn.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                        lp.topMargin = top + ui.px(4f)
                        lp.rightMargin = right + ui.px(6f)
                        btn.layoutParams = lp
                    }
                }
                insets
            }
        }

        sidebar = SidebarView(
            context = this,
            ui = ui,
            palette = palette,
            onToggleCollapse = {
                app.audio.playRandomClick(app.catalog)
                app.prefs.sidebarCollapsed = !app.prefs.sidebarCollapsed
                sidebar.collapsed = app.prefs.sidebarCollapsed
            },
            onBack = {
                app.audio.playRandomClick(app.catalog)
                popBack()
            },
            onHome = {
                if (currentRoute !is Route.MainMenu) {
                    app.audio.playRandomClick(app.catalog)
                    backStack.clear()
                    navigateTo(Route.MainMenu, pushToStack = false)
                }
            },
            onGroupSlideshow = {
                app.audio.playRandomClick(app.catalog)
                if (currentRoute !is Route.GroupSlideshowPicker) {
                    app.audio.stopVoice()
                    navigateTo(Route.GroupSlideshowPicker, pushToStack = true)
                }
            },
            onSettingsUnlocked = {
                app.audio.playRandomClick(app.catalog)
                if (currentRoute !is Route.Settings) {
                    navigateTo(Route.Settings, pushToStack = true)
                }
            },
            onSettingsLockedHint = {
                val hint = if (ui.isTv) {
                    "برای تنظیمات، ۲ ثانیه نگه دارید یا ۲ بار OK بزنید"
                } else {
                    "برای تنظیمات، ۲ ثانیه نگه دارید یا ۲ بار پشت‌سرهم بزنید"
                }
                Toast.makeText(this, hint, Toast.LENGTH_SHORT).show()
            },
            onHelp = {
                app.audio.playRandomClick(app.catalog)
                if (currentRoute !is Route.Help) {
                    navigateTo(Route.Help, pushToStack = true)
                }
            },
            onToggleMute = {
                app.prefs.muted = !app.prefs.muted
                sidebar.isMuted = app.prefs.muted
                if (app.prefs.muted) app.audio.stopVoice()
                else app.audio.playRandomClick(app.catalog)
                (currentScreenView as? QuizPlayView)?.onMutedChanged(app.prefs.muted)
            },
            onToggleDark = {
                app.audio.playRandomClick(app.catalog)
                app.prefs.darkMode = !app.prefs.darkMode
                refreshTheme()
            }
        ).apply {
            collapsed = app.prefs.sidebarCollapsed
            showBackButton = false
            parentalLockEnabled = app.prefs.parentalLockEnabled
            isMuted = app.prefs.muted
            isDark = app.prefs.darkMode
        }

        scrollRail = ScrollRailView(this, ui, palette) { frac ->
            when (val v = currentScreenView) {
                is ItemGridView -> v.seekFraction(frac)
                is SettingsView -> v.seekFraction(frac)
                is CategoryFilterListView -> v.seekFraction(frac)
                is CategoryCardPickerView -> v.seekFraction(frac)
                is GroupSlideshowPickerView -> v.seekFraction(frac)
                is HelpView -> v.seekFraction(frac)
                is AboutPrivacyView -> v.seekFraction(frac)
            }
        }.apply {
            visibility = View.GONE
        }

        contentHost = FrameLayout(this)

        shellRow.addView(sidebar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_VERTICAL
        })
        val railW = if (ui.isTv) ui.px(26f) else ui.px(36f)
        shellRow.addView(scrollRail, LinearLayout.LayoutParams(railW, LinearLayout.LayoutParams.MATCH_PARENT).apply {
            leftMargin = ui.px(8f)
            topMargin = ui.px(24f)
            bottomMargin = ui.px(24f)
        })
        shellRow.addView(contentHost, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))

        rootFrame.addView(shellRow, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        sparkleOverlay = SparkleOverlayView(this, ui).apply { visibility = View.GONE }
        rootFrame.addView(sparkleOverlay, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        SparkleBus.listener = { rx, ry ->
            sparkleOverlay.post { sparkleOverlay.burstAtScreen(rx, ry) }
        }

        confetti = ConfettiOverlayView(this, ui).apply { visibility = View.GONE }
        rootFrame.addView(confetti, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        if (!isTv) {
            val backSize = ui.px(76f)
            val btn = MobileBackButton(this, ui, palette) {
                app.audio.playRandomClick(app.catalog)
                popBack()
            }.apply {
                visibility = View.GONE
            }
            mobileBackBtn = btn
            rootFrame.addView(
                btn,
                FrameLayout.LayoutParams(backSize, backSize, Gravity.TOP or Gravity.RIGHT).apply {
                    topMargin = ui.safeY + ui.px(4f)
                    rightMargin = ui.safeX + ui.px(4f)
                }
            )
        }

        val skipSplash = intent.getBooleanExtra("skip_splash", false)
        val returnToSettings = intent.getBooleanExtra("return_to_settings", false)
        intent.removeExtra("skip_splash")
        intent.removeExtra("return_to_settings")

        if (returnToSettings) {
            backStack.add(Route.MainMenu)
            navigateTo(Route.Settings, pushToStack = false, playTransitionSfx = false)
        } else if (!app.prefs.onboardingCompleted) {
            navigateTo(Route.Onboarding, pushToStack = false, playTransitionSfx = false)
        } else {
            navigateTo(Route.MainMenu, pushToStack = false, playTransitionSfx = false)
        }

        if (skipSplash) {
            splashView = null
            setContentView(rootFrame)
            if (!isTv) applyImmersiveMode()
            requestContentFocus()
        } else {
            shellRow.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            splashView = SplashView(this, ui, muted = app.prefs.muted) {
                splashView?.let { sv ->
                    sv.animate().alpha(0f).setDuration(320).withEndAction {
                        rootFrame.removeView(sv)
                        splashView = null
                        shellRow.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
                        requestContentFocus()
                        app.audio.playVoice(app.catalog.pickWelcome())
                    }.start()
                }
            }
            rootFrame.addView(splashView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            setContentView(rootFrame)
            if (!isTv) applyImmersiveMode()
            splashView?.post { splashView?.requestFocus() }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::ui.isInitialized && !ui.isTv) {
            applyImmersiveMode()
        }
    }

    private fun applyImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            )
        }
    }

    private fun refreshTheme() {
        palette = YadoTheme.palette(app.prefs.darkMode)
        rootFrame.setBackgroundColor(palette.bg)
        sidebar.isDark = app.prefs.darkMode
        sidebar.applyPalette(palette)
        scrollRail.applyPalette(palette)
        mobileBackBtn?.applyPalette(palette)
        when (val v = currentScreenView) {
            is SymmetricMenuGridView -> v.applyPalette(palette)
            is ItemGridView -> v.applyPalette(palette)
            is FullscreenViewerView -> v.applyPalette(palette)
            is QuizPlayView -> v.applyPalette(palette)
            is SettingsView -> v.applyPalette(palette)
            is CategoryFilterListView -> v.applyPalette(palette)
            is CategoryCardPickerView -> v.applyPalette(palette)
            is GroupSlideshowPickerView -> v.applyPalette(palette)
            is HelpView -> v.applyPalette(palette)
            is OnboardingView -> v.applyPalette(palette)
            is PaywallView -> v.applyPalette(palette)
            is ScreenTimeBreakView -> v.applyPalette(palette)
            is AboutPrivacyView -> v.applyPalette(palette)
        }
    }

    private fun navigateTo(route: Route, pushToStack: Boolean, playTransitionSfx: Boolean = true) {
        if (pushToStack) {
            backStack.add(currentRoute)
        }
        currentRoute = route
        scrollRail.visibility = View.GONE
        sidebar.parentalLockEnabled = app.prefs.parentalLockEnabled
        val hideChrome = route is Route.Onboarding || route is Route.ScreenTimeBreak
        sidebar.visibility = if (hideChrome) View.GONE else View.VISIBLE
        sidebar.showBackButton = false
        val showMobileBack = !ui.isTv && route !is Route.MainMenu && !hideChrome
        mobileBackBtn?.visibility = if (showMobileBack) View.VISIBLE else View.GONE
        (contentHost.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
            val wantRight = if (showMobileBack) ui.mobileRightReserve else 0
            if (lp.rightMargin != wantRight) {
                lp.rightMargin = wantRight
                contentHost.layoutParams = lp
            }
        }

        if (route is Route.Fullscreen && route.isSlideshow) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        if (playTransitionSfx) {
            app.audio.playSfx(app.catalog.transitionSfx)
        }

        val nextView = buildScreen(route)
        val prevView = currentScreenView
        currentScreenView = nextView

        nextView.alpha = 0f
        nextView.scaleX = 0.96f
        nextView.scaleY = 0.96f
        contentHost.addView(nextView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        nextView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()

        if (prevView != null) {
            prevView.animate().alpha(0f).scaleX(1.03f).scaleY(1.03f).setDuration(180).withEndAction {
                contentHost.removeView(prevView)
            }.start()
        }

        requestContentFocus()
    }

    private fun requestContentFocus() {
        if (splashView != null) return
        when (val v = currentScreenView) {
            is SymmetricMenuGridView -> v.requestInitialFocus()
            is ItemGridView -> v.requestInitialFocus()
            is SettingsView -> v.requestInitialFocus()
            is CategoryFilterListView -> v.requestInitialFocus()
            is CategoryCardPickerView -> v.requestInitialFocus()
            is GroupSlideshowPickerView -> v.requestInitialFocus()
            is HelpView -> v.requestInitialFocus()
            is OnboardingView -> v.requestInitialFocus()
            is PaywallView -> v.requestInitialFocus()
            is ScreenTimeBreakView -> v.requestInitialFocus()
            is AboutPrivacyView -> v.requestInitialFocus()
            else -> v?.post { v.requestFocus() }
        }
    }

    private fun popBack() {
        if (currentRoute is Route.ScreenTimeBreak) {
            triggerGoodbyeExit()
            return
        }
        if (currentRoute is Route.Onboarding) {
            if (backStack.isEmpty()) {
                app.prefs.onboardingCompleted = true
                navigateTo(Route.MainMenu, pushToStack = false)
                return
            }
        }
        if (currentRoute is Route.MainMenu) {
            val now = System.currentTimeMillis()
            if (now - lastBackPressMs <= 1600L) {
                triggerGoodbyeExit()
            } else {
                lastBackPressMs = now
                Toast.makeText(this, "برای خروج، دوباره دکمه بازگشت را بزنید", Toast.LENGTH_SHORT).show()
            }
            return
        }
        app.audio.stopVoice()
        val prev = if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex) else Route.MainMenu
        navigateTo(prev, pushToStack = false)
    }

    private fun triggerGoodbyeExit() {
        if (exiting) return
        exiting = true
        app.prefs.screenTimeSessionStartMs = 0L
        app.prefs.screenTimeExtraMs = 0L
        var exitCompleted = false
        val finishNow: () -> Unit = {
            if (!exitCompleted) {
                exitCompleted = true
                if (!isFinishing) {
                    rootFrame.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).setDuration(260).withEndAction {
                        if (!isFinishing) finish()
                    }.start()
                }
            }
        }
        // Generous safety watchdog (15s) only in case a device MediaPlayer stalls; never cuts off normal goodbye speech
        val safetyFallback = Runnable { finishNow() }
        handler.postDelayed(safetyFallback, 15_000L)
        app.audio.playVoice(app.catalog.pickGoodbye()) {
            handler.removeCallbacks(safetyFallback)
            finishNow()
        }
    }

    private fun captureBackdrop(): Bitmap? {
        return try {
            val w = contentHost.width
            val h = contentHost.height
            if (w <= 0 || h <= 0) return null
            // Downscale 4x for cheap frosted blur effect with near-zero RAM
            val sw = (w / 4).coerceAtLeast(120)
            val sh = (h / 4).coerceAtLeast(68)
            val bmp = Bitmap.createBitmap(sw, sh, Bitmap.Config.RGB_565)
            val c = Canvas(bmp)
            c.scale(sw.toFloat() / w, sh.toFloat() / h)
            contentHost.draw(c)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    private fun openCard(
        voiceClip: String?,
        route: Route
    ) {
        app.audio.playRandomClick(app.catalog)
        if (!voiceClip.isNullOrEmpty()) {
            app.audio.playVoice(voiceClip)
        } else {
            app.audio.stopVoice()
        }
        navigateTo(route, pushToStack = true)
    }

    private fun buildScreen(route: Route): View {
        val c = app.catalog
        return when (route) {
            is Route.MainMenu -> SymmetricMenuGridView(
                this, ui, palette, app.assetsCache, null,
                listOf(
                    MenuCardSpec("main_animals", "حیوانات", "c/main_animals.webp", FaIcons.PAW, YadoTheme.PASTEL_BLUE, c.quizMenuClips["menu_animals"]) {
                        openCard(c.quizMenuClips["menu_animals"], Route.AnimalsMenu)
                    },
                    MenuCardSpec("main_plants", "گیاهان", "c/main_plants.webp", FaIcons.SEEDLING, YadoTheme.PASTEL_MINT, c.quizMenuClips["menu_plants"]) {
                        openCard(c.quizMenuClips["menu_plants"], Route.PlantsMenu)
                    },
                    MenuCardSpec("main_foods", "غذاها", "c/main_foods.webp", FaIcons.CARROT, YadoTheme.PASTEL_PEACH, c.quizMenuClips["menu_foods"]) {
                        openCard(c.quizMenuClips["menu_foods"], Route.FoodsMenu)
                    },
                    MenuCardSpec("main_vehicles", "وسایل نقلیه", "c/main_vehicles.webp", FaIcons.STAR, YadoTheme.PASTEL_BLUE, c.quizMenuClips["menu_vehicles"]) {
                        openCard(c.quizMenuClips["menu_vehicles"], Route.VehiclesMenu)
                    },
                    MenuCardSpec("main_clothes", "لباس‌ها", "c/main_clothes.webp", FaIcons.STAR, YadoTheme.PASTEL_YELLOW, c.quizMenuClips["menu_clothes"]) {
                        openCard(c.quizMenuClips["menu_clothes"], Route.ClothesMenu)
                    },
                    MenuCardSpec("main_jobs", "شغل‌ها", "c/main_jobs.webp", FaIcons.BRIEFCASE, YadoTheme.PASTEL_YELLOW, c.groupsForDomain(Domain.JOBS).first().voiceClip) {
                        openCard(c.groupsForDomain(Domain.JOBS).first().voiceClip, Route.JobsMenu)
                    },
                    MenuCardSpec("main_sports", "ورزش‌ها", "c/main_sports.webp", FaIcons.STAR, YadoTheme.PASTEL_MINT, c.quizMenuClips["menu_sports"]) {
                        openCard(c.quizMenuClips["menu_sports"], Route.SportsMenu)
                    },
                    MenuCardSpec("main_shapes_colors", "شکل‌ها و رنگ‌ها", "c/main_shapes_colors.webp", FaIcons.SHAPES, YadoTheme.PASTEL_LAVENDER, c.quizMenuClips["menu_shapes_colors"]) {
                        openCard(c.quizMenuClips["menu_shapes_colors"], Route.ShapesColorsMenu)
                    },
                    MenuCardSpec("main_numbers", "اعداد", "c/main_numbers.webp", FaIcons.SORT_NUMERIC, YadoTheme.PASTEL_PEACH, c.quizMenuClips["menu_numbers"]) {
                        openCard(c.quizMenuClips["menu_numbers"], Route.NumbersMenu)
                    },
                    MenuCardSpec("main_alphabet", "الفبا", "c/main_alphabet.webp", FaIcons.FONT, YadoTheme.PASTEL_LAVENDER, c.quizMenuClips["menu_alphabet"]) {
                        openCard(c.quizMenuClips["menu_alphabet"], Route.AlphabetMenu)
                    },
                    MenuCardSpec("main_quiz", "سوال بازی", "c/main_quiz.webp", FaIcons.STAR, YadoTheme.PASTEL_CORAL, c.quizMenuClip) {
                        openCard(c.quizMenuClip, Route.QuizMainMenu)
                    },
                    MenuCardSpec("main_goodbye", "خداحافظ", "c/main_goodbye.webp", FaIcons.ARROW_LEFT, YadoTheme.PASTEL_PEACH, c.goodbyeClip) {
                        app.audio.playRandomClick(c)
                        triggerGoodbyeExit()
                    }
                ),
                isMainMenu = true
            )

            is Route.AnimalsMenu -> SymmetricMenuGridView(
                this, ui, palette, app.assetsCache, "حیوانات",
                c.groupsForDomain(Domain.ANIMALS).mapIndexed { i, g ->
                    val locked = isGroupLocked(g)
                    MenuCardSpec(g.id, g.title, g.cardAsset, FaIcons.PAW, YadoTheme.SHAPE_PASTELS[i % YadoTheme.SHAPE_PASTELS.size], g.voiceClip, locked = locked) {
                        if (locked) {
                            openPaywallForGroup(g)
                        } else {
                            seenSeeAndHearInCurrentGrid = false
                            openCard(g.voiceClip, Route.ItemGrid(g))
                        }
                    }
                }
            )

            is Route.PlantsMenu -> SymmetricMenuGridView(
                this, ui, palette, app.assetsCache, "گیاهان",
                listOf(
                    MenuCardSpec("sub_fruits", "میوه‌ها", "c/main_fruits.webp", FaIcons.APPLE, YadoTheme.PASTEL_CORAL, c.groupsForDomain(Domain.FRUITS).first().voiceClip) {
                        openCard(c.groupsForDomain(Domain.FRUITS).first().voiceClip, Route.FruitsMenu)
                    },
                    MenuCardSpec("sub_veg", "سبزیجات و صیفی‌جات", "c/main_veg.webp", FaIcons.CARROT, YadoTheme.PASTEL_MINT, c.groupsForDomain(Domain.VEG).first().voiceClip) {
                        openCard(c.groupsForDomain(Domain.VEG).first().voiceClip, Route.VegMenu)
                    }
                )
            )

            is Route.FruitsMenu -> levelMenu("میوه‌ها", Domain.FRUITS)
            is Route.VegMenu -> levelMenu("سبزیجات و صیفی‌جات", Domain.VEG)
            is Route.FoodsMenu -> levelMenu("غذاها", Domain.FOODS)
            is Route.VehiclesMenu -> levelMenu("وسایل نقلیه", Domain.VEHICLES)
            is Route.ClothesMenu -> levelMenu("لباس‌ها", Domain.CLOTHES)
            is Route.JobsMenu -> levelMenu("شغل‌ها", Domain.JOBS)
            is Route.SportsMenu -> levelMenu("ورزش‌ها", Domain.SPORTS)

            is Route.ShapesColorsMenu -> SymmetricMenuGridView(
                this, ui, palette, app.assetsCache, "شکل‌ها و رنگ‌ها",
                listOf(
                    MenuCardSpec("sub_colors", "رنگ‌ها", "c/main_colors.webp", FaIcons.PALETTE, YadoTheme.PASTEL_YELLOW, c.groupsForDomain(Domain.COLORS).first().voiceClip) {
                        openCard(c.groupsForDomain(Domain.COLORS).first().voiceClip, Route.ColorsMenu)
                    },
                    MenuCardSpec("sub_shapes", "شکل‌ها", "c/main_shapes.webp", FaIcons.SHAPES, YadoTheme.PASTEL_BLUE, c.groupsForDomain(Domain.SHAPES).first().voiceClip) {
                        openCard(c.groupsForDomain(Domain.SHAPES).first().voiceClip, Route.ShapesMenu)
                    }
                )
            )

            is Route.ColorsMenu -> levelMenu("رنگ‌ها", Domain.COLORS)
            is Route.ShapesMenu -> levelMenu("شکل‌ها", Domain.SHAPES)
            is Route.NumbersMenu -> levelMenu("اعداد", Domain.NUMBERS)
            is Route.AlphabetMenu -> levelMenu("الفبا", Domain.ALPHABET)

            is Route.ItemGrid -> ItemGridView(
                this, ui, palette, app.assetsCache, app.prefs, route.group, scrollRail,
                onItemClick = { idx ->
                    app.audio.playRandomClick(c)
                    val first = !seenSeeAndHearInCurrentGrid
                    seenSeeAndHearInCurrentGrid = true
                    val backdrop = captureBackdrop()
                    navigateTo(Route.Fullscreen(route.group, idx, isSlideshow = false, backdrop = backdrop, seeAndHearFirst = first), pushToStack = true)
                },
                onSlideshowClick = {
                    app.audio.playRandomClick(c)
                    val backdrop = captureBackdrop()
                    navigateTo(Route.Fullscreen(route.group, 0, isSlideshow = true, backdrop = backdrop, seeAndHearFirst = false), pushToStack = true)
                }
            )

            is Route.Fullscreen -> FullscreenViewerView(
                this, ui, palette, app.assetsCache, app.prefs, app.audio,
                route.group, route.startIndex, route.isSlideshow, route.backdrop, route.seeAndHearFirst,
                onClose = { popBack() },
                itemsOverride = route.itemsOverride,
                randomOverride = route.randomOverride
            )

            is Route.GroupSlideshowPicker -> GroupSlideshowPickerView(
                this, ui, palette, c, app.prefs, scrollRail,
                initialSelectedIds = app.prefs.groupSlideshowIds,
                initialRandom = app.prefs.groupSlideshowRandom,
                onStartSlideshow = { selectedIds, items, isRandom ->
                    app.audio.playRandomClick(c)
                    app.prefs.groupSlideshowIds = selectedIds
                    app.prefs.groupSlideshowRandom = isRandom
                    val backdrop = captureBackdrop()
                    val placeholderGroup = c.groups.first()
                    navigateTo(
                        Route.Fullscreen(
                            group = placeholderGroup,
                            startIndex = 0,
                            isSlideshow = true,
                            backdrop = backdrop,
                            seeAndHearFirst = false,
                            itemsOverride = items,
                            randomOverride = isRandom
                        ),
                        pushToStack = true
                    )
                },
                onBack = { popBack() }
            )

            is Route.QuizMainMenu -> SymmetricMenuGridView(
                this, ui, palette, app.assetsCache, "سوال بازی",
                listOf(
                    MenuCardSpec("quiz_animals", "بازی حیوانات", "c/quiz_animals.webp", FaIcons.PAW, YadoTheme.PASTEL_BLUE, c.quizMenuClips["qm_animals"]) {
                        openCard(c.quizMenuClips["qm_animals"], Route.QuizAnimalsMenu)
                    },
                    MenuCardSpec("quiz_plants", "بازی گیاهان", "c/quiz_plants.webp", FaIcons.SEEDLING, YadoTheme.PASTEL_MINT, c.quizMenuClips["qm_plants"]) {
                        openCard(c.quizMenuClips["qm_plants"], Route.QuizPlantsMenu)
                    },
                    MenuCardSpec("quiz_foods", "بازی غذاها", "c/quiz_foods.webp", FaIcons.CARROT, YadoTheme.PASTEL_MINT, c.quizMenuClips["qm_foods"]) {
                        openCard(c.quizMenuClips["qm_foods"], Route.QuizFoodsMenu)
                    },
                    MenuCardSpec("quiz_vehicles", "بازی وسایل نقلیه", "c/quiz_vehicles.webp", FaIcons.STAR, YadoTheme.PASTEL_LAVENDER, c.quizMenuClips["qm_vehicles"]) {
                        openCard(c.quizMenuClips["qm_vehicles"], Route.QuizVehiclesMenu)
                    },
                    MenuCardSpec("quiz_clothes", "بازی لباس‌ها", "c/quiz_clothes.webp", FaIcons.STAR, YadoTheme.PASTEL_YELLOW, c.quizMenuClips["qm_clothes"]) {
                        openCard(c.quizMenuClips["qm_clothes"], Route.QuizClothesMenu)
                    },
                    MenuCardSpec("quiz_jobs", "بازی شغل‌ها", "c/quiz_jobs.webp", FaIcons.BRIEFCASE, YadoTheme.PASTEL_YELLOW, c.quizMenuClips["qm_jobs"]) {
                        openCard(c.quizMenuClips["qm_jobs"], Route.QuizJobsMenu)
                    },
                    MenuCardSpec("quiz_sports", "بازی ورزش‌ها", "c/quiz_sports.webp", FaIcons.STAR, YadoTheme.PASTEL_CORAL, c.quizMenuClips["qm_sports"]) {
                        openCard(c.quizMenuClips["qm_sports"], Route.QuizSportsMenu)
                    },
                    MenuCardSpec("quiz_shapes_colors", "بازی شکل‌ها و رنگ‌ها", "c/quiz_shapes_colors.webp", FaIcons.SHAPES, YadoTheme.PASTEL_LAVENDER, c.quizMenuClips["qm_shapes_colors"]) {
                        openCard(c.quizMenuClips["qm_shapes_colors"], Route.QuizShapesColorsMenu)
                    },
                    MenuCardSpec("quiz_numbers", "بازی اعداد", "c/quiz_numbers.webp", FaIcons.SORT_NUMERIC, YadoTheme.PASTEL_MINT, c.quizMenuClips["qm_numbers"]) {
                        openCard(c.quizMenuClips["qm_numbers"], Route.QuizNumbersMenu)
                    },
                    MenuCardSpec("quiz_alphabet", "بازی الفبا", "c/quiz_alphabet.webp", FaIcons.FONT, YadoTheme.PASTEL_CORAL, c.quizMenuClips["qm_alphabet"]) {
                        openCard(c.quizMenuClips["qm_alphabet"], Route.QuizAlphabetMenu)
                    }
                )
            )

            is Route.QuizAnimalsMenu -> SymmetricMenuGridView(
                this, ui, palette, app.assetsCache, "بازی حیوانات",
                c.groupsForDomain(Domain.ANIMALS).mapIndexed { i, g ->
                    val locked = isGroupLocked(g)
                    MenuCardSpec("q_${g.id}", g.title, g.quizCardAsset, FaIcons.PAW, YadoTheme.SHAPE_PASTELS[i % YadoTheme.SHAPE_PASTELS.size], g.quizVoiceClip, locked = locked) {
                        if (locked) openPaywallForGroup(g) else startQuizForGroup(g, g.quizVoiceClip)
                    }
                }
            )

            is Route.QuizPlantsMenu -> SymmetricMenuGridView(
                this, ui, palette, app.assetsCache, "بازی گیاهان",
                listOf(
                    MenuCardSpec("quiz_fruits", "بازی میوه‌ها", "c/quiz_fruits.webp", FaIcons.APPLE, YadoTheme.PASTEL_CORAL, c.quizMenuClips["qm_fruits"]) {
                        openCard(c.quizMenuClips["qm_fruits"], Route.QuizFruitsMenu)
                    },
                    MenuCardSpec("quiz_veg", "بازی سبزی‌ها و صیفی‌ها", "c/quiz_veg.webp", FaIcons.CARROT, YadoTheme.PASTEL_MINT, c.quizMenuClips["qm_veg"]) {
                        openCard(c.quizMenuClips["qm_veg"], Route.QuizVegMenu)
                    }
                )
            )

            is Route.QuizShapesColorsMenu -> SymmetricMenuGridView(
                this, ui, palette, app.assetsCache, "بازی شکل‌ها و رنگ‌ها",
                listOf(
                    MenuCardSpec("quiz_colors", "بازی رنگ‌ها", "c/quiz_colors.webp", FaIcons.PALETTE, YadoTheme.PASTEL_YELLOW, c.quizMenuClips["qm_colors"]) {
                        openCard(c.quizMenuClips["qm_colors"], Route.QuizColorsMenu)
                    },
                    MenuCardSpec("quiz_shapes", "بازی شکل‌ها", "c/quiz_shapes.webp", FaIcons.SHAPES, YadoTheme.PASTEL_BLUE, c.quizMenuClips["qm_shapes"]) {
                        openCard(c.quizMenuClips["qm_shapes"], Route.QuizShapesMenu)
                    }
                )
            )

            is Route.QuizFruitsMenu -> quizLevelMenu("بازی میوه‌ها", Domain.FRUITS)
            is Route.QuizVegMenu -> quizLevelMenu("بازی سبزی‌ها و صیفی‌ها", Domain.VEG)
            is Route.QuizFoodsMenu -> quizLevelMenu("بازی غذاها", Domain.FOODS)
            is Route.QuizVehiclesMenu -> quizLevelMenu("بازی وسایل نقلیه", Domain.VEHICLES)
            is Route.QuizClothesMenu -> quizLevelMenu("بازی لباس‌ها", Domain.CLOTHES)
            is Route.QuizJobsMenu -> quizLevelMenu("بازی شغل‌ها", Domain.JOBS)
            is Route.QuizSportsMenu -> quizLevelMenu("بازی ورزش‌ها", Domain.SPORTS)
            is Route.QuizColorsMenu -> quizLevelMenu("بازی رنگ‌ها", Domain.COLORS)
            is Route.QuizShapesMenu -> quizLevelMenu("بازی شکل‌ها", Domain.SHAPES)
            is Route.QuizNumbersMenu -> quizLevelMenu("بازی اعداد", Domain.NUMBERS)
            is Route.QuizAlphabetMenu -> quizLevelMenu("بازی الفبا", Domain.ALPHABET)

            is Route.QuizModePicker -> {
                val modes = enabledQuizModesFor(route.group)
                SymmetricMenuGridView(
                    this, ui, palette, app.assetsCache, "${route.group.title} — انتخاب مدل بازی",
                    modes.mapIndexed { i, m ->
                        val (cardAsset, modeVoice) = when (m) {
                            QuizMode.SOUND_TO_IMAGE -> "c/quiz_mode_sound.webp" to c.quizMenuClips["qmode_sound_to_image"]
                            QuizMode.TEXT_TO_IMAGE -> "c/quiz_mode_text.webp" to c.quizMenuClips["qmode_text_to_image"]
                            QuizMode.JOB_TOOLS -> "c/quiz_mode_job_tools.webp" to c.quizMenuClips["qmode_job_tools"]
                            QuizMode.SPORTS_TOOLS -> "c/quiz_mode_sports_tools.webp" to c.quizMenuClips["qmode_sports_tools"]
                            QuizMode.ANIMAL_SOUND -> "c/quiz_mode_animal_sound.webp" to c.quizMenuClips["qmode_animal_sound"]
                        }
                        MenuCardSpec("mode_${m.key}", m.title, cardAsset, m.iconChar, YadoTheme.SHAPE_PASTELS[i % YadoTheme.SHAPE_PASTELS.size], modeVoice) {
                            app.audio.playRandomClick(c)
                            navigateTo(Route.QuizPlay(route.group, m, introVoiceClip = modeVoice), pushToStack = true)
                        }
                    }
                )
            }

            is Route.QuizPlay -> QuizPlayView(
                this, ui, palette, c, app.assetsCache, app.prefs, app.audio,
                route.group, route.mode, confetti,
                onFinished = { popBack() },
                onRequestUnmute = { needNarrator ->
                    app.prefs.muted = false
                    if (needNarrator) app.prefs.narratorEnabled = true
                    sidebar.isMuted = false
                    app.audio.playRandomClick(c)
                },
                introVoiceClip = route.introVoiceClip
            )

            is Route.Settings -> SettingsView(
                this, ui, palette, app.prefs, app.billing, scrollRail,
                onThemeChanged = { refreshTheme() },
                onDeviceModeChanged = {
                    intent.putExtra("skip_splash", true)
                    intent.putExtra("return_to_settings", true)
                    recreate()
                },
                onScreenTimeChanged = {
                    screenTimeTracker.updateLimitMinutes(app.prefs.screenTimeLimitMin, System.currentTimeMillis())
                },
                onOpenPaywall = {
                    navigateTo(Route.Paywall(blockedGroupTitle = null, bypassParentGate = true), pushToStack = true)
                },
                onReplayOnboarding = {
                    navigateTo(Route.Onboarding, pushToStack = true)
                },
                onOpenAboutPrivacy = {
                    navigateTo(Route.AboutPrivacy, pushToStack = true)
                },
                onOpenCardFilters = { navigateTo(Route.CategoryFilterList, pushToStack = true) },
                onBack = { popBack() }
            )

            is Route.CategoryFilterList -> CategoryFilterListView(
                this, ui, palette, c, app.prefs, scrollRail,
                onPickCategory = { g -> navigateTo(Route.CategoryCardPicker(g), pushToStack = true) },
                onBack = { popBack() }
            )

            is Route.CategoryCardPicker -> CategoryCardPickerView(
                this, ui, palette, app.assetsCache, app.prefs, route.group, scrollRail,
                onBack = { popBack() }
            )

            is Route.Help -> HelpView(
                this, ui, palette, scrollRail,
                onReplayOnboarding = { navigateTo(Route.Onboarding, pushToStack = true) },
                onOpenAboutPrivacy = { navigateTo(Route.AboutPrivacy, pushToStack = true) },
                onBack = { popBack() }
            )

            is Route.Onboarding -> OnboardingView(
                this, ui, palette, app.prefs,
                onFinish = {
                    app.audio.playRandomClick(c)
                    backStack.clear()
                    navigateTo(Route.MainMenu, pushToStack = false)
                }
            )

            is Route.Paywall -> PaywallView(
                this, ui, palette, app.billing,
                blockedGroupTitle = route.blockedGroupTitle,
                bypassParentGate = route.bypassParentGate,
                onStartPurchase = {
                    val res = app.billing.startLifetimePurchase(this)
                    Toast.makeText(this, res.messageFa, Toast.LENGTH_LONG).show()
                    if (res.success && app.billing.isFullUnlocked) {
                        val prev = if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex) else Route.MainMenu
                        navigateTo(prev, pushToStack = false, playTransitionSfx = false)
                    }
                },
                onUnlocked = {
                    val prev = if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex) else Route.MainMenu
                    navigateTo(prev, pushToStack = false, playTransitionSfx = false)
                },
                onBack = { popBack() }
            )

            is Route.ScreenTimeBreak -> ScreenTimeBreakView(
                this, ui, palette,
                onGoodbyeExit = { triggerGoodbyeExit() }
            )

            is Route.AboutPrivacy -> AboutPrivacyView(
                this, ui, palette, scrollRail,
                onBack = { popBack() }
            )
        }
    }

    private fun isGroupLocked(group: CategoryGroup): Boolean =
        !CommercialPolicy.isGroupAccessible(group.id, app.billing.isFullUnlocked)

    private fun openPaywallForGroup(group: CategoryGroup) {
        app.audio.playRandomClick(app.catalog)
        app.audio.stopVoice()
        navigateTo(Route.Paywall(blockedGroupTitle = group.title, bypassParentGate = false), pushToStack = true)
    }

    private fun levelMenu(title: String, domain: Domain): View {
        val groups = app.catalog.groupsForDomain(domain)
        return SymmetricMenuGridView(
            this, ui, palette, app.assetsCache, title,
            groups.mapIndexed { i, g ->
                val locked = isGroupLocked(g)
                MenuCardSpec(g.id, g.title, g.cardAsset, FaIcons.STAR, YadoTheme.SHAPE_PASTELS[i % YadoTheme.SHAPE_PASTELS.size], g.voiceClip, locked = locked) {
                    if (locked) {
                        openPaywallForGroup(g)
                    } else {
                        seenSeeAndHearInCurrentGrid = false
                        app.audio.playRandomClick(app.catalog)
                        if (g.level > 0 && g.quizVoiceClip.isNotEmpty()) {
                            // Speak category name followed by short pause and level name (e.g. "شغل‌ها، دسته اول")
                            app.audio.playSequence(listOf(g.voiceClip, g.quizVoiceClip), gapMs = 220L)
                        } else {
                            app.audio.playVoice(g.voiceClip)
                        }
                        navigateTo(Route.ItemGrid(g), pushToStack = true)
                    }
                }
            }
        )
    }

    private fun quizLevelMenu(title: String, domain: Domain): View {
        val groups = app.catalog.groupsForDomain(domain)
        return SymmetricMenuGridView(
            this, ui, palette, app.assetsCache, title,
            groups.mapIndexed { i, g ->
                val locked = isGroupLocked(g)
                MenuCardSpec("q_${g.id}", g.title, g.quizCardAsset, FaIcons.STAR, YadoTheme.SHAPE_PASTELS[i % YadoTheme.SHAPE_PASTELS.size], g.quizVoiceClip, locked = locked) {
                    if (locked) openPaywallForGroup(g) else startQuizForGroup(g, g.quizVoiceClip)
                }
            }
        )
    }

    private fun enabledQuizModesFor(group: CategoryGroup): List<QuizMode> {
        if (group.domain == Domain.NUMBERS || group.domain == Domain.ALPHABET) {
            return listOf(QuizMode.SOUND_TO_IMAGE)
        }
        val list = ArrayList<QuizMode>()
        val hasVoice = app.catalog.quizPoolFor(group, app.prefs).any { it.voiceClip.isNotEmpty() }
        if (app.prefs.quizSoundEnabled && hasVoice) list.add(QuizMode.SOUND_TO_IMAGE)
        if (app.prefs.quizTextEnabled) list.add(QuizMode.TEXT_TO_IMAGE)
        if (group.domain == Domain.JOBS && app.prefs.quizJobToolsEnabled) list.add(QuizMode.JOB_TOOLS)
        if (group.domain == Domain.SPORTS && app.prefs.quizSportsToolsEnabled) list.add(QuizMode.SPORTS_TOOLS)
        if (group.domain == Domain.ANIMALS && app.prefs.quizAnimalSoundEnabled) {
            val soundItems = app.catalog.quizPoolFor(group, app.prefs, forAnimalSound = true)
            if (soundItems.size >= 2) {
                list.add(QuizMode.ANIMAL_SOUND)
            }
        }
        if (list.isEmpty()) list.add(if (hasVoice) QuizMode.SOUND_TO_IMAGE else QuizMode.TEXT_TO_IMAGE)
        return list
    }

    private fun startQuizForGroup(group: CategoryGroup, voiceClip: String?) {
        app.audio.playRandomClick(app.catalog)
        val modes = enabledQuizModesFor(group)
        if (modes.size == 1) {
            navigateTo(Route.QuizPlay(group, modes.first(), introVoiceClip = voiceClip), pushToStack = true)
        } else {
            if (!voiceClip.isNullOrEmpty()) app.audio.playVoice(voiceClip)
            navigateTo(Route.QuizModePicker(group), pushToStack = true)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val sv = splashView
        if (sv != null) {
            return when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE -> super.dispatchKeyEvent(event)
                else -> sv.dispatchKeyEvent(event)
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            popBack()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStart() {
        super.onStart()
        if (hasStoppedOnce && !exiting && !isFinishing) {
            app.audio.resume()
            when (val v = currentScreenView) {
                is FullscreenViewerView -> v.onHostStart()
                is QuizPlayView -> v.onHostStart()
                else -> requestContentFocus()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        app.audio.resume()
    }

    override fun onPause() {
        if (isFinishing) {
            app.audio.pause()
        }
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        hasStoppedOnce = true
        splashRunnable?.let { handler.removeCallbacks(it) }
        splashRunnable = null
        splashView?.let { sv ->
            sv.releasePlayer()
            sv.animate().cancel()
            rootFrame.removeView(sv)
            splashView = null
            shellRow.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        app.audio.pause()
        when (val v = currentScreenView) {
            is FullscreenViewerView -> v.onHostStop()
            is QuizPlayView -> v.onHostStop()
        }
        if (exiting) {
            handler.removeCallbacksAndMessages(null)
            if (!isFinishing) finish()
        }
    }

    @Deprecated("Required for pure-SDK Cafe Bazaar AIDL startIntentSenderForResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val handled = app.billing.handleActivityResult(requestCode, resultCode, data) { outcome ->
            Toast.makeText(this, outcome.messageFa, Toast.LENGTH_LONG).show()
            (currentScreenView as? PaywallView)?.refreshStatus()
            if (outcome.success && app.billing.isFullUnlocked && currentRoute is Route.Paywall) {
                val prev = if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex) else Route.MainMenu
                navigateTo(prev, pushToStack = false, playTransitionSfx = false)
            }
        }
        if (!handled) {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        app.billing.disconnect()
        SparkleBus.listener = null
        handler.removeCallbacksAndMessages(null)
        app.audio.stopVoice()
    }
}
