package com.metawiz.securedot.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.view.*
import android.view.WindowManager.LayoutParams
import android.widget.*
import com.metawiz.securedot.audio.HumanVoiceAlertPlayer
import com.metawiz.securedot.data.Protection
import com.metawiz.securedot.ui.components.DotState
import com.metawiz.securedot.ui.components.SecureDotView
import com.metawiz.securedot.ui.components.dialCyberHelpline
import com.metawiz.securedot.ui.strings.LocalizedStrings
import kotlin.math.abs
import kotlin.math.roundToInt

/** Only small, non-focusable accessibility windows. No touch interception outside each view. */
class OverlayController(private val service: AccessibilityService, private val voice: HumanVoiceAlertPlayer) {
    private val wm = requireNotNull(service.getSystemService(WindowManager::class.java))
    private var lang = "en"
    private var dark = false
    private val ink get() = if (dark) Color.WHITE else Color.rgb(20,20,23)
    private val paper get() = if (dark) Color.rgb(30,31,36) else Color.rgb(250,249,246)
    private var orb: SecureDotView? = null
    private var panel: View? = null
    private var current: Warning<Rect>? = null
    private var busy = false
    private var expanded = false
    private var dismissed: String? = null
    private var until = 0L
    private val position = service.getSharedPreferences("dot_position", 0)
    private var right = position.getBoolean("right", true)
    private var dock = position.getFloat("height", .42f).coerceIn(0f, 1f)
    private var snap: ValueAnimator? = null
    private var touching = false
    private var largeText = false
    private var resize: ((Boolean) -> Unit)? = null
    private val minimize = Runnable {
        if (!expanded && !touching && state == DotState.IDLE) resize?.invoke(true)
    }

    private fun scheduleSize() {
        val dot = orb ?: return
        dot.removeCallbacks(minimize)
        if (touching) return
        if (expanded || state != DotState.IDLE) resize?.invoke(false)
        else dot.postDelayed(minimize, 4500L)
    }

    private var ambient = DotState.IDLE
    private var mode = Protection.OFF
    private val state get() = when {
        current != null || ambient == DotState.DANGER -> DotState.DANGER
        busy -> DotState.ANALYZING
        else -> ambient
    }

    private fun dockBackground() = GradientDrawable().apply {
        val r = dp(32).toFloat()
        val l = if (right) r else 0f
        val end = if (right) 0f else r
        cornerRadii = floatArrayOf(l, l, end, end, end, end, l, l)
        setColor(if (dark) 0xDE172520.toInt() else 0xE8FFFFFF.toInt())
        setStroke(dp(1), (this@OverlayController.state.tint and 0x00FFFFFF) or 0x66000000)
    }
    private fun dp(n: Int) = (n * service.resources.displayMetrics.density).roundToInt()
    private fun words(en: String, hi: String, mr: String) = when (lang) { "hi" -> hi; "mr" -> mr; else -> en }

    @Suppress("DEPRECATION")
    private fun viewport(): Rect {
        if (Build.VERSION.SDK_INT >= 30) {
            val metrics = wm.currentWindowMetrics
            val bounds = Rect(metrics.bounds)
            val bars = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            bounds.left += bars.left
            bounds.top += bars.top
            bounds.right -= bars.right
            bounds.bottom -= bars.bottom
            return bounds
        }
        val display = android.util.DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(display)
        return Rect(dp(8), dp(36), display.widthPixels - dp(8), display.heightPixels - dp(56))
    }

    // Bounds from getBoundsInScreen always start at physical left, including RTL.
    @SuppressLint("RtlHardcoded")
    private fun params(w: Int, h: Int) = LayoutParams(w, h, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL or
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_SECURE, PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        if (Build.VERSION.SDK_INT >= 30) setFitInsetsTypes(0)
    }

    private fun shape(fill: Int, stroke: Int) = GradientDrawable().apply {
        cornerRadius = dp(22).toFloat()
        setColor(fill)
        setStroke(dp(2), stroke)
    }

    private fun remove(view: View?) {
        if (view != null) runCatching { wm.removeViewImmediate(view) }
    }

    private fun attach(view: View, layout: LayoutParams): Boolean = try {
        wm.addView(view, layout)
        true
    } catch (_: RuntimeException) { false }

