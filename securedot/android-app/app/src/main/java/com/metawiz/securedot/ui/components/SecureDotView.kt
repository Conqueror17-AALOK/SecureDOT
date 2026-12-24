package com.metawiz.securedot.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.metawiz.securedot.R
import kotlin.math.*

enum class DotState(val frame: Int, val tint: Int, val period: Long) {
    IDLE(0, 0xFF00B878.toInt(), 3600),
    ANALYZING(1, 0xFFF59B09.toInt(), 1600),
    DANGER(2, 0xFFE93243.toInt(), 1750),
    // An inconclusive result keeps the caution color without the scanning sweep.
    CAUTION(1, 0xFFF59B09.toInt(), 3600)
}

@Composable
fun SecureDot(state: DotState, modifier: Modifier = Modifier, hero: Boolean = false, glasses: Float = 1f) {
    AndroidView(
        factory = { SecureDotView(it, hero) },
        modifier = modifier,
        update = { it.state = state; it.glasses = glasses },
    )
}

/** The same transparent, textured surface runs in Compose and the accessibility window. */
class SecureDotView(context: Context, private val hero: Boolean = false) : View(context) {
    private companion object {
        const val N = 28
        val textures = mutableMapOf<Pair<Int, Boolean>, Bitmap>()
        val depth = FloatArray((N + 1) * (N + 1)) { i ->
            // Bulging center and four tapered lobes. Depth falls off towards the rim.
            val x = i % (N + 1) * 2f / N - 1f
            val y = i / (N + 1) * 2f / N - 1f
            val radius = .81f + .075f * cos(4f * atan2(y, x))
            val d = (x * x + y * y) / (radius * radius)
            .54f * (1f - d).coerceAtLeast(0f)
        }
    }

    // The original PNG has three square cells, left to right. Decode just the
    // requested cell and downsample for small windows. Access is on the UI thread.
    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("ResourceType")
    private fun texture(frame: Int) = textures.getOrPut(frame to hero) {
        resources.openRawResource(R.drawable.securedot_states).use { stream ->
            val sheet = BitmapRegionDecoder.newInstance(stream, false)!!
            try {
                val side = sheet.height
                sheet.decodeRegion(Rect(frame * side, 0, (frame + 1) * side, side),
                    BitmapFactory.Options().apply { inSampleSize = if (hero) 1 else 4 })!!
            } finally { sheet.recycle() }
        }
    }

