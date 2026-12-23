package com.metawiz.securedot.service

import android.accessibilityservice.AccessibilityService
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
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
import com.metawiz.securedot.ui.components.dialCyberHelpline
import com.metawiz.securedot.ui.strings.LocalizedStrings
import kotlin.math.abs
import kotlin.math.roundToInt

/** Only small, non-focusable accessibility windows. No touch interception outside each view. */
class OverlayController(private val service: AccessibilityService, private val voice: HumanVoiceAlertPlayer) {
    private val wm = requireNotNull(service.getSystemService(WindowManager::class.java))
    private val green = Color.rgb(16,185,129)
    private val amber = Color.rgb(245,158,11)
    private val red = Color.rgb(211,47,47)
    private var lang = "en"
    private var dark = false
    private val ink get() = if (dark) Color.WHITE else Color.rgb(20,20,23)
    private val paper get() = if (dark) Color.rgb(30,31,36) else Color.rgb(250,249,246)
    private var orb: TextView? = null
    private var panel: View? = null
    private var pulse: ObjectAnimator? = null
    private var current: Warning<Rect>? = null
    private var busy = false
    private var expanded = false
    private var dismissed: String? = null
    private var until = 0L
    private var right = true
    private var dock = 0.42f
    private fun dp(n: Int) = (n * service.resources.displayMetrics.density).roundToInt()
    private fun words(en: String, hi: String, mr: String) = when (lang) { "hi" -> hi; "mr" -> mr; else -> en }

    @Suppress("DEPRECATION")
    private fun viewport(): Rect {
        if (Build.VERSION.SDK_INT >= 30) {
            val metrics = wm.currentWindowMetrics
            val bounds = Rect(metrics.bounds)
            val bars = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            bounds.inset(bars.left, bars.top, bars.right, bars.bottom)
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
    fun show(language: String, night: Boolean) {
        lang = language
        dark = night
        if (orb != null) return
        val size = dp(48)
        val area = viewport()
        if (area.width() < size || area.height() < size) return
        val layout = params(size, size)
        layout.x = if (right) area.right - size else area.left
        layout.y = area.top + ((area.height() - size) * dock).roundToInt()
        val dot = TextView(service).apply {
            gravity = Gravity.CENTER
            textSize = 20f
            elevation = dp(5).toFloat()
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setOnClickListener {
                expanded = !expanded
                if (expanded) dismissed = null
                drawPanel()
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
                        layout.x = (originX + dx.toInt()).coerceIn(area.left, area.right - size)
                        layout.y = (originY + dy.toInt()).coerceIn(area.top, area.bottom - size)
                        runCatching { wm.updateViewLayout(view, layout) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moving) {
                        right = layout.x + size/2 >= area.centerX()
                        dock = (layout.y - area.top).toFloat() / (area.height() - size).coerceAtLeast(1)
                        layout.x = if (right) area.right - size else area.left
                        runCatching { wm.updateViewLayout(view, layout) }
                        drawPanel()
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) view.performClick()
                }
            }
            true
        }
        if (attach(dot, layout)) {
            orb = dot
            paint()
        }
    }

    private fun paint() {
        val dot = orb ?: return
        val color = when { current != null -> red; busy -> amber; else -> green }
        val copy = LocalizedStrings.forLang(lang)
        dot.contentDescription = "SecureDot · " + when {
            current != null -> copy.threatTitle
            busy -> copy.analyzingTitle
            else -> copy.liveOn
        }
        dot.background = shape(color, paper)
        dot.text = when { current != null -> "!"; busy -> "…"; else -> "✓" }
        dot.setTextColor(if (current != null) Color.WHITE else Color.BLACK)
        pulse?.cancel()
        dot.alpha = 1f
        if (busy) pulse = ObjectAnimator.ofFloat(dot, View.ALPHA, 1f, .5f, 1f).apply {
            duration = 850
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    fun render(warning: Warning<Rect>?, analyzing: Boolean) {
        val next = warning?.takeUnless { it.key == dismissed && SystemClock.elapsedRealtime() < until }
        if (current == next && busy == analyzing && (panel != null || next == null)) return
        if (current?.key != next?.key) {
            if (current != null) voice.stop()
            expanded = false
        }
        current = next
        busy = analyzing
        paint()
        drawPanel()
    }

    private fun drawPanel() {
        remove(panel)
        panel = null
        val warning = current
        if (orb == null || (!expanded && warning == null)) return
        val area = viewport()
        if (area.width() < dp(120) || area.height() < dp(64)) return
        val width = minOf(dp(if (expanded) 330 else 236), area.width() - dp(16))
        val copy = LocalizedStrings.forLang(lang)
        val color = when { warning != null -> red; busy -> amber; else -> green }
        val column = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        fun line(value: String, bold: Boolean = false, click: (() -> Unit)? = null) {
            column.addView(TextView(service).apply {
                textSize = if (bold) 18f else 16f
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
            line("SecureDot · " + if (busy) copy.analyzingTitle else copy.liveOn, true)
            line(words("Checking this app on your phone.", "इस ऐप की जाँच फोन पर हो रही है।", "या अ‍ॅपची तपासणी फोनवर सुरू आहे."))
        } else {
            val hit = warning.hit
            line("⚠ " + LocalizedStrings.scamLabel(hit.type, lang) + " · " + hit.score + "%", true) {
                expanded = !expanded
                drawPanel()
            }
            if (expanded) {
                line(copy.threatTitle, true)
                hit.flags.take(3).forEach { line("• " + LocalizedStrings.flagLabel(it, lang)) }
                line(copy.listenButton, true) {
                    voice.toggle(hit.type, lang)
                    voice.state.value.message.takeIf { it.isNotBlank() }?.let {
                        Toast.makeText(service, it, Toast.LENGTH_SHORT).show()
                    }
                }
                line(copy.call1930Button, true) { dialCyberHelpline(service) }
            }
        }
        if (expanded) line(words("Dismiss", "बंद करें", "बंद करा"), true) {
            dismissed = warning?.key
            until = SystemClock.elapsedRealtime() + 30_000
            if (warning != null) voice.stop()
            hideCard()
            render(null, false)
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
            r.set(loc[0], loc[1], loc[0]+dp(48), loc[1]+dp(48))
        }
        layout.x = anchor.left.coerceIn(area.left + dp(4), area.right - width - dp(4))
        layout.y = area.top + anchorY(anchor.top-area.top, anchor.bottom-area.top,
            view.measuredHeight, area.height(), dp(6))
        if (attach(view, layout)) panel = view
    }

    fun hideCard() {
        expanded = false
        remove(panel)
        panel = null
    }

    fun hide() {
        if (current != null) voice.stop()
        pulse?.cancel()
        pulse = null
        hideCard()
        remove(orb)
        orb = null
        current = null
        busy = false
        dismissed = null
    }
}
