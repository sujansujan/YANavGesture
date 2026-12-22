// Copyright (C) 2026  Henrique Almeida <me@h3nc4.com>
// Copyright (C) 2026  Victor Eduardo (@victoresidoro)
// Modified (C) 2026  Sujan (YANavGesture) - 2026-11-30
//
// This file is part of HyperGesture.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see <https://www.gnu.org/licenses/>.

package com.vijayyaso.navgesture.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.animation.ValueAnimator
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.vijayyaso.navgesture.gesture.ActionIcon
import com.vijayyaso.navgesture.gesture.BubbleColor
import com.vijayyaso.navgesture.gesture.BubbleMotion
import com.vijayyaso.navgesture.gesture.FluidBubble
import com.vijayyaso.navgesture.gesture.ScreenEdge
import com.vijayyaso.navgesture.gesture.SwipeAction
import com.vijayyaso.navgesture.gesture.TrackerAction
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * The bubble that rises from an edge under the finger, in the manner of Fluid Navigation
 * Gestures: it carries the icon of the action a release would run, so by default the bottom
 * shows Home and swaps to Recents when the pause primes it, and a side shows the Back arrow.
 * With no action pending it shows no icon. It follows the finger along the edge,
 * grows as the finger travels in, and springs back into the edge on release while the
 * action fires alongside.
 *
 * It never touches the app underneath. The window is never touchable, and goes invisible
 * at once before any replay.
 */