    private val vertices = FloatArray(depth.size * 2)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rings = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = .006f
        style = Paint.Style.STROKE
    }

    private fun updateLighting(tint: Int) {
        val clear = tint and 0x00FFFFFF
        rings.shader = LinearGradient(0f, -.25f, 0f, 1.08f, tint, clear, Shader.TileMode.CLAMP)
        shadow.shader = RadialGradient(0f, 0f, 1f, tint, clear, Shader.TileMode.CLAMP)
    }

    init { updateLighting(DotState.IDLE.tint) }
    private val sparkle = Path().apply {
        moveTo(0f, -1f)
        quadTo(.15f, -.15f, 1f, 0f)
        quadTo(.15f, .15f, 0f, 1f)
        quadTo(-.15f, .15f, -1f, 0f)
        quadTo(-.15f, -.15f, 0f, -1f)
    }
    var glasses = 1f
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    // Lift the lenses from the supplied green texture, then settle them onto the face.
    private fun entrance(c: Canvas) {
        val source = texture(0)
        val area = RectF(-.9f, -.9f, .9f, .9f)
        c.drawBitmap(source, null, area, paint)
        val lenses = Path().apply {
            addCircle(-.232f, -.04f, .174f, Path.Direction.CW)
            addCircle(.25f, -.04f, .174f, Path.Direction.CW)
            addRect(-.12f, -.074f, .12f, -.006f, Path.Direction.CW)
        }
        paint.shader = LinearGradient(-.18f, -.24f, .04f, .16f,
            0xFFC1DED1.toInt(), 0xFF36B87D.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(lenses, paint)
        paint.shader = null
        paint.color = 0xFF14372D.toInt()
        c.drawCircle(-.22f, -.04f, .035f, paint)
        c.drawCircle(.23f, -.04f, .035f, paint)
        c.save()
        val rise = 1f - glasses
        c.translate(0f, -rise * rise * .94f + .04f * sin(glasses * PI.toFloat()))
        c.rotate(-18f * rise)
        c.clipPath(lenses)
        paint.alpha = (255 * (glasses * 4).coerceAtMost(1f)).toInt()
        c.drawBitmap(source, null, area, paint)
        c.restore()
    }

    private var phase = 0f
    private val clock = ValueAnimator.ofFloat(0f, (2 * PI).toFloat()).apply {
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }
    var state = DotState.IDLE
        set(value) {
            if (field == value) return
            field = value
            updateLighting(value.tint)
            phase = 0f
            clock.cancel()
            animateIfVisible()
            invalidate()
        }

    private fun animateIfVisible() {
        if (isAttachedToWindow && isShown && windowVisibility == VISIBLE &&
            ValueAnimator.areAnimatorsEnabled()) {
            if (!clock.isStarted) {
                clock.duration = state.period
                clock.start()
            }
        } else clock.cancel()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) animateIfVisible() else clock.cancel()
    }

    override fun onDetachedFromWindow() {
        clock.cancel()
        super.onDetachedFromWindow()
    }

    private fun star(c: Canvas, x: Float, y: Float, radius: Float) {
        c.save()
        c.translate(x, y)
        c.scale(radius, radius)
        c.drawPath(sparkle, paint)
        c.restore()
    }

    override fun onDraw(c: Canvas) {
        val unit = min(width, height) / 2f
        val wave = sin(phase)
        val pulse = (1f - cos(phase)) / 2f
        val danger = state == DotState.DANGER
        val scanning = state == DotState.ANALYZING
        c.save()
        c.translate(width / 2f, height * if (hero) .46f else .48f)
        c.scale(unit, unit)
        paint.color = state.tint
        paint.style = Paint.Style.STROKE
        if (hero) {
            for (ring in 0..3) {
                rings.alpha = 49 - ring * 9
                c.drawCircle(0f, 0f, .79f + ring * .18f, rings)
            }
            paint.style = Paint.Style.FILL
            paint.alpha = 190
            star(c, -.94f, -.45f, .087f + .018f * wave)
            star(c, 1f, .25f, .072f - .015f * wave)
            star(c, -.8f, .58f, .049f)
        } else if (isClickable) {
            // A translucent backing keeps the overlay legible over other apps.
            paint.style = Paint.Style.FILL
            paint.color = 0xCAFFFFFF.toInt()
            c.drawCircle(0f, 0f, .83f, paint)
        }
        paint.color = state.tint
        paint.style = Paint.Style.STROKE
        if (scanning) {
            paint.strokeWidth = .045f
            paint.strokeCap = Paint.Cap.ROUND
            val angle = phase * 180f / PI.toFloat()
            c.drawArc(-.92f, -.92f, .92f, .92f, angle, 105f, false, paint)
            c.drawArc(-.92f, -.92f, .92f, .92f, angle + 180f, 55f, false, paint)
        } else if (danger) {
            paint.style = Paint.Style.FILL
            paint.alpha = (34 + pulse * 42).toInt()
            c.drawCircle(0f, 0f, .94f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = .055f
            paint.alpha = (230 - 160 * pulse).toInt()
            c.drawCircle(0f, 0f, .85f + .09f * pulse, paint)
        }
        paint.style = Paint.Style.FILL
        // Soft contact shadow contracts as the mascot rises.
        c.save()
        c.translate(0f, if (hero) .929f else .91f)
        c.scale(.68f + .06f * wave, .105f)
        shadow.alpha = (94 + 20 * wave).toInt()
        c.drawCircle(0f, 0f, 1f, shadow)
        c.restore()
        paint.alpha = 255
        if (glasses < 1f) {
            entrance(c)
            c.restore()
            return
        }
        val glance = max(0f, cos(phase)).pow(8) * sin(phase * 4)
        val yaw = if (scanning) .34f * wave else .16f * wave + .14f * glance
        val pitch = .095f * cos(phase)
        val cy = cos(yaw)
        val sy = sin(yaw)
        val cp = cos(pitch)
        val sp = sin(pitch)
        val scale = if (danger) .86f + .06f * pulse else .91f + .019f * cos(phase)
        val lift = .053f * wave
        // Rotate the textured dome about two axes, then project it from z = 5.
        for (i in depth.indices) {
            val x = i % (N + 1) * 2f / N - 1f
            val y = i / (N + 1) * 2f / N - 1f
            val z = depth[i] * cy - x * sy
            val k = scale / (1f - (z * cp + y * sp) * .2f)
            vertices[2 * i] = (x * cy + depth[i] * sy) * k
            vertices[2 * i + 1] = (y * cp - z * sp) * k + lift
        }
        c.drawBitmapMesh(texture(state.frame), N, N, vertices, 0, null, 0, paint)
        c.restore()
    }
}