    @SuppressLint("ClickableViewAccessibility")
    fun show(language: String, night: Boolean, protection: Protection, signal: DotState, large: Boolean) {
        val changed = largeText != large || lang != language || dark != night || mode != protection || signal != ambient
        largeText = large
        lang = language
        dark = night
        mode = protection
        ambient = signal
        if (orb != null) {
            if (changed) {
                paint()
                if (expanded || current != null) drawPanel()
            }
            return
        }
        val size = dp(62)
        val area = viewport()
        if (area.width() < size || area.height() < size) return
        val layout = params(size, size).apply {
            // The mascot contains only a color. The separate details panel stays secure.
            flags = flags and LayoutParams.FLAG_SECURE.inv()
            title = "SecureDOT floating mascot"
        }
        layout.x = if (right) area.right - size else area.left
        layout.y = area.top + ((area.height() - size) * dock).roundToInt()
        val dot = SecureDotView(service).apply {
            elevation = dp(4).toFloat()
            setOnClickListener {
                expanded = !expanded
                scheduleSize()
                if (expanded) dismissed = null
                drawPanel()
            }
        }
        resize = { compact ->
            val target = if (compact) dp(48) else size
            if (layout.width != target) {
                val currentArea = viewport()
                layout.width = target
                layout.height = target
                layout.x = if (right) currentArea.right - target else currentArea.left
                layout.y = currentArea.top + ((currentArea.height() - target) * dock).roundToInt()
                runCatching { wm.updateViewLayout(dot, layout) }
            }
        }
        val slop = ViewConfiguration.get(service).scaledTouchSlop
        var startX = 0f
        var startY = 0f
        var originX = 0
        var originY = 0
        var moving = false
        dot.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touching = true
                    snap?.cancel()
                    dot.removeCallbacks(minimize)
                    resize?.invoke(false)
                    startX = event.rawX
                    startY = event.rawY
                    originX = layout.x
                    originY = layout.y
                    moving = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    moving = moving || abs(dx) > slop || abs(dy) > slop
                    if (moving) {
                        val currentArea = viewport()
                        layout.x = (originX + dx.toInt()).coerceIn(currentArea.left, currentArea.right - size)
                        layout.y = (originY + dy.toInt()).coerceIn(currentArea.top, currentArea.bottom - size)
                        runCatching { wm.updateViewLayout(view, layout) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    touching = false
                    val currentArea = viewport()
                    if (moving || layout.x != (if (right) currentArea.right - size else currentArea.left)) {
                        right = layout.x + size/2 >= currentArea.centerX()
                        dock = (layout.y - currentArea.top).toFloat() / (currentArea.height() - size).coerceAtLeast(1)
                        position.edit().putBoolean("right", right).putFloat("height", dock).apply()
                        view.background = dockBackground()
                        val target = if (right) currentArea.right - size else currentArea.left
                        snap = ValueAnimator.ofInt(layout.x, target).apply {
                            duration = 220
                            interpolator = DecelerateInterpolator()
                            addUpdateListener {
                                layout.x = it.animatedValue as Int
                                runCatching { wm.updateViewLayout(view, layout) }
                            }
                            start()
                        }
                        hideCard()
                        if (current != null) drawPanel()
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) view.performClick()
                    scheduleSize()
                }
            }
            true
        }
        if (attach(dot, layout)) {
            orb = dot
            paint()
        }
    }

    private fun statusText(): String {
        val copy = LocalizedStrings.forLang(lang)
        return when (state) {
            DotState.IDLE -> words("Idle", "तैयार", "सज्ज")
            DotState.ANALYZING -> copy.analyzingTitle
            DotState.DANGER -> copy.threatTitle
            DotState.CAUTION -> copy.cautionTitle
        }
    }

    private fun paint() {
        val dot = orb ?: return
        dot.contentDescription = "SecureDOT · " + statusText()
        dot.background = dockBackground()
        if (state == DotState.DANGER && dot.state != DotState.DANGER) {
            dot.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        dot.state = state
        scheduleSize()
    }

    fun startCheck() {
        if (current == null && !busy) render(null, true)
    }

    fun clearScreen() {
        if (current != null) voice.stop()
        current = null
        busy = false
        dismissed = null
        hideCard()
        paint()
    }

    fun render(warning: Warning<Rect>?, analyzing: Boolean) {
        val next = warning?.takeUnless { it.key == dismissed && SystemClock.elapsedRealtime() < until }
        if (current == next && busy == analyzing && (panel != null || next == null)) return
        if (current?.key != next?.key) {
            if (current != null) voice.stop()
            expanded = false
        }
        if (next != null && next.key != current?.key) expanded = true
        current = next
        busy = analyzing
        paint()
        drawPanel()
    }

    private fun drawPanel() {
        val opening = panel == null
        remove(panel)
        panel = null
        val warning = current
        if (orb == null || (!expanded && warning == null)) return
        val area = viewport()
        if (area.width() < dp(120) || area.height() < dp(64)) return
        val width = minOf(dp(if (expanded) 330 else 236), area.width() - dp(16))
        val copy = LocalizedStrings.forLang(lang)
        val color = state.tint
        val column = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        fun line(value: String, bold: Boolean = false, click: (() -> Unit)? = null) {
            column.addView(TextView(service).apply {
                val scale = service.resources.configuration.fontScale.coerceAtLeast(1f)
                textSize = (if (bold) 18f else 16f) * (if (largeText) maxOf(1f, 1.28f / scale) else 1f)
                setTextColor(ink)
                text = value
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(5), 0, dp(5))
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                if (click != null) {
                    minHeight = dp(48)
                    setOnClickListener { click() }
                }
            })
        }
        if (warning == null) {
            line("SecureDOT · " + statusText(), true)
            if (state == DotState.IDLE) {
                line(if (mode == Protection.NOTIFICATIONS)
                    words("Watching for new message notifications.", "नई संदेश सूचनाओं का इंतज़ार है।", "नवीन संदेश सूचनांची प्रतीक्षा आहे.")
                else words("Screen checks run only in supported apps.", "सिर्फ़ समर्थित ऐप की जाँच होती है।", "केवळ समर्थित अ‍ॅपमध्ये तपासणी होते."))
            }
        } else {
            val hit = warning.hit
            line("⚠ " + LocalizedStrings.scamLabel(hit.type, lang) + " · " + hit.score + "/100", true) {
                expanded = !expanded
                drawPanel()
            }
            if (expanded) {
                line(copy.threatTitle, true)
                hit.flags.take(3).forEach { line("• " + LocalizedStrings.flagLabel(it, lang)) }
                line(copy.listenButton, true) {
                    voice.toggle(hit.type, lang) {
                        Toast.makeText(service, it, Toast.LENGTH_SHORT).show()
                    }
                }
                line(copy.call1930Button, true) { dialCyberHelpline(service, lang) }
            }
        }
        if (expanded) line(words("Dismiss", "बंद करें", "बंद करा"), true) {
            dismissed = warning?.key
            until = SystemClock.elapsedRealtime() + 30_000
            if (warning != null) voice.stop()
            hideCard()
            if (warning != null) render(null, false)
        }
        val view = ScrollView(service).apply {
            background = shape(paper, color)
            addView(column)
        }
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(area.height() - dp(12), View.MeasureSpec.AT_MOST))
        val layout = params(width, view.measuredHeight)
        val anchor = warning?.position ?: Rect().also { r ->
            val loc = IntArray(2)
            orb?.getLocationOnScreen(loc)
            r.set(loc[0], loc[1], loc[0] + (orb?.width ?: 0), loc[1] + (orb?.height ?: 0))
        }
        layout.x = anchor.left.coerceIn(area.left + dp(4), area.right - width - dp(4))
        layout.y = area.top + anchorY(anchor.top-area.top, anchor.bottom-area.top,
            view.measuredHeight, area.height(), dp(6))
        if (attach(view, layout)) {
            panel = view
            if (opening) {
                view.pivotY = if (layout.y < anchor.top) view.measuredHeight.toFloat() else 0f
                view.scaleY = .85f
                view.alpha = .45f
                view.animate().scaleY(1f).alpha(1f).setDuration(175).start()
            }
        }
    }

    fun hideCard() {
        expanded = false
        scheduleSize()
        remove(panel)
        panel = null
    }

    fun hide() {
        if (current != null) voice.stop()
        hideCard()
        snap?.cancel()
        snap = null
        touching = false
        orb?.removeCallbacks(minimize)
        resize = null
        remove(orb)
        orb = null
        current = null
        busy = false
        dismissed = null
        ambient = DotState.IDLE
    }
}
