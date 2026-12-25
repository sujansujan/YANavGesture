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
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.vijayyaso.navgesture.R
import com.vijayyaso.navgesture.demo.DemoMiss
import com.vijayyaso.navgesture.demo.DemoResult
import com.vijayyaso.navgesture.diagnostics.ServiceLog
import com.vijayyaso.navgesture.gesture.ConfirmVerdict
import com.vijayyaso.navgesture.gesture.GestureAction
import com.vijayyaso.navgesture.gesture.GestureConfiguration
import com.vijayyaso.navgesture.gesture.GestureTracker
import com.vijayyaso.navgesture.gesture.HapticGate
import com.vijayyaso.navgesture.gesture.HapticStyle
import com.vijayyaso.navgesture.gesture.LandscapeConfirm
import com.vijayyaso.navgesture.gesture.RejectionReason
import com.vijayyaso.navgesture.gesture.ScreenEdge
import com.vijayyaso.navgesture.gesture.SlotId
import com.vijayyaso.navgesture.gesture.SwipeAction
import com.vijayyaso.navgesture.gesture.SwipeKind
import com.vijayyaso.navgesture.gesture.SwipeSlots
import com.vijayyaso.navgesture.gesture.TouchRecording
import com.vijayyaso.navgesture.gesture.TouchSample
import com.vijayyaso.navgesture.gesture.TrackerAction
import java.util.concurrent.ConcurrentHashMap

/**
 * Captures raw touches in thin strips along the screen edges and feeds them to a
 * per-edge [GestureTracker].
 *
 * A plain [android.accessibilityservice.AccessibilityService] receives no arbitrary
 * [MotionEvent]s, hence real windows; `TYPE_ACCESSIBILITY_OVERLAY` needs no
 * `SYSTEM_ALERT_WINDOW` permission. A strip must consume `ACTION_DOWN` to see whether a
 * swipe develops, so a touch that is not a gesture goes to [TouchReplayer] instead of
 * being swallowed.
 *
 * While a finger holds a strip, every strip goes `FLAG_NOT_TOUCHABLE` **and** alpha 0.
 * Applying it at `ACTION_DOWN` gives the asynchronous window update the whole touch to
 * take effect, since window changes only affect the targeting of *new* touches; alpha 0
 * because a visible non-touchable overlay still counts toward Android's
 * obscuring-opacity cap, and an injected touch under one is discarded as untrusted.
 */
