package io.nekohasekai.sagernet.widget

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.format.Formatter
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.PathInterpolator
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.TooltipCompat
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomappbar.BottomAppBar
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.ktx.*
import android.app.Activity
import android.util.TypedValue
import io.nekohasekai.sagernet.ui.MainActivity
import io.nekohasekai.sagernet.utils.LandingIpManager
import io.nekohasekai.sagernet.utils.Theme
import io.nekohasekai.sagernet.utils.UiScaleManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StatsBar @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
    defStyleAttr: Int = R.attr.bottomAppBarStyle,
) : BottomAppBar(context, attrs, defStyleAttr) {
    companion object {
        private const val AUTO_LANDING_IP_DEBOUNCE_MS = 350L
        private const val SILENT_TEST_COOLDOWN_MS = 3_000L
        private const val SILENT_TEST_FAILURE_BACKOFF_MS = 10_000L
    }

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun runOnUi(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private lateinit var statusText: TextView
    private lateinit var statusTitleText: TextView
    private lateinit var statusIpText: TextView
    private lateinit var txText: TextView
    private lateinit var rxText: TextView
    private var btnIpDetail: View? = null

    private var statsContentContainer: View? = null
    private var statsModernContainer: View? = null
    private var modernIpText: TextView? = null
    private var modernTxText: TextView? = null
    private var modernRxText: TextView? = null
    private var modernCenterSpace: View? = null
    private var modernLatencyPill: TextView? = null
    private var modernRightGroup: View? = null
    private var modernStatusTitleText: TextView? = null
    private var modernStatusText: TextView? = null
    private var modernBtnRefresh: View? = null

    // 补丁 22：底部控制栏样式已撤销，写死经典凹槽样式（2）；现代容器代码保留不删，永远不显示。
    private var bottomBarStyle: Int = 2
    private var appliedStyleMode: Int = -1
    private var lastThemeSignature: String = ""
    private var modernCardDrawable: GradientDrawable? = null
    private var modernPillDrawable: GradientDrawable? = null
    private var systemNavBottomInset: Int = 0
    private var originalNotchedBackground: Drawable? = null
    private var originalNotchedElevation: Float = 0f

    var onVisualBoundsChanged: (() -> Unit)? = null

    private var baseStatusTextSizePx = 0f
    private var baseStatusTitleTextSizePx = 0f
    private var baseStatusIpTextSizePx = 0f
    private var baseTxTextSizePx = 0f
    private var baseRxTextSizePx = 0f
    @Suppress("unused")
    private lateinit var behavior: YourBehavior
    private var currentState = BaseService.State.Idle

    // Patch 27: this single progress value is the only motion model for the
    // classic bottom bar. MainActivity reads the same progress every frame
    // to place the FAB, superseding patch 25's discrete compensation.
    private var visibilityProgress = 0f
    private var targetVisibilityProgress = 0f
    private var visibilityAnimator: ValueAnimator? = null
    private var animationTargetProgress: Float? = null
    private var animationHiddenOffsetPx = 0f
    private var pendingVisibilityTarget: Float? = 0f
    private var pendingVisibilityAnimated = false
    private var pendingDisconnectedReset = false
    private var landingIpJob: Job? = null

    // Patch 28: scroll hysteresis state (asymmetric thresholds, direction
    // lock, at-top / not-scrollable force-show) lives in BottomBarMotion.
    private var scrollState = BottomBarMotion.ScrollState()
    private val scrollHidden: Boolean
        get() = scrollState.hidden

    private fun dpToPx(dp: Float): Int =
        (dp * resources.displayMetrics.density).toInt().coerceAtLeast(1)

    // Patch 28: reload/switch lock. Entering Stopping from Connected
    // (without a manual-stop intent from the FAB) opens a window in which
    // the intermediate Stopped/Idle broadcasts and content resets are
    // held; Connected closes it, the timeout treats it as a disconnect.
    private var switchLockUntilMs = 0L
    private var manualStopIntent = false
    private var lastKnownState = BaseService.State.Idle
    private val switchLockTimeout = Runnable { onSwitchLockTimeout() }

    private fun isSwitchLocked(): Boolean =
        android.os.SystemClock.elapsedRealtime() < switchLockUntilMs

    /** FAB manual stop: the coming Stopping/Stopped is a real disconnect. */
    fun markManualStopIntent() {
        runOnUi {
            manualStopIntent = true
            exitSwitchLock()
        }
    }

    private fun updateSwitchLock(state: BaseService.State) {
        val previous = lastKnownState
        lastKnownState = state
        when {
            state == BaseService.State.Connected -> {
                manualStopIntent = false
                exitSwitchLock()
            }
            state == BaseService.State.Stopping &&
                previous == BaseService.State.Connected &&
                !manualStopIntent -> {
                if (!isSwitchLocked()) {
                    switchLockUntilMs = android.os.SystemClock.elapsedRealtime() +
                        BottomBarMotion.SWITCH_LOCK_TIMEOUT_MS
                    mainHandler.removeCallbacks(switchLockTimeout)
                    mainHandler.postDelayed(
                        switchLockTimeout,
                        BottomBarMotion.SWITCH_LOCK_TIMEOUT_MS,
                    )
                }
            }
            manualStopIntent &&
                (state == BaseService.State.Stopping ||
                    state == BaseService.State.Stopped ||
                    state == BaseService.State.Idle) -> {
                manualStopIntent = false
                exitSwitchLock()
            }
            state == BaseService.State.Suspended -> exitSwitchLock()
        }
    }

    private fun exitSwitchLock() {
        switchLockUntilMs = 0L
        mainHandler.removeCallbacks(switchLockTimeout)
    }

    private fun onSwitchLockTimeout() {
        if (currentState == BaseService.State.Connected ||
            DataStore.serviceState.connected
        ) {
            exitSwitchLock()
            return
        }
        // No reconnect inside the window: this was a real disconnect.
        // Run the content reset that was frozen, then hide normally.
        exitSwitchLock()
        resetLatencyState()
        landingIpJob?.cancel()
        landingIpJob = null
        LandingIpManager.clearCache(resetBackoff = true)
        pendingDisconnectedReset = true
        scrollState = BottomBarMotion.ScrollState()
        animateVisibilityTo(0f, animated = true)
        if (!isVisibilityAnimating()) resetDisconnectedViews()
    }

    var useExternalScrollDriver = false
        set(value) {
            if (field == value) return
            field = value
            resetScrollDriverState()
            updateHideOnScroll()
        }

    var allowShow = false
        set(value) {
            field = value
            updateHideOnScroll()
        }

    init {
        alpha = 0f
        isClickable = false
        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
            )
            if (systemNavBottomInset != bars.bottom) {
                systemNavBottomInset = bars.bottom
                applyBottomBarMarginsAndPadding()
                refreshVisibilityPosition()
            }
            insets
        }
    }

    fun isVisuallyShowing(): Boolean = visibilityProgress > 0f

    val currentVisibilityProgress: Float
        get() = visibilityProgress

    val visibilityTargetProgress: Float
        get() = targetVisibilityProgress

    fun isVisibilityAnimating(): Boolean = visibilityAnimator?.isRunning == true

    fun isConnectedAndAllowed(): Boolean = shouldShow()

    fun isScrollHiddenState(): Boolean = scrollHidden

    fun currentBottomMarginPx(): Int {
        val lp = layoutParams as? MarginLayoutParams
        return lp?.bottomMargin ?: if (bottomBarStyle == 2) 0 else (dp2px(12) + systemNavBottomInset)
    }

    fun currentNavBottomInsetPx(): Int = systemNavBottomInset

    fun applyStyleMode(style: Int) {
        val normalized = style.coerceIn(0, 2)
        bottomBarStyle = normalized
        if (!this::statusText.isInitialized) {
            if (isAttachedToWindow) initViews() else return
        }
        if (appliedStyleMode == normalized) {
            applyBottomBarMarginsAndPadding()
            updateThemeColors(force = false)
            return
        }
        appliedStyleMode = normalized
        if (normalized == 2) {
            if (statsContentContainer?.visibility != View.VISIBLE) {
                statsContentContainer?.visibility = View.VISIBLE
            }
            if (statsModernContainer?.visibility != View.GONE) {
                statsModernContainer?.visibility = View.GONE
            }
        } else {
            if (statsContentContainer?.visibility != View.GONE) {
                statsContentContainer?.visibility = View.GONE
            }
            if (statsModernContainer?.visibility != View.VISIBLE) {
                statsModernContainer?.visibility = View.VISIBLE
            }
            val isRightMode = normalized == 0
            val spaceVis = if (isRightMode) View.GONE else View.VISIBLE
            val pillVis = if (isRightMode) View.VISIBLE else View.GONE
            val rightVis = if (isRightMode) View.GONE else View.VISIBLE
            if (modernCenterSpace?.visibility != spaceVis) modernCenterSpace?.visibility = spaceVis
            if (modernLatencyPill?.visibility != pillVis) modernLatencyPill?.visibility = pillVis
            if (modernRightGroup?.visibility != rightVis) modernRightGroup?.visibility = rightVis
            statsModernContainer?.let { container ->
                val padStart = dp2px(if (isRightMode) 18 else 16)
                val padV = dp2px(if (isRightMode) 10 else 9)
                val padEnd = dp2px(if (isRightMode) 66 else 16)
                val minH = dp2px(if (isRightMode) 64 else 60)
                if (container.paddingStart != padStart || container.paddingTop != padV || container.paddingEnd != padEnd || container.paddingBottom != padV) {
                    container.setPaddingRelative(padStart, padV, padEnd, padV)
                }
                if (container.minimumHeight != minH) {
                    container.minimumHeight = minH
                }
            }
        }
        applyBottomBarMarginsAndPadding()
        updateThemeColors(force = true)
        updateStatusViews()
        refreshVisibilityPosition()
    }

    private fun applyBottomBarMarginsAndPadding() {
        val lp = layoutParams as? MarginLayoutParams
        if (bottomBarStyle == 2) {
            if (paddingLeft != 0 || paddingTop != 0 || paddingRight != 0 || paddingBottom != systemNavBottomInset) {
                setPadding(0, 0, 0, systemNavBottomInset)
            }
            if (lp != null && (lp.leftMargin != 0 || lp.rightMargin != 0 || lp.bottomMargin != 0)) {
                lp.leftMargin = 0
                lp.rightMargin = 0
                lp.bottomMargin = 0
                layoutParams = lp
            }
        } else {
            if (paddingLeft != 0 || paddingTop != 0 || paddingRight != 0 || paddingBottom != 0) {
                setPadding(0, 0, 0, 0)
            }
            val marginH = dp2px(14)
            val marginB = dp2px(12) + systemNavBottomInset
            if (lp != null && (lp.leftMargin != marginH || lp.rightMargin != marginH || lp.bottomMargin != marginB)) {
                lp.leftMargin = marginH
                lp.rightMargin = marginH
                lp.bottomMargin = marginB
                layoutParams = lp
            }
        }
    }

    private fun hiddenOffset(): Float {
        val lp = layoutParams as? MarginLayoutParams
        val bottomMargin = lp?.bottomMargin ?: 0
        return (height + bottomMargin).coerceAtLeast(0).toFloat()
    }

    override fun getBehavior(): YourBehavior {
        if (!this::behavior.isInitialized) behavior = YourBehavior()
        return behavior
    }

    inner class YourBehavior : Behavior() {

        override fun onStartNestedScroll(
            coordinatorLayout: CoordinatorLayout,
            child: BottomAppBar,
            directTarget: View,
            target: View,
            nestedScrollAxes: Int,
            type: Int,
        ): Boolean {
            if (useExternalScrollDriver) return false
            return shouldShow() &&
                nestedScrollAxes and ViewCompat.SCROLL_AXIS_VERTICAL != 0
        }

        override fun onNestedScroll(
            coordinatorLayout: CoordinatorLayout,
            child: BottomAppBar,
            target: View,
            dxConsumed: Int,
            dyConsumed: Int,
            dxUnconsumed: Int,
            dyUnconsumed: Int,
            type: Int,
            consumed: IntArray,
        ) {
            // Patch 27: do not let HideBottomViewOnScrollBehavior move the
            // bar directly. Feed the same threshold/animator used by the
            // configuration list so every scroll source behaves identically.
            // Patch 28: nested scroll carries its touch/fling type and the
            // target's top/scrollable state into the hysteresis machine.
            if (!useExternalScrollDriver) {
                handleScrollDy(
                    dy = dyConsumed,
                    touch = type == ViewCompat.TYPE_TOUCH,
                    atTop = !target.canScrollVertically(-1),
                    scrollable = target.canScrollVertically(-1) ||
                        target.canScrollVertically(1),
                )
            }
        }

        override fun onStopNestedScroll(
            coordinatorLayout: CoordinatorLayout,
            child: BottomAppBar,
            target: View,
            type: Int,
        ) {
            // The unified animator owns the final state; Behavior must not
            // slide the bar again when the nested scroll stops.
        }

        override fun slideUp(child: BottomAppBar) {
            // Disabled: StatsBar's single ValueAnimator owns translationY.
        }

        override fun slideDown(child: BottomAppBar) {
            // Disabled: StatsBar's single ValueAnimator owns translationY.
        }
    }

    override fun onDetachedFromWindow() {
        val animator = visibilityAnimator
        visibilityAnimator = null
        animationTargetProgress = null
        animator?.cancel()
        visibilityProgress = targetVisibilityProgress
        applyVisibilityProgress()
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val pendingTarget = pendingVisibilityTarget
        if (pendingTarget != null) {
            val animated = pendingVisibilityAnimated
            pendingVisibilityTarget = null
            pendingVisibilityAnimated = false
            animateVisibilityTo(pendingTarget, animated)
            return
        }
        // Layout/insets/height corrections reapply the current progress.
        // During an animation this uses the hidden offset captured when the
        // animation started from rest; the endpoint refresh corrects it.
        refreshVisibilityPosition()
    }

    private fun applyBottomBarScale() {
        val factor = UiScaleManager.bottomBarFactor()
        if (baseStatusTextSizePx > 0f) statusText.setTextSize(TypedValue.COMPLEX_UNIT_PX, baseStatusTextSizePx * factor)
        if (baseStatusTitleTextSizePx > 0f) statusTitleText.setTextSize(TypedValue.COMPLEX_UNIT_PX, baseStatusTitleTextSizePx * factor)
        if (baseStatusIpTextSizePx > 0f) statusIpText.setTextSize(TypedValue.COMPLEX_UNIT_PX, baseStatusIpTextSizePx * factor)
        if (baseTxTextSizePx > 0f) txText.setTextSize(TypedValue.COMPLEX_UNIT_PX, baseTxTextSizePx * factor)
        if (baseRxTextSizePx > 0f) rxText.setTextSize(TypedValue.COMPLEX_UNIT_PX, baseRxTextSizePx * factor)
        btnIpDetail?.scaleX = factor
        btnIpDetail?.scaleY = factor
    }

    private fun initViews() {
        if (!this::statusText.isInitialized) {
            setContentInsetsAbsolute(0, 0)
            setContentInsetsRelative(0, 0)
            originalNotchedBackground = background
            originalNotchedElevation = elevation

            statusText = findViewById(R.id.status)
            statusText.isSelected = true
            statusTitleText = findViewById(R.id.status_title)
            statusTitleText.isSelected = true
            statusIpText = findViewById(R.id.status_ip)
            statusIpText.isSelected = true
            txText = findViewById(R.id.tx)
            rxText = findViewById(R.id.rx)
            btnIpDetail = findViewById(R.id.btn_ip_detail)

            statsContentContainer = findViewById(R.id.stats_content_container)
            statsModernContainer = findViewById(R.id.stats_modern_container)
            modernIpText = findViewById(R.id.modern_ip)
            modernIpText?.isSelected = true
            modernTxText = findViewById(R.id.modern_tx)
            modernRxText = findViewById(R.id.modern_rx)
            modernCenterSpace = findViewById(R.id.modern_center_space)
            modernLatencyPill = findViewById(R.id.modern_latency_pill)
            modernRightGroup = findViewById(R.id.modern_right_group)
            modernStatusTitleText = findViewById(R.id.modern_status_title)
            modernStatusText = findViewById(R.id.modern_status)
            modernBtnRefresh = findViewById(R.id.modern_btn_refresh)

            baseStatusTextSizePx = statusText.textSize
            baseStatusTitleTextSizePx = statusTitleText.textSize
            baseStatusIpTextSizePx = statusIpText.textSize
            baseTxTextSizePx = txText.textSize
            baseRxTextSizePx = rxText.textSize
            applyBottomBarScale()
            // Patch 28: reserve title/IP row heights from the start.
            setStatusTitleVisible(false)
            setStatusIpVisible(false)

            val onCardClick = View.OnClickListener { v ->
                if (DataStore.hapticFeedback) {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                }
                if (DataStore.serviceState.connected || currentState == BaseService.State.Connected) {
                    onIpDetailClicked()
                }
            }

            val onCardLongClick = View.OnLongClickListener { v ->
                if (DataStore.hapticFeedback) {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                }
                if (!DataStore.showLandingIp) {
                    if (DataStore.serviceState.connected || currentState == BaseService.State.Connected) {
                        retestLatencyInPlace()
                    }
                    return@OnLongClickListener true
                }
                val cached = cachedActiveLandingIp()
                val activity = context as? Activity
                if (activity != null) {
                    if (cached != null) {
                        LandingIpBottomSheet.show(activity, cached) {
                            if (DataStore.showLandingIp) {
                                if (LandingIpManager.getCachedInfo(expectedProfileId = DataStore.selectedProxy) != null) {
                                    updateStatusViews()
                                } else {
                                    refreshLandingIp(forceRefresh = true)
                                }
                            }
                        }
                    } else {
                        Toast.makeText(activity, activity.getString(R.string.landing_ip_querying), Toast.LENGTH_SHORT).show()
                        refreshLandingIp(forceRefresh = true)
                        retestLatencyInPlace()
                    }
                }
                true
            }

            super.setOnClickListener(onCardClick)
            super.setOnLongClickListener(onCardLongClick)
            val container = findViewById<View>(R.id.stats_content_container)
            container?.setOnClickListener(onCardClick)
            container?.setOnLongClickListener(onCardLongClick)
            statusIpText.setOnClickListener(onCardClick)
            statusIpText.setOnLongClickListener(onCardLongClick)
            statusText.setOnClickListener(onCardClick)
            statusText.setOnLongClickListener(onCardLongClick)
            statusTitleText.setOnClickListener(onCardClick)
            statusTitleText.setOnLongClickListener(onCardLongClick)
            txText.setOnClickListener(onCardClick)
            txText.setOnLongClickListener(onCardLongClick)
            rxText.setOnClickListener(onCardClick)
            rxText.setOnLongClickListener(onCardLongClick)
            btnIpDetail?.setOnClickListener(onCardClick)
            btnIpDetail?.setOnLongClickListener(onCardLongClick)

            listOfNotNull(
                statsModernContainer,
                modernIpText,
                modernTxText,
                modernRxText,
                modernLatencyPill,
                modernRightGroup,
                modernStatusTitleText,
                modernStatusText,
                modernBtnRefresh,
            ).forEach { v ->
                v.setOnClickListener(onCardClick)
                v.setOnLongClickListener(onCardLongClick)
            }
            applyStyleMode(2)
        }
    }

    fun updateThemeColors(force: Boolean = false) {
        if (!this::statusText.isInitialized) return
        val currentContext = context ?: return
        val isBlack = Theme.isBlackTheme(currentContext)
        val isNight = Theme.usingNightMode(currentContext)
        val isWhite = Theme.isWhiteTheme(currentContext)
        val isLightGray = Theme.isLightGrayTheme(currentContext)
        val primaryAttr = if (bottomBarStyle == 2) currentContext.getColorAttr(R.attr.colorPrimary) else 0
        val sig = "$bottomBarStyle|$isBlack|$isNight|$isWhite|$isLightGray|$primaryAttr"
        if (!force && sig == lastThemeSignature &&
            (if (bottomBarStyle == 2) originalNotchedBackground == null || background === originalNotchedBackground else background === modernCardDrawable)
        ) {
            return
        }
        lastThemeSignature = sig

        if (bottomBarStyle == 2) {
            originalNotchedBackground?.let { orig ->
                if (background !== orig) background = orig
            }
            outlineProvider = ViewOutlineProvider.BOUNDS
            clipToOutline = false
            elevation = originalNotchedElevation
            if (isBlack) {
                backgroundTintList = ColorStateList.valueOf(Color.BLACK)
            } else if (isWhite) {
                backgroundTintList = ColorStateList.valueOf(Color.WHITE)
            } else if (isLightGray) {
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#F5F5F7"))
            }
            val effectiveBgColor = backgroundTintList?.defaultColor
                ?: primaryAttr

            val isLightBg = ColorUtils.calculateLuminance(effectiveBgColor) > 0.45

            if (isLightBg) {
                val primaryTextColor = Color.parseColor("#1E293B")
                val secondaryTextColor = Color.parseColor("#64748B")
                txText.setTextColor(secondaryTextColor)
                rxText.setTextColor(secondaryTextColor)
                statusIpText.setTextColor(primaryTextColor)
                statusTitleText.setTextColor(secondaryTextColor)
                statusText.setTextColor(primaryTextColor)
                (btnIpDetail as? ImageView)?.imageTintList = ColorStateList.valueOf(primaryTextColor)
            } else {
                val primaryTextColor = Color.WHITE
                val secondaryTextColor = Color.parseColor("#CCFFFFFF")
                txText.setTextColor(secondaryTextColor)
                rxText.setTextColor(secondaryTextColor)
                statusIpText.setTextColor(primaryTextColor)
                statusTitleText.setTextColor(secondaryTextColor)
                statusText.setTextColor(primaryTextColor)
                (btnIpDetail as? ImageView)?.imageTintList = ColorStateList.valueOf(primaryTextColor)
            }
        } else {
            val isDark = isBlack || isNight
            val surfaceColor = when {
                isBlack -> Color.parseColor("#141416")
                isNight -> Color.parseColor("#1E1E22")
                else -> Color.WHITE
            }
            val strokeColor = if (isDark) Color.parseColor("#24FFFFFF") else Color.parseColor("#16000000")
            val primaryColor = if (isDark) Color.parseColor("#F3F4F6") else Color.parseColor("#121216")
            val secondaryColor = if (isDark) Color.parseColor("#9CA3AF") else Color.parseColor("#6E6E77")
            val emeraldText = if (isDark) Color.parseColor("#34D399") else Color.parseColor("#10A37F")
            val pillBg = if (isDark) Color.parseColor("#2210A37F") else Color.parseColor("#EEF8F4")

            if (originalNotchedBackground == null) {
                originalNotchedBackground = background
            }
            backgroundTintList = null
            val radiusPx = dp2px(if (bottomBarStyle == 0) 33 else 24).toFloat()
            val strokePx = (0.9f * resources.displayMetrics.density).toInt().coerceAtLeast(1)
            val cardDrawable = (modernCardDrawable ?: GradientDrawable().also { modernCardDrawable = it }).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(surfaceColor)
                setStroke(strokePx, strokeColor)
            }
            if (background !== cardDrawable) {
                background = cardDrawable
            } else {
                cardDrawable.invalidateSelf()
            }
            val targetElev = dp2px(6).toFloat()
            if (elevation != targetElev) elevation = targetElev

            modernIpText?.setTextColor(primaryColor)
            modernTxText?.setTextColor(secondaryColor)
            modernRxText?.setTextColor(secondaryColor)
            modernStatusTitleText?.setTextColor(secondaryColor)
            modernStatusText?.setTextColor(emeraldText)
            (modernBtnRefresh as? ImageView)?.imageTintList = ColorStateList.valueOf(secondaryColor)

            modernLatencyPill?.apply {
                setTextColor(emeraldText)
                val pillDrawable = (modernPillDrawable ?: GradientDrawable().also { modernPillDrawable = it }).apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp2px(15).toFloat()
                    setColor(pillBg)
                }
                if (background !== pillDrawable) {
                    background = pillDrawable
                } else {
                    pillDrawable.invalidateSelf()
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        initViews()
        updateThemeColors()
        // Patch 27: CoordinatorLayout otherwise instantiates
        // BottomAppBar.Behavior from the default-behavior annotation,
        // bypassing YourBehavior's disabled slide/hide-on-scroll.
        val lp = layoutParams as? CoordinatorLayout.LayoutParams
        if (lp != null && lp.behavior !== getBehavior()) {
            lp.behavior = getBehavior()
            layoutParams = lp
        }
        hideOnScroll = false
        refreshVisibilityPosition()
    }

    fun onIpDetailClicked() {
        if (!DataStore.serviceState.connected && currentState != BaseService.State.Connected) return
        if (currentState != BaseService.State.Connected && DataStore.serviceState.connected) {
            currentState = BaseService.State.Connected
        }
        // 就地刷新：开启“显示落地 IP”时同步刷新落地 IP 与握手延迟；关闭时仅重新测试握手延迟
        if (DataStore.showLandingIp) {
            (btnIpDetail as? android.widget.ImageView)?.apply {
                animate().rotationBy(360f).setDuration(400).start()
            }
            (modernBtnRefresh as? android.widget.ImageView)?.apply {
                animate().rotationBy(360f).setDuration(400).start()
            }
            statusIpText.text = context.getString(R.string.landing_ip_querying)
            setStatusIpVisible(true)
            modernIpText?.text = context.getString(R.string.landing_ip_querying)
            refreshLandingIp(forceRefresh = true)
        } else {
            (modernBtnRefresh as? android.widget.ImageView)?.apply {
                animate().rotationBy(360f).setDuration(400).start()
            }
            btnIpDetail?.visibility = View.GONE
            setStatusIpVisible(false)
        }
        retestLatencyInPlace()
    }

    fun retestLatencyInPlace() {
        testConnection(silent = false)
    }

    override fun setOnClickListener(l: OnClickListener?) {
        initViews()
        super.setOnClickListener(l)
    }

    private fun setStatus(text: CharSequence) {
        initViews()
        statusText.text = text
        TooltipCompat.setTooltipText(this, text)
    }

    // Patch 28: fixed geometry. status_title/status_ip used to flip
    // GONE<->VISIBLE during a switch, changing the bar height (and with it
    // hiddenOffset, the FAB delta and the anchor) twice per switch. The
    // title row is now always reserved (INVISIBLE when empty); the IP row
    // is reserved whenever the landing-IP switch is on and only collapses
    // when that switch is off, so height depends on the switch alone.
    private fun setStatusTitleVisible(visible: Boolean) {
        statusTitleText.visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }

    private fun setStatusIpVisible(visible: Boolean) {
        statusIpText.visibility = when {
            visible && DataStore.showLandingIp -> View.VISIBLE
            DataStore.showLandingIp -> View.INVISIBLE
            else -> View.GONE
        }
    }

    private fun updateHideOnScroll() {
        // Patch 27: BottomAppBar's own hide-on-scroll translation is always
        // disabled. Scroll input is routed to handleScrollDy instead.
        if (hideOnScroll) hideOnScroll = false
    }

    private fun shouldShow(): Boolean {
        return allowShow && currentState == BaseService.State.Connected
    }

    private fun resetScrollDriverState() {
        scrollState = scrollState.copy(accumulatedPx = 0, lockUntilMs = 0L)
    }

    fun onListScrolled(dy: Int, touch: Boolean, atTop: Boolean, scrollable: Boolean) {
        if (!useExternalScrollDriver) return
        handleScrollDy(dy, touch, atTop, scrollable)
    }

    private fun handleScrollDy(dy: Int, touch: Boolean, atTop: Boolean, scrollable: Boolean) {
        if (!shouldShow()) return
        val result = BottomBarMotion.onScroll(
            state = scrollState,
            dyPx = dy,
            touch = touch,
            atTop = atTop,
            scrollable = scrollable,
            nowMs = android.os.SystemClock.elapsedRealtime(),
            hideThresholdPx = dpToPx(BottomBarMotion.SCROLL_HIDE_THRESHOLD_DP),
            showThresholdPx = dpToPx(BottomBarMotion.SCROLL_SHOW_THRESHOLD_DP),
            flingShowThresholdPx = dpToPx(BottomBarMotion.SCROLL_FLING_SHOW_THRESHOLD_DP),
            breakLockPx = dpToPx(BottomBarMotion.SCROLL_BREAK_LOCK_DP),
        )
        scrollState = result.state
        if (result.toggled) {
            animateVisibilityTo(if (scrollState.hidden) 0f else 1f, animated = true)
        } else if ((!scrollable || atTop) && targetVisibilityProgress != 1f) {
            // Short list / at top while the bar was heading hidden for
            // another reason: settle shown, never strand it hidden.
            animateVisibilityTo(1f, animated = true)
        }
    }

    fun syncMainControls(
        showControls: Boolean,
        state: BaseService.State,
        showWhenConnected: Boolean,
        animate: Boolean,
    ) {
        runOnUi {
            updateSwitchLock(state)
            currentState = state
            allowShow = showControls
            updateHideOnScroll()
            val locked = isSwitchLocked()
            if (!locked &&
                (state == BaseService.State.Idle ||
                    state == BaseService.State.Stopped ||
                    state == BaseService.State.Suspended)
            ) {
                // A later connection starts from the shown state again.
                // Inside the switch lock the scroll state is kept as-is so
                // the bar returns exactly where it was after the switch.
                scrollState = BottomBarMotion.ScrollState()
            }
            val target = BottomBarMotion.targetProgress(
                showControls = showControls,
                state = state,
                showWhenConnected = showWhenConnected,
                scrollHidden = scrollHidden,
                switchLocked = locked,
            )
            if (target == null) {
                // Connecting/Stopping (including reload while connected)
                // and the switch-lock window's intermediate Stopped/Idle:
                // hold the current target. An already-running animation
                // continues to that same target; no hide/show cycle starts.
                refreshVisibilityPosition()
            } else {
                animateVisibilityTo(target, animate)
            }
        }
    }

    private fun animateVisibilityTo(target: Float, animated: Boolean) {
        val normalizedTarget = target.coerceIn(0f, 1f)
        targetVisibilityProgress = normalizedTarget
        if (!isLaidOut || height == 0) {
            pendingVisibilityTarget = normalizedTarget
            pendingVisibilityAnimated = animated
            applyVisibilityProgress()
            onVisualBoundsChanged?.invoke()
            return
        }
        pendingVisibilityTarget = null
        pendingVisibilityAnimated = false

        val runningAnimator = visibilityAnimator?.takeIf { it.isRunning }
        if (runningAnimator != null && animationTargetProgress == normalizedTarget) {
            // Already travelling to this exact target; keep the curve.
            return
        }

        cancelCompetingAnimations()
        if (!animated || visibilityProgress == normalizedTarget) {
            val oldAnimator = visibilityAnimator
            visibilityAnimator = null
            animationTargetProgress = null
            oldAnimator?.cancel()
            visibilityProgress = normalizedTarget
            applyVisibilityProgress()
            onVisualBoundsChanged?.invoke()
            if (normalizedTarget == 0f) resetDisconnectedViews()
            return
        }

        val wasAnimating = runningAnimator != null
        if (!wasAnimating) {
            // Capture geometry only when starting from rest. Reversing in
            // mid-flight keeps the same hidden offset, so neither the bar
            // nor the FAB jumps; the endpoint refresh applies corrections.
            animationHiddenOffsetPx = hiddenOffset()
        }
        val oldAnimator = visibilityAnimator
        visibilityAnimator = null
        animationTargetProgress = null
        oldAnimator?.cancel()

        val animator = ValueAnimator.ofFloat(visibilityProgress, normalizedTarget).apply {
            duration = BottomBarMotion.durationMs(visibilityProgress, normalizedTarget)
            // FastOutSlowIn, matching the Material bottom-bar slide curve
            // used by NekoBox, with no spring, overshoot, fade or scale.
            interpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
            addUpdateListener { animation ->
                visibilityProgress = animation.animatedValue as Float
                applyVisibilityProgress()
                onVisualBoundsChanged?.invoke()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (visibilityAnimator !== animation) return
                    visibilityAnimator = null
                    animationTargetProgress = null
                    visibilityProgress = normalizedTarget
                    applyVisibilityProgress()
                    onVisualBoundsChanged?.invoke()
                    if (normalizedTarget == 0f) resetDisconnectedViews()
                }

                override fun onAnimationCancel(animation: Animator) {
                    if (visibilityAnimator === animation) {
                        visibilityAnimator = null
                        animationTargetProgress = null
                    }
                }
            })
        }
        visibilityAnimator = animator
        animationTargetProgress = normalizedTarget
        applyVisibilityProgress()
        onVisualBoundsChanged?.invoke()
        animator.start()
    }

    private fun applyVisibilityProgress() {
        val hiddenOffset = if (visibilityAnimator?.isRunning == true) {
            animationHiddenOffsetPx
        } else {
            hiddenOffset()
        }
        translationY = BottomBarMotion.barTranslationY(
            visibilityProgress,
            hiddenOffset,
        )
        // Opaque while any part is sliding, like NekoBox's BottomAppBar
        // slide; alpha only turns off at the fully hidden endpoint.
        alpha = if (visibilityProgress > 0f) 1f else 0f
        isClickable = targetVisibilityProgress == 1f && visibilityProgress > 0f
        if (scaleX != 1f) scaleX = 1f
        if (scaleY != 1f) scaleY = 1f
    }

    private fun refreshVisibilityPosition() {
        applyVisibilityProgress()
        onVisualBoundsChanged?.invoke()
    }

    private fun cancelCompetingAnimations() {
        animate().setListener(null).withEndAction(null).cancel()
        (getTag(R.id.motion_tag_spring_ty) as? androidx.dynamicanimation.animation.SpringAnimation)?.cancel()
        (getTag(R.id.motion_tag_spring_x) as? androidx.dynamicanimation.animation.SpringAnimation)?.cancel()
        (getTag(R.id.motion_tag_spring_y) as? androidx.dynamicanimation.animation.SpringAnimation)?.cancel()
    }

    private var lastMeasuredLatency: Int = -1
    private var lastMeasureTime: Long = 0L
    private var lastSilentTestStartTime: Long = 0L
    private var lastSilentTestFailTime: Long = 0L
    private var deferredLatencyCheck = false
    private var deferredLandingIpRefresh = false
    private var activeLandingIpIsAuto = false
    private var activeLatencyIsSilent = false
    private var isTestingRealLatency = false
    private var activeLatencyJob: Job? = null
    private var latencyTestSeq: Int = 0

    fun resetAutoTestBackoff() {
        // Patch 28: only the failure backoff resets on a profile change.
        // The silent-test start time is the shared cooldown that dedupes
        // the selector / PROFILE_ID / Connected triggers into one test
        // (and one latency text update) per switch, so it must survive.
        lastSilentTestFailTime = 0L
    }

    private fun resetLatencyState() {
        lastMeasuredLatency = -1
        lastMeasureTime = 0L
        lastSilentTestStartTime = 0L
        lastSilentTestFailTime = 0L
        isTestingRealLatency = false
        activeLatencyIsSilent = false
        deferredLatencyCheck = false
        latencyTestSeq++
        activeLatencyJob?.cancel()
        activeLatencyJob = null
    }

    private fun formatStatus(latency: Int = lastMeasuredLatency): String {
        val isHttps = DataStore.connectionTestURL.startsWith("https://")
        val handshakeType = if (isHttps) "HTTPS" else "HTTP"
        return if (latency > 0) app.getString(R.string.status_handshake_latency_ms, handshakeType, latency) else app.getString(R.string.vpn_connected)
    }

    private fun cachedActiveLandingIp() = DataStore.currentProfile.takeIf {
        DataStore.serviceState.connected && it == DataStore.selectedProxy && it > 0L
    }?.let { LandingIpManager.getCachedInfo(expectedProfileId = it) }

    private fun updateStatusViews(latency: Int = lastMeasuredLatency, customStatus: CharSequence? = null) {
        runOnUi {
            // Patch 28: inside the switch lock the old latency/IP text is
            // frozen until the new result replaces it in one update; the
            // intermediate Stopping/Stopped states must not blank it.
            if (isSwitchLocked() && currentState != BaseService.State.Connected) {
                return@runOnUi
            }
            initViews()
            if (currentState == BaseService.State.Connected || DataStore.serviceState.connected) {
                val cached = cachedActiveLandingIp()
                if (DataStore.showLandingIp && cached != null && cached.ip.isNotBlank()) {
                    statusIpText.text = "${cached.countryFlag} ${cached.countryCode} ${cached.ip}"
                    setStatusIpVisible(true)
                } else if (DataStore.showLandingIp && LandingIpManager.isCurrentlyQuerying()) {
                    statusIpText.text = context.getString(R.string.landing_ip_querying)
                    setStatusIpVisible(true)
                } else if (DataStore.showLandingIp) {
                    statusIpText.text = LandingIpManager.getProfileFallbackDisplay(DataStore.selectedProxy)
                    setStatusIpVisible(true)
                } else {
                    setStatusIpVisible(false)
                }

                val isHttps = DataStore.connectionTestURL.startsWith("https://", ignoreCase = true)
                val handshakeType = if (isHttps) "HTTPS" else "HTTP"

                if (customStatus != null) {
                    statusTitleText.text = app.getString(R.string.status_handshake_latency, handshakeType)
                    setStatusTitleVisible(true)
                    statusText.text = customStatus
                } else if (isTestingRealLatency) {
                    statusTitleText.text = app.getString(R.string.status_handshake_latency, handshakeType)
                    setStatusTitleVisible(true)
                    statusText.text = context.getString(R.string.connection_test_testing)
                } else if (latency > 0) {
                    statusTitleText.text = app.getString(R.string.status_handshake_latency, handshakeType)
                    setStatusTitleVisible(true)
                    statusText.text = "${latency}ms"
                } else {
                    setStatusTitleVisible(false)
                    statusText.text = app.getString(R.string.vpn_connected)
                }
            } else {
                setStatusTitleVisible(false)
                setStatusIpVisible(false)
                statusText.text = customStatus ?: context.getText(
                    when (currentState) {
                        BaseService.State.Connecting -> R.string.connecting
                        BaseService.State.Stopping -> R.string.stopping
                        BaseService.State.Suspended -> R.string.service_suspended
                        else -> R.string.not_connected
                    }
                )
            }
            // 同步更新悬浮一体底栏文本
            val modernIp = if (currentState == BaseService.State.Connected || DataStore.serviceState.connected) {
                val cached = cachedActiveLandingIp()
                when {
                    DataStore.showLandingIp && cached != null && cached.ip.isNotBlank() ->
                        "${cached.countryFlag} ${cached.countryCode} ${cached.ip}"
                    DataStore.showLandingIp && LandingIpManager.isCurrentlyQuerying() ->
                        context.getString(R.string.landing_ip_querying)
                    DataStore.showLandingIp ->
                        LandingIpManager.getProfileFallbackDisplay(DataStore.selectedProxy)
                    else -> app.getString(R.string.vpn_connected)
                }
            } else {
                app.getString(R.string.not_connected)
            }
            modernIpText?.text = modernIp

            val isHttps = DataStore.connectionTestURL.startsWith("https://", ignoreCase = true)
            val handshakeType = if (isHttps) "HTTPS" else "HTTP"
            modernStatusTitleText?.text = app.getString(R.string.status_protocol_latency, handshakeType)

            val latencyBadgeText = when {
                customStatus != null -> customStatus.toString()
                isTestingRealLatency -> context.getString(R.string.connection_test_testing)
                latency > 0 -> "$latency ms"
                else -> app.getString(R.string.vpn_connected)
            }
            modernLatencyPill?.text = latencyBadgeText
            modernStatusText?.text = latencyBadgeText

            TooltipCompat.setTooltipText(this, statusText.text)
        }
    }

    fun pauseBackgroundChecks() {
        runOnUi {
            if (activeLandingIpIsAuto && landingIpJob?.isActive == true) {
                landingIpJob?.cancel()
                landingIpJob = null
                activeLandingIpIsAuto = false
                deferredLandingIpRefresh = true
            }
            if (activeLatencyIsSilent && activeLatencyJob?.isActive == true) {
                activeLatencyJob?.cancel()
                activeLatencyJob = null
                activeLatencyIsSilent = false
                isTestingRealLatency = false
                latencyTestSeq++
                // The cancelled probe never finished, so do not let the shared
                // silent cooldown swallow the resync on return.
                lastSilentTestStartTime = 0L
                deferredLatencyCheck = true
            }
        }
    }

    fun resetForPendingSwitch() {
        runOnUi {
            // Patch 28: keep the frozen latency/IP text through the switch;
            // only the stale landing-IP job is dropped.
            if (isSwitchLocked()) return@runOnUi
            landingIpJob?.cancel()
            landingIpJob = null
            activeLandingIpIsAuto = false
            deferredLandingIpRefresh = false
            if (lastMeasuredLatency <= 0) updateStatusViews()
        }
    }

    fun refreshDisplay() {
        runOnUi {
            if (!DataStore.showLandingIp) {
                landingIpJob?.cancel()
                landingIpJob = null
                activeLandingIpIsAuto = false
                deferredLandingIpRefresh = false
            }
            updateThemeColors()
            if (currentState == BaseService.State.Connected || DataStore.serviceState.connected) {
                if (currentState != BaseService.State.Connected) {
                    currentState = BaseService.State.Connected
                }
                btnIpDetail?.visibility = if (DataStore.showLandingIp) View.VISIBLE else View.GONE
                updateStatusViews()
                val activity = context as? MainActivity
                val isStarted = activity == null || activity.isActivityStarted || activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                if (!isStarted) {
                    if (DataStore.showLandingIp && LandingIpManager.getCachedInfo(expectedProfileId = DataStore.selectedProxy) == null) {
                        deferredLandingIpRefresh = true
                    }
                    if (lastMeasuredLatency <= 0) {
                        deferredLatencyCheck = true
                    }
                    return@runOnUi
                }
                if (DataStore.showLandingIp && (deferredLandingIpRefresh || LandingIpManager.getCachedInfo(expectedProfileId = DataStore.selectedProxy) == null)) {
                    refreshLandingIp(forceRefresh = false, isAutoRefresh = true)
                }
                if (deferredLatencyCheck || lastMeasuredLatency <= 0) {
                    deferredLatencyCheck = false
                    testConnection(silent = true)
                }
            }
        }
    }

    private fun resetDisconnectedViews() {
        if (!pendingDisconnectedReset) return
        // Patch 28: never clear frozen switch content at a hide endpoint.
        if (isSwitchLocked()) return
        pendingDisconnectedReset = false
        if (currentState != BaseService.State.Connected && !DataStore.serviceState.connected) {
            btnIpDetail?.visibility = View.GONE
            updateSpeed(0, 0)
            updateStatusViews()
        }
    }

    fun changeState(state: BaseService.State) {
        runOnUi {
            updateSwitchLock(state)
            currentState = state
            updateHideOnScroll()
            if (state == BaseService.State.Connected) {
                pendingDisconnectedReset = false
                btnIpDetail?.visibility = if (DataStore.showLandingIp) View.VISIBLE else View.GONE
                updateStatusViews()
                if (DataStore.showLandingIp) {
                    refreshLandingIp(forceRefresh = false, isAutoRefresh = true)
                }
                testConnection(silent = true)
            } else if (isSwitchLocked()) {
                // Patch 28: reload/switch intermediate state. Freeze the
                // latency/IP content (no reset, no cache clear) until
                // Connected replaces it or the lock timeout disconnects.
                pendingDisconnectedReset = false
            } else {
                resetLatencyState()
                landingIpJob?.cancel()
                landingIpJob = null
                activeLandingIpIsAuto = false
                deferredLandingIpRefresh = false
                LandingIpManager.clearCache(resetBackoff = true)
                pendingDisconnectedReset = true
                val isVisiblyOnScreen = isLaidOut && visibilityProgress > 0f
                if (!isVisiblyOnScreen && !isVisibilityAnimating()) {
                    resetDisconnectedViews()
                }
            }
        }
    }

    fun refreshLandingIp(forceRefresh: Boolean = false, isAutoRefresh: Boolean = false) {
        runOnUi {
            // Patch 28: no IP text churn inside the switch lock, and an
            // auto refresh never restarts a query already in flight
            // (selector/PROFILE_ID/Connected triggers dedupe to one).
            if (isSwitchLocked() && currentState != BaseService.State.Connected) {
                return@runOnUi
            }
            if (isAutoRefresh && landingIpJob?.isActive == true) return@runOnUi
            if (currentState != BaseService.State.Connected && !DataStore.serviceState.connected) return@runOnUi
            if (!DataStore.showLandingIp) {
                landingIpJob?.cancel()
                landingIpJob = null
                activeLandingIpIsAuto = false
                deferredLandingIpRefresh = false
                btnIpDetail?.visibility = View.GONE
                setStatusIpVisible(false)
                updateStatusViews()
                return@runOnUi
            }
            val activity = context as? MainActivity
            if (isAutoRefresh && activity != null && !activity.isActivityStarted && !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                deferredLandingIpRefresh = true
                if (activeLandingIpIsAuto) {
                    landingIpJob?.cancel()
                    landingIpJob = null
                    activeLandingIpIsAuto = false
                }
                return@runOnUi
            }
            val currentProfile = DataStore.selectedProxy
            val cached = LandingIpManager.getCachedInfo(expectedProfileId = currentProfile)
            if (!forceRefresh && cached != null) {
                deferredLandingIpRefresh = false
                btnIpDetail?.visibility = View.VISIBLE
                updateStatusViews()
                return@runOnUi
            }
            if (!forceRefresh && landingIpJob?.isActive == true) {
                return@runOnUi
            }

            deferredLandingIpRefresh = false
            if (forceRefresh) {
                LandingIpManager.clearCache(resetBackoff = true)
            }
            btnIpDetail?.visibility = View.VISIBLE
            if (forceRefresh || cached == null) {
                val queryingText = context.getString(R.string.landing_ip_querying)
                statusIpText.text = queryingText
                setStatusIpVisible(true)
                modernIpText?.text = queryingText
            }

            landingIpJob?.cancel()
            activeLandingIpIsAuto = isAutoRefresh
            val scope = activity?.lifecycleScope ?: CoroutineScope(Dispatchers.Main)
            landingIpJob = scope.launch {
                if (forceRefresh && isAutoRefresh) {
                    delay(AUTO_LANDING_IP_DEBOUNCE_MS)
                }
                if (currentState != BaseService.State.Connected && !DataStore.serviceState.connected) return@launch
                if (!DataStore.showLandingIp) return@launch
                val profileForQuery = DataStore.currentProfile
                if (profileForQuery <= 0L || profileForQuery != DataStore.selectedProxy) return@launch
                val result = LandingIpManager.queryLandingIp(
                    profileId = profileForQuery,
                    forceRefresh = forceRefresh,
                    isAutoRefresh = isAutoRefresh,
                ) { intermediateInfo ->
                    runOnUi {
                        if (DataStore.serviceState.connected && DataStore.showLandingIp &&
                            profileForQuery == DataStore.currentProfile && profileForQuery == DataStore.selectedProxy
                        ) {
                            val display = "${intermediateInfo.countryFlag} ${intermediateInfo.countryCode} ${intermediateInfo.ip}"
                            statusIpText.text = display
                            setStatusIpVisible(true)
                            modernIpText?.text = display
                        }
                    }
                }
                if (!DataStore.serviceState.connected || profileForQuery != DataStore.currentProfile ||
                    profileForQuery != DataStore.selectedProxy
                ) return@launch
                if (!DataStore.showLandingIp) {
                    btnIpDetail?.visibility = View.GONE
                    setStatusIpVisible(false)
                    updateStatusViews()
                    return@launch
                }

                result.onSuccess {
                    btnIpDetail?.visibility = View.VISIBLE
                    updateStatusViews()
                }.onFailure { err ->
                    if (err is CancellationException ||
                        err.message == "Landing IP query superseded" ||
                        err.message == "Landing IP query already in progress" ||
                        err.message == "Landing IP auto-refresh in backoff"
                    ) {
                        return@launch
                    }
                    Logs.w(err)
                    btnIpDetail?.visibility = View.VISIBLE
                    updateStatusViews()
                }
                if (result.isSuccess && lastMeasuredLatency <= 0 && !isTestingRealLatency) {
                    testConnection(silent = true)
                }
            }
        }
    }

    @SuppressLint("SetTextI18n")
    fun updateSpeed(txRate: Long, rxRate: Long) {
        runOnUi {
            val txFormatted = context.getString(
                R.string.speed, Formatter.formatFileSize(context, txRate)
            )
            val rxFormatted = context.getString(
                R.string.speed, Formatter.formatFileSize(context, rxRate)
            )
            txText.text = "▲ $txFormatted"
            rxText.text = "▼ $rxFormatted"
            modernTxText?.text = "↑ $txFormatted"
            modernRxText?.text = "↓ $rxFormatted"
        }
    }

    fun testConnection(silent: Boolean = false) {
        runOnUi {
            val activity = context as? MainActivity ?: return@runOnUi
            if (currentState != BaseService.State.Connected && !DataStore.serviceState.connected) return@runOnUi
            if (currentState != BaseService.State.Connected && DataStore.serviceState.connected) {
                currentState = BaseService.State.Connected
            }

            val now = android.os.SystemClock.elapsedRealtime()

            // 自动静默检测时避免并发重复请求与失败风暴；用户主动点击（silent = false）时总是立即重测并显示“正在测试…”
            if (silent) {
                // Patch 53: silent checks are deferred while the activity is
                // stopped and resynced by refreshDisplay() on the way back.
                if (!activity.isActivityStarted && !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    deferredLatencyCheck = true
                    return@runOnUi
                }
                deferredLatencyCheck = false
                if (isTestingRealLatency) {
                    return@runOnUi
                }
                if (lastSilentTestFailTime > 0L && now - lastSilentTestFailTime < SILENT_TEST_FAILURE_BACKOFF_MS) {
                    return@runOnUi
                }
                // Patch 28: shared cooldown for every silent trigger,
                // regardless of whether a latency is already shown. With
                // the frozen old latency this makes a switch update the
                // text exactly once, when the new result lands.
                if (lastSilentTestStartTime > 0L &&
                    now - lastSilentTestStartTime < SILENT_TEST_COOLDOWN_MS
                ) {
                    return@runOnUi
                }
                lastSilentTestStartTime = now
            } else {
                deferredLatencyCheck = false
                lastSilentTestFailTime = 0L
                activeLatencyJob?.cancel()
            }

            val seq = ++latencyTestSeq
            isTestingRealLatency = true
            activeLatencyIsSilent = silent
            if (!silent || lastMeasuredLatency <= 0) {
                updateStatusViews(customStatus = app.getText(R.string.connection_test_testing))
            }

            val scope = activity.lifecycleScope
            activeLatencyJob = scope.launch(Dispatchers.IO) {
                try {
                    val elapsed = activity.urlTest()
                    withContext(Dispatchers.Main) {
                        if (seq != latencyTestSeq) return@withContext
                        isTestingRealLatency = false
                        if (currentState != BaseService.State.Connected && !DataStore.serviceState.connected) return@withContext
                        if (elapsed > 0) {
                            lastMeasuredLatency = elapsed
                            lastMeasureTime = android.os.SystemClock.elapsedRealtime()
                            lastSilentTestFailTime = 0L
                            LandingIpManager.updateCachedDuration(elapsed.toLong())
                            updateStatusViews(elapsed)
                        } else {
                            lastSilentTestFailTime = android.os.SystemClock.elapsedRealtime()
                            if (!silent || lastMeasuredLatency <= 0) {
                                lastMeasuredLatency = -1
                                updateStatusViews(customStatus = app.getText(R.string.connection_test_fail))
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    withContext(Dispatchers.Main) {
                        if (seq != latencyTestSeq) return@withContext
                        isTestingRealLatency = false
                        if (currentState != BaseService.State.Connected && !DataStore.serviceState.connected) return@withContext
                        lastSilentTestFailTime = android.os.SystemClock.elapsedRealtime()
                        Logs.w("testConnection error: $e")
                        if (!silent || lastMeasuredLatency <= 0) {
                            lastMeasuredLatency = -1
                            updateStatusViews(customStatus = app.getText(R.string.connection_test_fail))
                            if (!silent) {
                                activity.snackbar(
                                    app.getString(
                                        R.string.connection_test_error, e.readableMessage
                                    )
                                ).show()
                            }
                        }
                    }
                }
            }
        }
    }

}