internal class FluidBubbleOverlay(
    context: Context,
    private val windowManager: WindowManager,
    private val edge: ScreenEdge,
    private val geometry: ScreenGeometry,
    private val iconFor: (SwipeAction) -> Bitmap? = { null },
    private val labelFor: (SwipeAction) -> String? = { null },
    bubbleColor: BubbleColor = BubbleColor.BLACK,
    private val bubbleOpacity: Float = 1f,
    private val showLabel: Boolean = false,
) {

    private val palette = resolvePalette(context, bubbleColor)

    private val view = BubbleView(
        context = context,
        edge = edge,
        density = geometry.density,
        fillColor = palette.first,
        foregroundColor = palette.second,
        showLabel = showLabel,
    )

    private val depthPx: Int = ceil(
        (FluidBubble.MAX_RISE_DP + MARGIN_DP + if (showLabel) {
            if (edge == ScreenEdge.BOTTOM) LABEL_BOTTOM_EXTRA_DP else LABEL_SIDE_EXTRA_DP
        } else {
            0f
        }) * geometry.density,
    ).toInt()

    private var attached = false

    // Whether this touch's bubble is up, so a re-arm after pulling back does not restart it.
    private var shown = false

    // Start position along the edge for the current touch, so vertical side swipes also raise the drop.
    private var originAlong = 0f
    private var hasOrigin = false
    private var disarmed = false

    fun install() {
        val horizontal = edge == ScreenEdge.BOTTOM
        val params = WindowManager.LayoutParams(
            if (horizontal) WindowManager.LayoutParams.MATCH_PARENT else depthPx,
            if (horizontal) depthPx else geometry.heightPx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = when (edge) {
                ScreenEdge.BOTTOM -> Gravity.BOTTOM or Gravity.START
                ScreenEdge.LEFT -> Gravity.TOP or Gravity.START
                ScreenEdge.RIGHT -> Gravity.TOP or Gravity.END
            }
            // Full-display coordinates, so a touch's raw position maps straight onto it.
            fitInsetsTypes = 0
            alpha = 0f
        }
        runCatching {
            windowManager.addView(view, params)
            attached = true
        }.onFailure { Log.e(TAG, "Could not add the $edge bubble", it) }
    }

    fun remove() {
        hide()
        if (attached) runCatching { windowManager.removeView(view) }
        attached = false
    }

    /** Applies one tracker verdict, with the finger at raw [x],[y]. */
    fun follow(action: TrackerAction, x: Float, y: Float) {
        if (!hasOrigin) {
            originAlong = along(x, y)
            hasOrigin = true
        }
        when (action) {
            is TrackerAction.Armed -> {
                disarmed = false
                show(x, y)
                view.setAction(action.pending, iconFor(action.pending), labelFor(action.pending))
            }
            is TrackerAction.Pending -> view.setAction(action.action, iconFor(action.action), labelFor(action.action))
            TrackerAction.Disarmed -> {
                disarmed = true
                if (shown) view.moveTo(along(x, y), 0f)
            }
            is TrackerAction.Fire, is TrackerAction.Reverted -> release()
            is TrackerAction.Unused -> hide()
            else -> if (shown) view.moveTo(along(x, y), if (disarmed) 0f else risePx(x, y))
        }
    }

    /** The finger left without a verdict, such as a second pointer or a cancel. */
    fun release() {
        shown = false
        hasOrigin = false
        disarmed = false
        view.release { setWindowVisible(false) }
    }

    /** Immediate: a replay must never land under a visible window. */
    fun hide() {
        val wasActive = shown || hasOrigin || disarmed || view.isActive
        shown = false
        hasOrigin = false
        disarmed = false
        if (wasActive) view.reset()
        setWindowVisible(false)
    }

    private fun show(x: Float, y: Float) {
        if (!shown) {
            shown = true
            view.start(along(x, y))
            setWindowVisible(true)
        }
        view.moveTo(along(x, y), risePx(x, y))
    }

    private fun along(x: Float, y: Float): Float = if (edge == ScreenEdge.BOTTOM) x else y

    /** How far up the bubble stands for a finger at [x],[y], from its travel away from the edge or start. */
    private fun risePx(x: Float, y: Float): Float {
        val inwardPx = when (edge) {
            ScreenEdge.BOTTOM -> geometry.heightPx - y
            ScreenEdge.LEFT -> x
            ScreenEdge.RIGHT -> geometry.widthPx - x
        }
        val distancePx = if (edge != ScreenEdge.BOTTOM && hasOrigin) {
            maxOf(inwardPx, abs(y - originAlong))
        } else {
            inwardPx
        }
        return FluidBubble.riseDp(distancePx / geometry.density) * geometry.density
    }

    private fun setWindowVisible(visible: Boolean) {
        if (!attached) return
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        val alpha = if (visible) bubbleOpacity.coerceIn(0.3f, 1.0f) else 0f
        if (params.alpha == alpha) return
        params.alpha = alpha
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    @SuppressLint("ViewConstructor")
    private class BubbleView(
        context: Context,
        private val edge: ScreenEdge,
        private val density: Float,
        private val fillColor: Int,
        private val foregroundColor: Int,
        private val showLabel: Boolean,
    ) : View(context) {

        private val overhangPx = density

        private val motion = BubbleMotion()
        private val dropBuffer = FluidBubble.ShapeBuffer()

        private var glyph = ActionIcon.NONE
        private var actionBitmap: Bitmap? = null
        private var rawLabel: String? = null
        private var fittedLabel: String? = null
        private var fittedLabelWidth: Float = 0f
        private var running = false
        private var lastFrameNanos = 0L
        private var onSettled: (() -> Unit)? = null

        val isActive: Boolean get() = running || motion.rise.value >= MIN_DRAWN_PX

        // One stored callback: a stopped bubble can take its pending frame back, and no frame
        // makes a new object. Its time is the display's own frame time, even at 120 Hz.
        private val choreographer = Choreographer.getInstance()
        private val frameCallback = Choreographer.FrameCallback(::frame)

        private val shape = Path()
        private val clipPath = Path()
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = ICON_STROKE_DP * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = foregroundColor
        }
        private val labelFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }
        private val labelText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = foregroundColor
            textSize = LABEL_TEXT_DP * density
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val labelAscent = labelText.fontMetrics.ascent
        private val labelTextHeight = labelText.fontMetrics.descent - labelAscent
        private val iconPath = Path()
        private val box = RectF()
        private val pillBox = RectF()

        fun start(at: Float) {
            onSettled = null
            // Read per touch, so a change to "Remove animations" applies to the next swipe.
            motion.start(at, animate = ValueAnimator.areAnimatorsEnabled())
            runSprings()
        }

        fun moveTo(at: Float, risePx: Float) {
            if (onSettled != null) return
            motion.moveTo(at, risePx)
            runSprings()
        }

        fun setAction(action: SwipeAction, bitmap: Bitmap?, label: String?) {
            glyph = action.icon
            actionBitmap = bitmap
            val clean = label?.takeIf { it.isNotBlank() }
            if (clean != rawLabel) {
                rawLabel = clean
                if (showLabel && clean != null) {
                    val ellipsized = TextUtils.ellipsize(
                        clean,
                        labelText,
                        LABEL_MAX_TEXT_DP * density,
                        TextUtils.TruncateAt.END,
                    ).toString()
                    fittedLabel = ellipsized
                    fittedLabelWidth = labelText.measureText(ellipsized)
                } else {
                    fittedLabel = null
                    fittedLabelWidth = 0f
                }
            }
            invalidate()
        }

        fun release(whenSettled: () -> Unit) {
            if (!motion.release()) {
                stop()
                whenSettled()
                return
            }
            onSettled = whenSettled
            runSprings()
        }

        fun reset() {
            onSettled = null
            motion.reset()
            stop()
        }

        // Ends the frame loop, taking back a frame already asked for.
        private fun stop() {
            running = false
            choreographer.removeFrameCallback(frameCallback)
            invalidate()
        }

        private fun runSprings() {
            if (running) return
            running = true
            lastFrameNanos = System.nanoTime()
            choreographer.postFrameCallback(frameCallback)
        }

        private fun frame(frameTimeNanos: Long) {
            if (!running) return
            // A frame's time can sit just before the touch that started the loop; the step
            // treats that as no time passed.
            motion.stepNanos(frameTimeNanos - lastFrameNanos)
            lastFrameNanos = maxOf(lastFrameNanos, frameTimeNanos)
            invalidate()
            val done = motion.settled
            when {
                done && onSettled != null -> {
                    running = false
                    onSettled?.invoke()
                    onSettled = null
                }
                // A held bubble keeps ticking only while it still moves.
                done -> running = false
                else -> choreographer.postFrameCallback(frameCallback)
            }
        }

        override fun onDraw(canvas: Canvas) {
            val r = motion.rise.value.coerceAtLeast(0f)
            if (r < MIN_DRAWN_PX) return
            val base = motion.baseAlong.value
            FluidBubble.shapeInto(
                r,
                FluidBubble.lean(motion.along.value, base, density),
                density,
                overhangPx,
                dropBuffer,
            )

            // Local (x along, y into the edge) to view coordinates.
            fun vx(lx: Float, ly: Float) = x(base + lx, -ly)
            fun vy(lx: Float, ly: Float) = y(base + lx, -ly)

            if (dropBuffer.hasNeck) {
                val n = dropBuffer.neck
                shape.rewind()
                shape.moveTo(vx(n[0], n[1]), vy(n[0], n[1]))
                shape.lineTo(vx(n[2], n[3]), vy(n[2], n[3]))
                shape.cubicTo(vx(n[4], n[5]), vy(n[4], n[5]), vx(n[6], n[7]), vy(n[6], n[7]), vx(n[8], n[9]), vy(n[8], n[9]))
                shape.lineTo(vx(n[10], n[11]), vy(n[10], n[11]))
                shape.lineTo(vx(n[12], n[13]), vy(n[12], n[13]))
                shape.cubicTo(vx(n[14], n[15]), vy(n[14], n[15]), vx(n[16], n[17]), vy(n[16], n[17]), vx(n[18], n[19]), vy(n[18], n[19]))
                shape.lineTo(vx(n[20], n[21]), vy(n[20], n[21]))
                shape.close()
                canvas.drawPath(shape, fill)
            }
            val headX = vx(dropBuffer.headX, dropBuffer.headY)
            val headY = vy(dropBuffer.headX, dropBuffer.headY)
            // Filled separately, never merged: Path.op(UNION) came back empty on some frames on
            // the phone, so the drop vanished for a frame mid-hold. Both are solid fill, so
            // the overlap shows no seam.
            canvas.drawCircle(headX, headY, dropBuffer.headRadius, fill)
            drawIcon(canvas, headX, headY, dropBuffer.headRadius * (r / (2 * dropBuffer.headRadius)).coerceIn(0f, 1f))
            if (showLabel) drawLabel(canvas, headX, headY, dropBuffer.headRadius)
        }

        // Edge-relative (along, rise) to view x and y.
        private fun x(a: Float, r: Float): Float = when (edge) {
            ScreenEdge.BOTTOM -> a
            ScreenEdge.LEFT -> r
            ScreenEdge.RIGHT -> width - r
        }

        private fun y(a: Float, r: Float): Float = if (edge == ScreenEdge.BOTTOM) height - r else a

        private fun drawIcon(canvas: Canvas, cx: Float, cy: Float, headRadius: Float) {
            val alpha = motion.iconAlpha.value.coerceIn(0f, 1f)
            if (alpha <= 0f || glyph == ActionIcon.NONE) return
            val bmp = actionBitmap
            if (bmp != null) {
                val iconRadius = headRadius * APP_ICON_FILL
                if (iconRadius < density * 2) return
                bitmapPaint.alpha = (alpha * 255).toInt()
                box.set(cx - iconRadius, cy - iconRadius, cx + iconRadius, cy + iconRadius)
                clipPath.rewind()
                clipPath.addCircle(cx, cy, iconRadius, Path.Direction.CW)
                canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawBitmap(bmp, null, box, bitmapPaint)
                canvas.restore()
                return
            }
            val radius = headRadius * ICON_FILL
            if (radius < density * 2) return
            icon.alpha = (alpha * 255).toInt()
            iconPath.rewind()
            when (glyph) {
                ActionIcon.NONE -> return
                ActionIcon.BACK -> {
                    // A chevron pointing in from the edge.
                    val dir = if (edge == ScreenEdge.LEFT) 1f else -1f
                    iconPath.moveTo(cx + dir * radius * 0.35f, cy - radius * 0.7f)
                    iconPath.lineTo(cx - dir * radius * 0.35f, cy)
                    iconPath.lineTo(cx + dir * radius * 0.35f, cy + radius * 0.7f)
                }
                ActionIcon.RECENTS -> {
                    // Two stacked cards.
                    val w = radius * 1.1f
                    val h = radius * 1.3f
                    box.set(cx - w * 0.75f, cy - h * 0.55f, cx + w * 0.45f, cy + h * 0.65f)
                    iconPath.addRoundRect(box, radius * 0.2f, radius * 0.2f, Path.Direction.CW)
                    iconPath.moveTo(cx - w * 0.45f, cy - h * 0.8f)
                    iconPath.lineTo(cx + w * 0.75f, cy - h * 0.8f)
                    iconPath.lineTo(cx + w * 0.75f, cy + h * 0.4f)
                }
                ActionIcon.HOME -> {
                    // A house: roof and walls.
                    iconPath.moveTo(cx - radius, cy - radius * 0.05f)
                    iconPath.lineTo(cx, cy - radius)
                    iconPath.lineTo(cx + radius, cy - radius * 0.05f)
                    iconPath.moveTo(cx - radius * 0.7f, cy - radius * 0.3f)
                    iconPath.lineTo(cx - radius * 0.7f, cy + radius * 0.85f)
                    iconPath.lineTo(cx + radius * 0.7f, cy + radius * 0.85f)
                    iconPath.lineTo(cx + radius * 0.7f, cy - radius * 0.3f)
                }
                ActionIcon.RECENTS_LIST -> {
                    // Three horizontal bars representing the app list.
                    iconPath.moveTo(cx - radius * 0.75f, cy - radius * 0.55f)
                    iconPath.lineTo(cx + radius * 0.75f, cy - radius * 0.55f)
                    iconPath.moveTo(cx - radius * 0.75f, cy)
                    iconPath.lineTo(cx + radius * 0.75f, cy)
                    iconPath.moveTo(cx - radius * 0.75f, cy + radius * 0.55f)
                    iconPath.lineTo(cx + radius * 0.75f, cy + radius * 0.55f)
                }
                ActionIcon.FAVOURITES_LIST -> {
                    // Five-pointed star.
                    val outer = radius * 0.95f
                    val inner = radius * 0.42f
                    for (i in 0 until 10) {
                        val angle = -PI / 2.0 + i * PI / 5.0
                        val r = if (i % 2 == 0) outer else inner
                        val px = cx + (cos(angle) * r).toFloat()
                        val py = cy + (sin(angle) * r).toFloat()
                        if (i == 0) iconPath.moveTo(px, py) else iconPath.lineTo(px, py)
                    }
                    iconPath.close()
                }
                ActionIcon.PREVIOUS_APP -> {
                    // Curved return arrow (switch to previous app).
                    iconPath.moveTo(cx - radius * 0.75f, cy - radius * 0.25f)
                    iconPath.lineTo(cx + radius * 0.2f, cy - radius * 0.25f)
                    box.set(cx - radius * 0.3f, cy - radius * 0.25f, cx + radius * 0.75f, cy + radius * 0.75f)
                    iconPath.arcTo(box, -90f, 180f, false)
                    iconPath.lineTo(cx - radius * 0.35f, cy + radius * 0.75f)
                    // Arrowhead at top-left.
                    iconPath.moveTo(cx - radius * 0.35f, cy - radius * 0.65f)
                    iconPath.lineTo(cx - radius * 0.75f, cy - radius * 0.25f)
                    iconPath.lineTo(cx - radius * 0.35f, cy + radius * 0.15f)
                }
                ActionIcon.NOTIFICATIONS -> {
                    // Notification bell.
                    box.set(cx - radius * 0.55f, cy - radius * 0.85f, cx + radius * 0.55f, cy + radius * 0.25f)
                    iconPath.addArc(box, 180f, 180f)
                    iconPath.moveTo(cx - radius * 0.55f, cy - radius * 0.3f)
                    iconPath.lineTo(cx - radius * 0.75f, cy + radius * 0.45f)
                    iconPath.lineTo(cx + radius * 0.75f, cy + radius * 0.45f)
                    iconPath.lineTo(cx + radius * 0.55f, cy - radius * 0.3f)
                    box.set(cx - radius * 0.22f, cy + radius * 0.45f, cx + radius * 0.22f, cy + radius * 0.85f)
                    iconPath.addArc(box, 0f, 180f)
                }
                ActionIcon.QUICK_SETTINGS -> {
                    // Two horizontal slider tracks with circular toggle knobs.
                    iconPath.moveTo(cx - radius * 0.85f, cy - radius * 0.42f)
                    iconPath.lineTo(cx + radius * 0.12f, cy - radius * 0.42f)
                    iconPath.addCircle(cx + radius * 0.45f, cy - radius * 0.42f, radius * 0.28f, Path.Direction.CW)
                    iconPath.moveTo(cx - radius * 0.12f, cy + radius * 0.42f)
                    iconPath.lineTo(cx + radius * 0.85f, cy + radius * 0.42f)
                    iconPath.addCircle(cx - radius * 0.45f, cy + radius * 0.42f, radius * 0.28f, Path.Direction.CW)
                }
                ActionIcon.SCREENSHOT -> {
                    // Four corner viewfinder brackets and center shutter ring.
                    val edgeOut = radius * 0.85f
                    val arm = radius * 0.38f
                    iconPath.moveTo(cx - edgeOut, cy - edgeOut + arm)
                    iconPath.lineTo(cx - edgeOut, cy - edgeOut)
                    iconPath.lineTo(cx - edgeOut + arm, cy - edgeOut)
                    iconPath.moveTo(cx + edgeOut - arm, cy - edgeOut)
                    iconPath.lineTo(cx + edgeOut, cy - edgeOut)
                    iconPath.lineTo(cx + edgeOut, cy - edgeOut + arm)
                    iconPath.moveTo(cx - edgeOut, cy + edgeOut - arm)
                    iconPath.lineTo(cx - edgeOut, cy + edgeOut)
                    iconPath.lineTo(cx - edgeOut + arm, cy + edgeOut)
                    iconPath.moveTo(cx + edgeOut - arm, cy + edgeOut)
                    iconPath.lineTo(cx + edgeOut, cy + edgeOut)
                    iconPath.lineTo(cx + edgeOut, cy + edgeOut - arm)
                    iconPath.addCircle(cx, cy, radius * 0.22f, Path.Direction.CW)
                }
                ActionIcon.LOCK_SCREEN -> {
                    // Padlock: rounded body and top U-shackle.
                    box.set(cx - radius * 0.65f, cy - radius * 0.05f, cx + radius * 0.65f, cy + radius * 0.85f)
                    iconPath.addRoundRect(box, radius * 0.2f, radius * 0.2f, Path.Direction.CW)
                    box.set(cx - radius * 0.4f, cy - radius * 0.85f, cx + radius * 0.4f, cy - radius * 0.05f)
                    iconPath.addArc(box, 180f, 180f)
                    iconPath.moveTo(cx - radius * 0.4f, cy - radius * 0.45f)
                    iconPath.lineTo(cx - radius * 0.4f, cy - radius * 0.05f)
                    iconPath.moveTo(cx + radius * 0.4f, cy - radius * 0.45f)
                    iconPath.lineTo(cx + radius * 0.4f, cy - radius * 0.05f)
                }
                ActionIcon.POWER_MENU -> {
                    // Classic power button: top vertical stem + open ring.
                    iconPath.moveTo(cx, cy - radius * 0.9f)
                    iconPath.lineTo(cx, cy - radius * 0.1f)
                    box.set(cx - radius * 0.78f, cy - radius * 0.68f, cx + radius * 0.78f, cy + radius * 0.88f)
                    iconPath.addArc(box, -50f, 280f)
                }
                ActionIcon.SPLIT_SCREEN -> {
                    // Two stacked windows.
                    box.set(cx - radius * 0.72f, cy - radius * 0.85f, cx + radius * 0.72f, cy - radius * 0.14f)
                    iconPath.addRoundRect(box, radius * 0.18f, radius * 0.18f, Path.Direction.CW)
                    box.set(cx - radius * 0.72f, cy + radius * 0.14f, cx + radius * 0.72f, cy + radius * 0.85f)
                    iconPath.addRoundRect(box, radius * 0.18f, radius * 0.18f, Path.Direction.CW)
                }
                ActionIcon.TORCH -> {
                    // Hand torch: wide head tapering to a handle.
                    iconPath.moveTo(cx - radius * 0.55f, cy - radius * 0.85f)
                    iconPath.lineTo(cx + radius * 0.55f, cy - radius * 0.85f)
                    iconPath.lineTo(cx + radius * 0.55f, cy - radius * 0.45f)
                    iconPath.lineTo(cx + radius * 0.28f, cy - radius * 0.1f)
                    iconPath.lineTo(cx + radius * 0.28f, cy + radius * 0.85f)
                    iconPath.lineTo(cx - radius * 0.28f, cy + radius * 0.85f)
                    iconPath.lineTo(cx - radius * 0.28f, cy - radius * 0.1f)
                    iconPath.lineTo(cx - radius * 0.55f, cy - radius * 0.45f)
                    iconPath.close()
                    iconPath.moveTo(cx - radius * 0.5f, cy - radius * 0.48f)
                    iconPath.lineTo(cx + radius * 0.5f, cy - radius * 0.48f)
                }
                ActionIcon.ASSIST -> {
                    // Magnifying glass for Search / Assist.
                    val lensR = radius * 0.56f
                    val lensCx = cx - radius * 0.18f
                    val lensCy = cy - radius * 0.18f
                    iconPath.addCircle(lensCx, lensCy, lensR, Path.Direction.CW)
                    iconPath.moveTo(lensCx + lensR * 0.72f, lensCy + lensR * 0.72f)
                    iconPath.lineTo(cx + radius * 0.85f, cy + radius * 0.85f)
                }
                ActionIcon.TASKER -> {
                    // Lightning bolt for Tasker tasks.
                    iconPath.moveTo(cx + radius * 0.15f, cy - radius * 0.95f)
                    iconPath.lineTo(cx - radius * 0.55f, cy + radius * 0.08f)
                    iconPath.lineTo(cx + radius * 0.05f, cy + radius * 0.08f)
                    iconPath.lineTo(cx - radius * 0.15f, cy + radius * 0.95f)
                    iconPath.lineTo(cx + radius * 0.55f, cy - radius * 0.08f)
                    iconPath.lineTo(cx - radius * 0.05f, cy - radius * 0.08f)
                    iconPath.close()
                }
                ActionIcon.OPEN_APP -> {
                    // 2x2 app grid fallback when an app bitmap is unavailable.
                    val g = radius * 0.16f
                    val s = radius * 0.65f
                    val c = radius * 0.14f
                    box.set(cx - g - s, cy - g - s, cx - g, cy - g)
                    iconPath.addRoundRect(box, c, c, Path.Direction.CW)
                    box.set(cx + g, cy - g - s, cx + g + s, cy - g)
                    iconPath.addRoundRect(box, c, c, Path.Direction.CW)
                    box.set(cx - g - s, cy + g, cx - g, cy + g + s)
                    iconPath.addRoundRect(box, c, c, Path.Direction.CW)
                    box.set(cx + g, cy + g, cx + g + s, cy + g + s)
                    iconPath.addRoundRect(box, c, c, Path.Direction.CW)
                }
                ActionIcon.APP_SHORTCUT -> {
                    // Open-shortcut box with diagonal launch arrow fallback.
                    iconPath.moveTo(cx + radius * 0.05f, cy - radius * 0.72f)
                    iconPath.lineTo(cx - radius * 0.72f, cy - radius * 0.72f)
                    iconPath.lineTo(cx - radius * 0.72f, cy + radius * 0.72f)
                    iconPath.lineTo(cx + radius * 0.72f, cy + radius * 0.72f)
                    iconPath.lineTo(cx + radius * 0.72f, cy - radius * 0.05f)
                    iconPath.moveTo(cx - radius * 0.15f, cy + radius * 0.15f)
                    iconPath.lineTo(cx + radius * 0.75f, cy - radius * 0.75f)
                    iconPath.moveTo(cx + radius * 0.25f, cy - radius * 0.75f)
                    iconPath.lineTo(cx + radius * 0.75f, cy - radius * 0.75f)
                    iconPath.lineTo(cx + radius * 0.75f, cy - radius * 0.25f)
                }
                ActionIcon.APP_ACTIVITY -> {
                    // Window frame with title bar fallback for custom activity launches.
                    box.set(cx - radius * 0.8f, cy - radius * 0.65f, cx + radius * 0.8f, cy + radius * 0.65f)
                    iconPath.addRoundRect(box, radius * 0.18f, radius * 0.18f, Path.Direction.CW)
                    iconPath.moveTo(cx - radius * 0.8f, cy - radius * 0.22f)
                    iconPath.lineTo(cx + radius * 0.8f, cy - radius * 0.22f)
                }
            }
            canvas.drawPath(iconPath, icon)
        }

        private fun drawLabel(canvas: Canvas, headX: Float, headY: Float, headRadius: Float) {
            val text = fittedLabel ?: return
            val alpha = motion.iconAlpha.value.coerceIn(0f, 1f)
            if (alpha <= 0.05f || glyph == ActionIcon.NONE) return
            val padH = LABEL_PAD_H_DP * density
            val padV = LABEL_PAD_V_DP * density
            val gap = LABEL_GAP_DP * density
            val pillW = fittedLabelWidth + padH * 2f
            val pillH = labelTextHeight + padV * 2f
            val margin = 4f * density

            val left: Float
            val top: Float
            when (edge) {
                ScreenEdge.LEFT -> {
                    left = (headX + headRadius + gap).coerceIn(margin, (width - pillW - margin).coerceAtLeast(margin))
                    top = (headY - pillH / 2f).coerceIn(margin, (height - pillH - margin).coerceAtLeast(margin))
                }
                ScreenEdge.RIGHT -> {
                    left = (headX - headRadius - gap - pillW).coerceIn(margin, (width - pillW - margin).coerceAtLeast(margin))
                    top = (headY - pillH / 2f).coerceIn(margin, (height - pillH - margin).coerceAtLeast(margin))
                }
                ScreenEdge.BOTTOM -> {
                    left = (headX - pillW / 2f).coerceIn(margin, (width - pillW - margin).coerceAtLeast(margin))
                    top = (headY - headRadius - gap - pillH).coerceIn(margin, (height - pillH - margin).coerceAtLeast(margin))
                }
            }
            pillBox.set(left, top, left + pillW, top + pillH)
            labelFill.alpha = (alpha * 235f).toInt()
            labelText.alpha = (alpha * 255f).toInt()
            val radius = pillH / 2f
            canvas.drawRoundRect(pillBox, radius, radius, labelFill)
            val baseline = top + padV - labelAscent
            canvas.drawText(text, left + padH, baseline, labelText)
        }

        private companion object {
            const val ICON_STROKE_DP = 1.8f

            /** The drawn vector icon fills most, not all, of the head. */
            const val ICON_FILL = 0.6f

            /** Circular app/shortcut bitmap fill inside the head, keeping a clean rim. */
            const val APP_ICON_FILL = 0.74f

            const val MIN_DRAWN_PX = 0.5f

            const val LABEL_TEXT_DP = 12f
            const val LABEL_PAD_H_DP = 10f
            const val LABEL_PAD_V_DP = 5f
            const val LABEL_GAP_DP = 8f
            const val LABEL_MAX_TEXT_DP = 124f
        }
    }

    private companion object {
        const val TAG = "NavGesture"

        /** Room past the tallest drop for its wobble (about 13% over). */
        const val MARGIN_DP = 10f

        /** Extra bubble window depth when showing compact action labels beside the head. */
        const val LABEL_SIDE_EXTRA_DP = 160f
        const val LABEL_BOTTOM_EXTRA_DP = 44f

        fun resolvePalette(context: Context, color: BubbleColor): Pair<Int, Int> = when (color) {
            BubbleColor.BLACK -> Color.BLACK to Color.WHITE
            BubbleColor.DYNAMIC -> {
                val accent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching { context.getColor(android.R.color.system_accent1_600) }
                        .getOrDefault(0xFF2563EB.toInt())
                } else {
                    0xFF2563EB.toInt()
                }
                accent to Color.WHITE
            }
            BubbleColor.BLUE -> 0xFF2563EB.toInt() to Color.WHITE
            BubbleColor.PURPLE -> 0xFF7C3AED.toInt() to Color.WHITE
            BubbleColor.TEAL -> 0xFF0D9488.toInt() to Color.WHITE
            BubbleColor.WHITE -> 0xFFF8FAFC.toInt() to 0xFF111827.toInt()
        }
    }
}