internal class EdgeTouchOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val replayer: TouchReplayer,
    private val onGestureAction: (GestureAction, ScreenEdge) -> Unit,
    private val switcher: AppSwitcher,
    private val favourites: () -> List<String>,
    /** Runs an action that waited for the settle delay and is not an app list. */
    private val onAction: (SwipeAction) -> Unit,
    private val layout: OverlayLayout = OverlayLayout(),
) {

    private var configuration = GestureConfiguration()

    private var currentGeometry: ScreenGeometry? = null

    private val strips = mutableMapOf<ScreenEdge, View>()

    private val bubbles = mutableMapOf<ScreenEdge, FluidBubbleOverlay>()

    private var imeBottomPx = 0

    // Preloaded bitmaps and labels for slots so the bubble renders icons/pills with 0 touch latency.
    // Preserved across reinstalls at the same density so settings edits / rotations don't re-decode or re-dump.
    private val actionIcons = ConcurrentHashMap<String, Bitmap>()
    private val actionLabels = ConcurrentHashMap<String, String>()
    private var cachedIconSizePx = 0

    private var switcherPanel: SwitcherPanelOverlay? = null
    private var switcherController: EdgeSwitcherController? = null

    private val hold = StreamHold(StreamHold.STUCK_STREAM_MS)

    /** True while an edge touch stream or replay currently holds the strips. */
    val isTouchActive: Boolean get() = hold.held

    private var heldEdge: ScreenEdge? = null

    // Owned here rather than by a strip, so a pending pill is kept across a reinstall.
    private val confirmation = LandscapeConfirm()

    private var pill: ConfirmPillOverlay? = null

    private var pillVisible = false

    private val handler = Handler(Looper.getMainLooper())

    private val pillExpiry = Runnable(::onPillTimeout)

    private val stuckCheck = Runnable(::onStuckCheck)

    // The stream that started while live practice held the gate: the first reading of the gate.
    private var practiceStream = 0L

    // The stream that already reported its one result to the practice page.
    private var reportedStream = 0L

    fun install(configuration: GestureConfiguration, geometry: ScreenGeometry) {
        remove(clearMetadata = false)
        this.configuration = configuration
        this.currentGeometry = geometry
        this.imeBottomPx = 0
        val installed = InstalledStrips(configuration, geometry.landscape)
        confirmation.configure(configuration.landscapeConfirmEnabled, geometry.landscape)
        if (configuration.landscapeConfirmEnabled && geometry.landscape) {
            pill = ConfirmPillOverlay(context, windowManager, geometry).also { it.install() }
        }
        syncPill(restored = true)

        // Built only when something can open it: the bottom drag, or a swipe or corner set to a list.
        val listAction = configuration.slots.holds { it.needsListPanel } ||
            listOf(configuration.leftCornerShortcut, configuration.rightCornerShortcut).any { it.needsListPanel }
        if (configuration.edgeAppListEnabled || listAction) {
            val stripPx = (configuration.edgeWidthDp * geometry.density).toInt() + geometry.navBottomPx
            val panel = SwitcherPanelOverlay(context, windowManager, geometry, stripPx).also { it.install() }
            switcherPanel = panel
            switcherController = EdgeSwitcherController(
                panel = panel,
                switcher = switcher,
                favourites = favourites,
                density = geometry.density,
                style = configuration.appListStyle,
                stepDp = configuration.switcherStepDp,
                adaptiveSpeed = configuration.switcherAdaptiveSpeed,
                practiceReport = ::sendToPractice,
            ) { feedback ->
                if (configuration.hapticFeedbackEnabled) {
                    strips.values.firstOrNull()?.performHapticFeedback(feedback)
                }
            }
        }

        // A side with nothing to run has no strip, so the app underneath gets its touches.
        val edges = buildList {
            if (configuration.slots.edgeInUse(ScreenEdge.LEFT)) add(ScreenEdge.LEFT)
            if (configuration.slots.edgeInUse(ScreenEdge.RIGHT)) add(ScreenEdge.RIGHT)
            add(ScreenEdge.BOTTOM)
        }

        val sizePx = (BUBBLE_ICON_DP * geometry.density).toInt().coerceAtLeast(1)
        if (cachedIconSizePx != sizePx) {
            actionIcons.clear()
            cachedIconSizePx = sizePx
        }
        preloadActionMetadata(configuration, sizePx, actionIcons, actionLabels)

        for (edge in edges) {
            bubbles[edge] = FluidBubbleOverlay(
                context = context,
                windowManager = windowManager,
                edge = edge,
                geometry = geometry,
                iconFor = { action -> actionIcons[action.id] },
                labelFor = { action -> actionLabels[action.id] ?: fallbackActionLabel(action) },
                bubbleColor = configuration.bubbleColor,
                bubbleOpacity = configuration.bubbleOpacity,
                showLabel = configuration.bubbleShowLabel,
            ).also {
                it.install()
            }
            addStrip(edge, configuration, geometry)
        }
        StripPause.listen(::applyInteractivity)
        applyInteractivity()
        // The exact settings these strips were built with, for the live practice page's steps.
        PracticeSession.setStrips(installed)
    }

    /** Clears cached bubble icons and labels for a package that was updated or removed. */
    fun invalidatePackageMetadata(packageName: String) {
        val prefixes = listOf("app:$packageName", "shortcut:$packageName/", "activity:$packageName/")
        actionIcons.keys.removeIf { key -> prefixes.any { key == it || key.startsWith(it) } }
        actionLabels.keys.removeIf { key -> prefixes.any { key == it || key.startsWith(it) } }
    }

    fun remove(clearMetadata: Boolean = true) {
        PracticeSession.setStrips(null)
        StripPause.listen(null)
        imeBottomPx = 0
        currentGeometry = null
        switcherController?.cancel()
        switcherController = null
        switcherPanel?.remove()
        switcherPanel = null
        strips.values.forEach { view ->
            (view as? TouchCaptureView)?.dispose()
            runCatching { windowManager.removeView(view) }
        }
        strips.clear()
        bubbles.values.forEach(FluidBubbleOverlay::remove)
        bubbles.clear()
        if (clearMetadata) {
            actionIcons.clear()
            actionLabels.clear()
            cachedIconSizePx = 0
        }
        handler.removeCallbacks(pillExpiry)
        handler.removeCallbacks(stuckCheck)
        pill?.remove()
        pill = null
        pillVisible = false
        // Detaching kills any in-flight stream and its UP. The new token also keeps a replay
        // still in flight from freeing the next install's strips mid-touch.
        hold.reset()
        heldEdge = null
        practiceStream = 0L
        // That stream's end never comes, so a pill it kept up returns to its timer.
        confirmation.onTouchLost()
    }

    private fun addStrip(
        edge: ScreenEdge,
        configuration: GestureConfiguration,
        geometry: ScreenGeometry,
    ) {
        val baseSpan = if (edge != ScreenEdge.BOTTOM) {
            layout.sideVerticalSpan(
                screenHeightPx = geometry.heightPx,
                imeBottomPx = 0,
                lengthPercent = configuration.sideHeightPercent(edge),
                positionPercent = configuration.sidePositionPercent(edge),
            )
        } else {
            null
        }
        val view = TouchCaptureView(
            context = context,
            edge = edge,
            tracker = GestureTracker(
                edge,
                configuration,
                geometry.density,
                // Display coordinates, like the rawX the tracker is fed.
                handleCenterXPx = if (edge == ScreenEdge.BOTTOM) geometry.widthPx / 2f else null,
                screenHeightPx = geometry.heightPx.toFloat(),
                screenWidthPx = geometry.widthPx.toFloat(),
                sideMidYPx = baseSpan?.let { (top, height) -> top + height / 2f },
            ),
            hapticsEnabled = configuration.hapticFeedbackEnabled,
            hapticStyle = configuration.hapticStyle,
            bubble = bubbles[edge],
            controller = switcherController,
            dragListEnabled = configuration.edgeAppListEnabled,
            onStreamStart = { onStreamStart(edge) },
            onActivity = ::onActivity,
            admit = { stream, action -> hold.isCurrent(stream) && admit(action, edge) },
            admitList = { stream -> hold.isCurrent(stream) && admitList(edge) },
            onFire = { stream, action -> if (hold.isCurrent(stream)) onFire(action, edge, stream) },
            onUnused = { stream, samples, reason -> onUnused(edge, stream, samples, reason) },
            onMiss = { stream, reason ->
                if (hold.isCurrent(stream) && inPractice(stream)) report(stream, PracticeEvent.Missed(reason))
            },
            practiceNow = ::inPractice,
            onStreamEnd = { stream -> endStream(edge, stream) },
        )
        val params = paramsFor(edge, configuration, geometry)
        runCatching {
            windowManager.addView(view, params)
            strips[edge] = view
            Log.i(TAG, "strip $edge installed ${params.width}x${params.height} y=${params.y} geometry=$geometry")
        }.onFailure { Log.e(TAG, "Could not add $edge strip", it) }
    }

    private fun paramsFor(
        edge: ScreenEdge,
        configuration: GestureConfiguration,
        geometry: ScreenGeometry,
    ): WindowManager.LayoutParams {
        val thicknessPx = (configuration.edgeWidthDp * geometry.density).toInt().coerceAtLeast(1)

        val sideSpan = layout.sideVerticalSpan(
            screenHeightPx = geometry.heightPx,
            imeBottomPx = if (configuration.keyboardAwareStrips) imeBottomPx else 0,
            minHeightPx = (MIN_KEYBOARD_STRIP_DP * geometry.density).toInt(),
            lengthPercent = configuration.sideHeightPercent(edge),
            positionPercent = configuration.sidePositionPercent(edge),
        )
        // Each strip is extended across its own edge's navigation-bar inset: the bar is
        // slippery, so a swipe starting on it lands on us only after leaving the bar.
        val (widthPx, heightPx, gravity) = when (edge) {
            ScreenEdge.LEFT -> Triple(
                thicknessPx + geometry.navLeftPx,
                sideSpan.second,
                Gravity.START or Gravity.TOP,
            )
            ScreenEdge.RIGHT -> Triple(
                thicknessPx + geometry.navRightPx,
                sideSpan.second,
                Gravity.END or Gravity.TOP,
            )
            ScreenEdge.BOTTOM -> Triple(
                bottomSpan(configuration, geometry).let { (left, right) -> right - left }.coerceAtLeast(1),
                thicknessPx + geometry.navBottomPx,
                Gravity.BOTTOM or Gravity.LEFT,
            )
        }

        return WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.gravity = gravity
            // Without this the strip is pushed inside the inset it was just extended across.
            fitInsetsTypes = 0
            if (edge == ScreenEdge.BOTTOM) {
                x = bottomSpan(configuration, geometry).first
            } else {
                y = sideSpan.first
            }
        }
    }

    /** Adjusts the left and right touch strips so they stop cleanly above the soft keyboard. */
    fun updateImeHeight(newImeBottomPx: Int) {
        val clamped = newImeBottomPx.coerceAtLeast(0)
        if (imeBottomPx == clamped) return
        imeBottomPx = clamped
        val geometry = currentGeometry ?: return
        val effectiveIme = if (configuration.keyboardAwareStrips) imeBottomPx else 0
        val minHeightPx = (MIN_KEYBOARD_STRIP_DP * geometry.density).toInt()
        listOf(ScreenEdge.LEFT, ScreenEdge.RIGHT).forEach { edge ->
            val view = strips[edge] ?: return@forEach
            val params = view.layoutParams as? WindowManager.LayoutParams ?: return@forEach
            val (topPx, heightPx) = layout.sideVerticalSpan(
                screenHeightPx = geometry.heightPx,
                imeBottomPx = effectiveIme,
                minHeightPx = minHeightPx,
                lengthPercent = configuration.sideHeightPercent(edge),
                positionPercent = configuration.sidePositionPercent(edge),
            )
            if (params.y == topPx && params.height == heightPx) return@forEach
            params.y = topPx
            params.height = heightPx
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    /**
     * The bottom strip's left and right x. Centred and short of both corners, so they stay
     * natively touchable, except that a corner with a shortcut is covered to the screen edge.
     */
    private fun bottomSpan(configuration: GestureConfiguration, geometry: ScreenGeometry): Pair<Int, Int> {
        val margin = geometry.widthPx * (100 - layout.bottomLengthPercent) / 200
        val left = if (configuration.leftCornerShortcut != SwipeAction.None) 0 else margin
        val right = if (configuration.rightCornerShortcut != SwipeAction.None) {
            geometry.widthPx
        } else {
            geometry.widthPx - margin
        }
        return left to right
    }

    private fun onStreamStart(edge: ScreenEdge): Long {
        switcherController?.onStreamStart()
        bubbles.values.forEach(FluidBubbleOverlay::hide)
        val now = SystemClock.uptimeMillis()
        confirmation.onDown(edge, now)
        syncPill()
        val stream = hold.start(now)
        if (PracticeSession.isActive()) practiceStream = stream
        heldEdge = edge
        applyInteractivity()
        scheduleStuckCheck()
        return stream
    }

    private fun onActivity(stream: Long) {
        if (!hold.activity(stream, SystemClock.uptimeMillis())) return
        // The finger was only still, and its replay would be routed back into touchable strips.
        Log.w(TAG, "STREAM_HELD_AGAIN a touch event followed the stuck release")
        applyInteractivity()
        scheduleStuckCheck()
    }

    /** False when the gesture is held back behind the pill instead. */
    private fun admit(action: GestureAction, edge: ScreenEdge): Boolean {
        val verdict = confirmation.onFire(action, edge, SystemClock.uptimeMillis())
        syncPill()
        if (verdict is ConfirmVerdict.ShowPill) Log.i(TAG, "GESTURE_CONFIRM_SHOWN $edge ${action.id}")
        return verdict is ConfirmVerdict.Perform
    }

    /** False when the app list is held back behind the pill, like a guarded gesture. */
    private fun admitList(edge: ScreenEdge): Boolean {
        val verdict = confirmation.onOpenList(edge, SystemClock.uptimeMillis())
        syncPill()
        if (verdict is ConfirmVerdict.ShowPill) Log.i(TAG, "GESTURE_CONFIRM_SHOWN $edge AppList")
        return verdict is ConfirmVerdict.Perform
    }

    private fun onFire(action: GestureAction, edge: ScreenEdge, stream: Long) {
        // Live practice: the page gets the gesture, and nothing runs, not even later.
        if (inPractice(stream)) {
            catch(action, edge, stream)
            return
        }
        // Every corner action waits, as does any action that settles: the strips must be visible
        // again (HyperOS allows an app launch only then) and a screenshot must miss the bubble.
        if (action is GestureAction.Run && (action.slot is SlotId.Corner || action.action.settles)) {
            handler.postDelayed({ run(action.action) }, SETTLE_MS)
            return
        }
        // A list opens the panel, which only the overlay has.
        if (action is GestureAction.Run && action.action.needsListPanel) {
            run(action.action)
            return
        }
        onGestureAction(action, edge)
    }

    private fun run(action: SwipeAction) {
        when (action) {
            SwipeAction.None -> Unit
            SwipeAction.RecentsList -> switcherController?.openForTouch(recents = true)
            SwipeAction.FavouritesList -> switcherController?.openForTouch(recents = false)
            else -> onAction(action)
        }
    }

    private fun onUnused(edge: ScreenEdge, stream: Long, samples: List<TouchSample>, reason: RejectionReason) {
        if (!hold.isCurrent(stream)) return
        if (inPractice(stream)) {
            report(stream, PracticeEvent.Missed(DemoMiss.Rejected(reason)))
            // Only a tap is replayed in practice, into the page. Any other touch ends here, as a
            // skipped replay does, or the strips would stay given back.
            if (!isTap(samples)) {
                endStream(edge, stream)
                return
            }
        }
        if (!hold.mayReplay(stream)) {
            Log.d(TAG, "replay skipped, the strips were given back during this touch")
            endStream(edge, stream)
            return
        }
        confirmation.onReplayed(edge)
        syncPill(immediate = true)
        val dispatched = replayer.replay(samples) { releaseStream(stream, "replay done") }
        if (!dispatched) releaseStream(stream, "replay refused")
    }

    /** The gate's two readings: at this touch's DOWN, and now. Either one makes it practice. */
    private fun inPractice(stream: Long): Boolean =
        (stream != 0L && stream == practiceStream) || PracticeSession.isActive()

    /** A whole gesture in practice: the page shows it and nothing runs. */
    private fun catch(action: GestureAction, edge: ScreenEdge, stream: Long) {
        val result = when (action) {
            is GestureAction.Run -> DemoResult.Ran(action)
            GestureAction.CircleToSearch -> DemoResult.CircleToSearch
        }
        Log.i(TAG, "PRACTICE_CAUGHT $edge ${action.id}")
        report(stream, PracticeEvent.Caught(result, null))
    }

    /** One result per touch: the tracker can report a slow swipe as unused twice. */
    private fun report(stream: Long, event: PracticeEvent) {
        if (stream == reportedStream) return
        reportedStream = stream
        sendToPractice(event)
    }

    private fun sendToPractice(event: PracticeEvent) {
        if (event is PracticeEvent.Missed) Log.i(TAG, "PRACTICE_MISSED ${missName(event.reason)}")
        PracticeSession.emit(event)
    }

    // Enum names and fixed words, which R8 keeps; a class name would read as "a" in a release build.
    private fun missName(reason: DemoMiss): String = when (reason) {
        is DemoMiss.Rejected -> reason.reason.name
        DemoMiss.PulledBack -> "PULLED_BACK"
        DemoMiss.Cancelled -> "CANCELLED"
        DemoMiss.NotOnEdge -> "NOT_ON_EDGE"
    }

    private fun endStream(edge: ScreenEdge, stream: Long) {
        if (!hold.isCurrent(stream)) return
        confirmation.onStreamEnd(edge, SystemClock.uptimeMillis())
        syncPill()
        releaseStream(stream, "stream ended")
    }

    private fun onPillTimeout() {
        confirmation.expire(SystemClock.uptimeMillis())
        if (!confirmation.pillShown) Log.i(TAG, "GESTURE_CONFIRM_EXPIRED")
        syncPill()
    }

    // Brings the pill window and its expiry timer in line with the model.
    // [restored] marks a pill put back after a reinstall: it was already up, so it does not fade in.
    private fun syncPill(immediate: Boolean = false, restored: Boolean = false) {
        val expiresAt = confirmation.expiresAtMs
        val overlay = pill
        if (expiresAt != null && overlay != null) {
            if (!pillVisible) overlay.show(fade = !restored)
            pillVisible = true
            handler.removeCallbacks(pillExpiry)
            // No timer under a confirming touch: one already due would run again at once.
            confirmation.wakeAtMs?.let { handler.postAtTime(pillExpiry, it) }
            return
        }
        handler.removeCallbacks(pillExpiry)
        if (!pillVisible) return
        pillVisible = false
        if (immediate) overlay?.hide() else overlay?.fadeOut()
    }

    private fun releaseStream(stream: Long, reason: String) {
        if (!hold.release(stream)) {
            Log.d(TAG, "release ignored, stream no longer held ($reason)")
            return
        }
        handler.removeCallbacks(stuckCheck)
        applyInteractivity()
        Log.d(TAG, "stream released ($reason), strips interactive again")
    }

    private fun scheduleStuckCheck() {
        handler.removeCallbacks(stuckCheck)
        hold.deadlineMs?.let { handler.postAtTime(stuckCheck, it) }
    }

    // A stream the system ends without UP or CANCEL leaves every strip inert, since an inert
    // strip can no longer receive the event that releases it. Seen upstream on the Redmi 14
    // with all three strips held and no finger down.
    private fun onStuckCheck() {
        val now = SystemClock.uptimeMillis()
        if (!hold.expire(now)) {
            scheduleStuckCheck()
            return
        }
        // Edge and timing only: touch positions never leave memory.
        val event = "touch strips freed after ${StreamHold.STUCK_STREAM_MS} ms without a touch event"
        Log.w(TAG, "STREAM_STUCK $event, held by ${heldEdge ?: "none"}")
        ServiceLog.add(context, event)
        bubbles.values.forEach(FluidBubbleOverlay::hide)
        // The touch is over for its strip too: no pause poll, long press or open app list is
        // left behind, and a finger that was only still finds its later events ignored.
        heldEdge?.let { (strips[it] as? TouchCaptureView)?.dispose() }
        heldEdge?.let { confirmation.onStreamEnd(it, now) }
        syncPill()
        applyInteractivity()
    }

    /** See the class comment for why this is alpha 0 as well as non-touchable. */
    private fun applyInteractivity() {
        // The practice demo is in front: its swipes belong to the drawn phone.
        val interactive = !hold.held && !StripPause.paused
        strips.values.forEach { view ->
            val params = view.layoutParams as? WindowManager.LayoutParams ?: return@forEach
            val flags = if (interactive) {
                params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            val alpha = if (interactive) 1f else 0f
            if (flags == params.flags && params.alpha == alpha) return@forEach
            params.flags = flags
            params.alpha = alpha
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    /** Reads coordinates and timestamps only â€” never window content, text or keystrokes. */
    @SuppressLint("ViewConstructor")
    private class TouchCaptureView(
        context: Context,
        private val edge: ScreenEdge,
        private val tracker: GestureTracker,
        private val hapticsEnabled: Boolean,
        private val hapticStyle: HapticStyle,
        private val bubble: FluidBubbleOverlay?,
        private val controller: EdgeSwitcherController?,
        private val dragListEnabled: Boolean,
        private val onStreamStart: () -> Long,
        private val onActivity: (Long) -> Unit,
        private val admit: (Long, GestureAction) -> Boolean,
        private val admitList: (Long) -> Boolean,
        private val onFire: (Long, GestureAction) -> Unit,
        private val onUnused: (Long, List<TouchSample>, RejectionReason) -> Unit,
        /** A touch in live practice that ended with no gesture and no replay. */
        private val onMiss: (Long, DemoMiss) -> Unit,
        /** Whether the gate held for this stream, for an app list that opens in it. */
        private val practiceNow: (Long) -> Boolean,
        private val onStreamEnd: (Long) -> Unit,
    ) : View(context) {

        // The overlay's token for the touch in progress, so it can tell a stale callback apart.
        private var stream = 0L

        private val samples = TouchRecording(MAX_SAMPLES)
        private var abandoned = false
        private var switching = false
        private val haptics = HapticGate(edge)

        // MotionEvent times are uptime, so the pause and wait polls read the same clock.
        private val holdRunnable = Runnable {
            val action = tracker.onHoldElapsed(SystemClock.uptimeMillis())
            // The bubble swaps to the pause or wait action's icon on the poll that reaches it.
            samples.last?.let { bubble?.follow(action, it.xPx, it.yPx) }
            handle(action, replayable = false)
        }

        private val longPressRunnable =
            Runnable { handle(tracker.onLongPressElapsed(), replayable = false) }

        init {
            setBackgroundColor(Color.TRANSPARENT)
        }

        // Keep the platform's own back gesture off these pixels.
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w > 0 && h > 0) systemGestureExclusionRects = listOf(Rect(0, 0, w, h))
        }

        // Nothing here to click: a real tap is replayed to the app underneath instead.
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            // rawX/rawY are display coordinates, which is what the replay path expects.
            val sample = TouchSample(event.rawX, event.rawY, event.eventTime)
            if (event.actionMasked != MotionEvent.ACTION_DOWN) onActivity(stream)
            return when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    samples.clear()
                    abandoned = false
                    switching = false
                    haptics.reset()
                    samples.add(sample)
                    Log.d(TAG, "$edge DOWN at ${sample.xPx.toInt()},${sample.yPx.toInt()}")
                    stream = onStreamStart()
                    track(tracker.onDown(sample), sample, replayable = false)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!abandoned) {
                        samples.add(sample)
                        if (switching) controller?.move(sample) else
                            track(tracker.onMove(sample), sample, replayable = false)
                    }
                    true
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    // Never a navigation gesture, and replaying a partial pinch would be
                    // worse than dropping it.
                    Log.d(TAG, "$edge ABANDONED second pointer went down")
                    // An open list reports its own cancel when the controller closes it.
                    if (!abandoned && !switching) onMiss(stream, DemoMiss.Cancelled)
                    abandoned = true
                    switching = false
                    controller?.cancel()
                    bubble?.release()
                    cancelHold()
                    tracker.onCancel()
                    true
                }
                MotionEvent.ACTION_UP -> {
                    cancelHold()
                    if (switching) {
                        switching = false
                        tracker.onCancel()
                        samples.clear()
                        // HyperOS needs a visible accessibility strip to allow the launch.
                        // Restore it before release hides the panel and starts the activity.
                        onStreamEnd(stream)
                        controller?.release(sample)
                        return true
                    }
                    controller?.cancel()
                    // Every UP must end the stream, or the strips stay inert forever after
                    // the first gesture. Only a started replay defers the release.
                    val releaseDeferred = if (abandoned) {
                        false
                    } else {
                        samples.add(sample)
                        track(tracker.onUp(sample), sample, replayable = true)
                    }
                    samples.clear()
                    if (!releaseDeferred) onStreamEnd(stream)
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    // Commonly SystemUI when the touch began on the navigation bar, which
                    // sits above us in Z order.
                    Log.d(TAG, "$edge CANCELLED stream taken over by another window")
                    if (!abandoned && !switching) onMiss(stream, DemoMiss.Cancelled)
                    switching = false
                    controller?.cancel()
                    bubble?.release()
                    cancelHold()
                    tracker.onCancel()
                    samples.clear()
                    onStreamEnd(stream)
                    true
                }
                else -> false
            }
        }

        /**
         * [replayable] only on release: a mid-gesture rejection must not inject anything
         * while the finger is still down. Returns true when the release was deferred.
         */
        private fun handle(action: TrackerAction, replayable: Boolean): Boolean {
            val admitted = when (action) {
                is TrackerAction.Fire -> admit(stream, action.action)
                is TrackerAction.OpenSwitcher -> admitList(stream)
                else -> true
            }
            // An open list buzzes from the controller. A refused one buzzes like a refused Home:
            // nothing on this rise has ticked through the gate yet.
            val buzz = haptics.shouldTick(action) || (action is TrackerAction.OpenSwitcher && !admitted)
            // One buzz per gesture.
            when {
                !admitted && buzz -> confirmTick()
                !admitted || !buzz -> Unit
                action is TrackerAction.Fire && action.action == GestureAction.CircleToSearch -> longPressTick()
                // A reached wait/hold is a hold that landed, so it gets the same stronger buzz.
                action is TrackerAction.Pending && action.kind.isWait -> longPressTick()
                else -> tick()
            }
            when (action) {
                is TrackerAction.None -> Unit
                is TrackerAction.OpenSwitcher -> {
                    cancelHold()
                    if (admitted) {
                        // No replay follows a list open, so the drop may sink back into its edge.
                        bubble?.release()
                        switching = true
                        controller?.open(action, practice = practiceNow(stream))
                        samples.last?.let { controller?.move(it) }
                    } else {
                        // Behind the pill: the tracker owns the rest of the touch and returns
                        // nothing for it, so the release opens, fires and replays nothing.
                        bubble?.release()
                        controller?.cancel()
                    }
                }
                is TrackerAction.CornerReady -> {
                    // The diagonal is a shortcut now, not a Home swipe: the drop goes away.
                    cancelHold()
                    bubble?.release()
                    Log.i(TAG, "CORNER_READY ${action.corner}")
                }
                is TrackerAction.ScheduleLongPress -> {
                    removeCallbacks(longPressRunnable)
                    postDelayed(longPressRunnable, action.delayMs)
                }
                is TrackerAction.Armed -> {
                    // A swipe is under way, so this touch can no longer be a long press.
                    removeCallbacks(longPressRunnable)
                    Log.d(TAG, "$edge armed (hold poll=${action.scheduleHoldMs})")
                    // The rise is live and a sideways drag opens the app list, so say so: once, and
                    // only when the list is on and the arm did not already buzz (no pause action).
                    if (edge == ScreenEdge.BOTTOM && dragListEnabled && !buzz) confirmTick()
                    action.scheduleHoldMs?.let {
                        removeCallbacks(holdRunnable)
                        postDelayed(holdRunnable, it)
                    }
                }
                is TrackerAction.RearmHold -> {
                    removeCallbacks(holdRunnable)
                    postDelayed(holdRunnable, action.delayMs)
                }
                // The release now means another action (pause, long, wait or back to short); the gate
                // decides the tick. Moving on from a wait starts the still poll again.
                is TrackerAction.Pending -> {
                    Log.d(TAG, "$edge PENDING ${action.kind} ${action.action.id}")
                    action.scheduleHoldMs?.let {
                        removeCallbacks(holdRunnable)
                        postDelayed(holdRunnable, it)
                    }
                }
                is TrackerAction.Fire -> {
                    cancelHold()
                    if (admitted) {
                        // action.id, not ::class.simpleName - R8 obfuscates class names.
                        Log.i(TAG, "GESTURE_FIRED $edge ${action.action.id}")
                        onFire(stream, action.action)
                    }
                }
                is TrackerAction.Disarmed -> {
                    removeCallbacks(holdRunnable)
                    Log.d(TAG, "$edge disarmed, pulled back inside the trigger")
                }
                // Consumed rather than replayed: the app never asked for this swipe.
                is TrackerAction.Reverted -> {
                    Log.i(TAG, "GESTURE_REVERTED $edge")
                    onMiss(stream, DemoMiss.PulledBack)
                }
                is TrackerAction.Unused -> {
                    cancelHold()
                    Log.d(TAG, "$edge unused (${action.reason})")
                    if (replayable && !samples.isEmpty()) {
                        onUnused(stream, samples.snapshot(), action.reason)
                        return true
                    }
                    onMiss(stream, DemoMiss.Rejected(action.reason))
                }
            }
            return false
        }

        // The bubble moves first. A replay must never land under a visible window.
        private fun track(action: TrackerAction, sample: TouchSample, replayable: Boolean): Boolean {
            bubble?.follow(action, sample.xPx, sample.yPx)
            // Only a real swipe can pause into the app list, so a tap on the bottom strip
            // never pays for a package lookup. Arming happens once per gesture per edge.
            if (action is TrackerAction.Armed && dragListEnabled) controller?.prepare(edge)
            return handle(action, replayable)
        }

        /** Detaching or a stuck stream must invalidate callbacks even when the finger never sends UP. */
        fun dispose() {
            cancelHold()
            controller?.cancel()
            tracker.onCancel()
            switching = false
            abandoned = true
            samples.clear()
        }

        override fun onDetachedFromWindow() {
            dispose()
            super.onDetachedFromWindow()
        }

        // Both timers, since a long press left scheduled past the end of a touch would fire on it.
        private fun cancelHold() {
            removeCallbacks(holdRunnable)
            removeCallbacks(longPressRunnable)
        }

        /** View haptics rather than the Vibrator API: no VIBRATE permission needed. */
        private fun tick() {
            if (!hapticsEnabled) return
            val constant = when (hapticStyle) {
                HapticStyle.LIGHT -> HapticFeedbackConstants.CLOCK_TICK
                HapticStyle.DEFAULT -> HapticFeedbackConstants.GESTURE_START
                HapticStyle.STRONG -> HapticFeedbackConstants.LONG_PRESS
            }
            performHapticFeedback(constant)
        }

        /** Lighter than a gesture, since nothing happened yet. */
        private fun confirmTick() {
            if (!hapticsEnabled) return
            val constant = when (hapticStyle) {
                HapticStyle.LIGHT -> HapticFeedbackConstants.CLOCK_TICK
                HapticStyle.DEFAULT -> HapticFeedbackConstants.CLOCK_TICK
                HapticStyle.STRONG -> HapticFeedbackConstants.GESTURE_START
            }
            performHapticFeedback(constant)
        }

        /** The system's long-press buzz, so the hold reads as having landed. */
        private fun longPressTick() {
            if (!hapticsEnabled) return
            val constant = when (hapticStyle) {
                HapticStyle.LIGHT -> HapticFeedbackConstants.KEYBOARD_TAP
                HapticStyle.DEFAULT -> HapticFeedbackConstants.LONG_PRESS
                HapticStyle.STRONG -> HapticFeedbackConstants.REJECT
            }
            performHapticFeedback(constant)
        }

        private companion object {
            const val MAX_SAMPLES = 400
        }
    }

    private fun preloadActionMetadata(
        configuration: GestureConfiguration,
        sizePx: Int,
        targetIcons: ConcurrentHashMap<String, Bitmap>,
        targetLabels: ConcurrentHashMap<String, String>,
    ) {
        val actions = buildList {
            for (slot in SwipeSlots.ALL) {
                if (slot.zone in configuration.slots.zonesOf(slot.edge)) {
                    add(configuration.slots[slot])
                }
            }
            add(configuration.leftCornerShortcut)
            add(configuration.rightCornerShortcut)
        }.distinct()
        val needsLookup = actions.filter { action ->
            (action is SwipeAction.OpenApp || action is SwipeAction.AppShortcut || action is SwipeAction.AppActivity) &&
                (!targetIcons.containsKey(action.id) || !targetLabels.containsKey(action.id))
        }
        if (needsLookup.isEmpty()) return
        Thread(
            {
                val pm = context.packageManager
                for (action in needsLookup) {
                    val needIcon = !targetIcons.containsKey(action.id)
                    val needLabel = !targetLabels.containsKey(action.id)
                    when (action) {
                        is SwipeAction.OpenApp -> {
                            val info = runCatching { pm.getApplicationInfo(action.packageName, 0) }.getOrNull()
                            if (needIcon) {
                                val drawable = info?.let { runCatching { pm.getApplicationIcon(it) }.getOrNull() }
                                    ?: runCatching { pm.getApplicationIcon(action.packageName) }.getOrNull()
                                drawable?.let { renderIconBitmap(it, sizePx) }?.let { targetIcons[action.id] = it }
                            }
                            if (needLabel && info != null) {
                                val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrNull()
                                if (!label.isNullOrBlank()) targetLabels[action.id] = label
                            }
                        }
                        is SwipeAction.AppShortcut -> {
                            val shortcut = runCatching {
                                ShortcutCatalog.find(context, action.packageName, action.shortcutId)
                            }.getOrNull()
                            if (needIcon) {
                                val drawable = runCatching {
                                    shortcut?.let { ShortcutCatalog.icon(context, it) }
                                        ?: pm.getApplicationIcon(action.packageName)
                                }.getOrNull()
                                drawable?.let { renderIconBitmap(it, sizePx) }?.let { targetIcons[action.id] = it }
                            }
                            if (needLabel) {
                                val label = shortcut?.label ?: runCatching {
                                    pm.getApplicationLabel(pm.getApplicationInfo(action.packageName, 0)).toString()
                                }.getOrNull()
                                if (!label.isNullOrBlank()) targetLabels[action.id] = label
                            }
                        }
                        is SwipeAction.AppActivity -> {
                            if (needIcon) {
                                ActivityCatalog.icon(context, action.packageName, action.className)
                                    ?.let { renderIconBitmap(it, sizePx) }
                                    ?.let { targetIcons[action.id] = it }
                            }
                            if (needLabel) {
                                val label = ActivityCatalog.describe(
                                    context,
                                    action.packageName,
                                    action.className,
                                )?.second ?: ActivityCatalog.compactClassName(action.packageName, action.className)
                                if (label.isNotBlank()) targetLabels[action.id] = label
                            }
                        }
                        else -> Unit
                    }
                }
            },
            "NavGesture-bubble-icons",
        ).apply { isDaemon = true }.start()
    }

    private fun fallbackActionLabel(action: SwipeAction): String? = when (action) {
        SwipeAction.None -> null
        SwipeAction.Back -> context.getString(R.string.gesture_back_name)
        SwipeAction.Home -> context.getString(R.string.corner_home)
        SwipeAction.Recents -> context.getString(R.string.corner_recents)
        SwipeAction.RecentsList -> context.getString(R.string.corner_recents_list)
        SwipeAction.FavouritesList -> context.getString(R.string.corner_favourites_list)
        SwipeAction.PreviousApp -> context.getString(R.string.corner_previous_app)
        SwipeAction.Notifications -> context.getString(R.string.corner_notifications)
        SwipeAction.QuickSettings -> context.getString(R.string.corner_quick_settings)
        SwipeAction.Screenshot -> context.getString(R.string.corner_screenshot)
        SwipeAction.LockScreen -> context.getString(R.string.corner_lock_screen)
        SwipeAction.PowerMenu -> context.getString(R.string.corner_power_menu)
        SwipeAction.SplitScreen -> context.getString(R.string.corner_split_screen)
        SwipeAction.Torch -> context.getString(R.string.corner_torch)
        SwipeAction.Assist -> context.getString(R.string.corner_assist)
        is SwipeAction.TaskerTask -> action.taskName
        is SwipeAction.OpenApp -> action.packageName.substringAfterLast('.')
        is SwipeAction.AppShortcut -> action.shortcutId
        is SwipeAction.AppActivity -> ActivityCatalog.compactClassName(action.packageName, action.className)
    }

    private fun renderIconBitmap(drawable: Drawable, sizePx: Int): Bitmap? = runCatching {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        bitmap
    }.getOrNull()

    private companion object {
        const val TAG = "NavGesture"
        const val BUBBLE_ICON_DP = 24f

        /** Minimum side strip height kept above a very tall keyboard. */
        const val MIN_KEYBOARD_STRIP_DP = 72f

        /**
         * Wait before a settling action runs: the strips' return to visible is an async
         * window update, and an app launch is allowed only once a visible overlay is back.
         */
        const val SETTLE_MS = 80L
    }
}
