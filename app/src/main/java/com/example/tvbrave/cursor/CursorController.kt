package com.example.tvbrave.cursor

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup

/**
 * Bridges D-pad input to the [CursorView]: movement with hold-to-accelerate,
 * edge scrolling, synthetic click dispatch to whatever is under the cursor,
 * and auto-hide after inactivity.
 */
class CursorController(
    private val root: ViewGroup,
    private val cursorView: CursorView
) {
    /** Invoked when the cursor pushes past the top/bottom edge; the owner
     *  wires this to scroll the current page (px, negative = towards top). */
    var onEdgeScroll: ((deltaY: Float) -> Unit)? = null

    /** Invoked on every cursor movement (used for edge reveals etc.). */
    var onCursorMoved: ((x: Float, y: Float) -> Unit)? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val choreographer = Choreographer.getInstance()

    private var state = CursorMovement.State(0f, 0f)

    private val heldDirections = mutableSetOf<Int>()
    private var frameLoopRunning = false

    private var speedScale = 1f

    private var clickDownTime = 0L
    private var clickPending = false

    private var autoHideMs = DEFAULT_AUTO_HIDE_MS
    private var hidden = false

    private val autoHideRunnable = Runnable { hide() }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!frameLoopRunning) return
            step()
            choreographer.postFrameCallback(this)
        }
    }

    init {
        cursorView.post {
            val w = root.width.toFloat()
            val h = root.height.toFloat()
            state = CursorMovement.State(w / 2f, h / 2f)
            cursorView.setPosition(state.x, state.y)
        }
    }

    // ---- Configuration ----

    fun setSpeedScale(scale: Float) {
        speedScale = scale.coerceIn(0.25f, 3f)
    }

    fun setAutoHide(ms: Long) {
        autoHideMs = ms
    }

    fun setPointerSize(dp: Float) = cursorView.setPointerSize(dp)
    fun setPointerColor(color: Int) = cursorView.setPointerColor(color)

    fun position(): Pair<Float, Float> = Pair(state.x, state.y)

    /** Jump the cursor to an absolute position (real mouse input). */
    fun moveTo(x: Float, y: Float) {
        val width = root.width.toFloat()
        val height = root.height.toFloat()
        if (width <= 0f || height <= 0f) return
        val (cx, cy) = CursorMovement.clamp(x, y, width, height)
        state = state.copy(x = cx, y = cy)
        cursorView.setPosition(cx, cy)
        onCursorMoved?.invoke(cx, cy)
        bumpActivity()
    }

    // ---- Input ----

    fun onDirectionDown(direction: Int) {
        heldDirections.add(direction)
        startFrameLoop()
        bumpActivity()
    }

    fun onDirectionUp(direction: Int) {
        heldDirections.remove(direction)
        if (heldDirections.isEmpty()) {
            stopFrameLoop()
        }
        bumpActivity()
    }

    /** CENTER / ENTER pressed: start click (dispatch ACTION_DOWN under cursor). */
    fun onCenterDown() {
        bumpActivity()
        clickDownTime = SystemClock.uptimeMillis()
        clickPending = true
        dispatchTouch(MotionEvent.ACTION_DOWN)
    }

    /** CENTER / ENTER released: finish the click. Long holds become long-clicks. */
    fun onCenterUp() {
        bumpActivity()
        if (!clickPending) return
        clickPending = false
        dispatchTouch(MotionEvent.ACTION_UP)
    }

    /** Any input makes the cursor visible again. */
    fun bumpActivity() {
        if (hidden) {
            hidden = false
            cursorView.alpha = 1f
            cursorView.visibility = View.VISIBLE
        }
        mainHandler.removeCallbacks(autoHideRunnable)
        if (autoHideMs > 0) {
            mainHandler.postDelayed(autoHideRunnable, autoHideMs)
        }
    }

    fun hide() {
        hidden = true
        cursorView.alpha = 0f
    }

    fun destroy() {
        stopFrameLoop()
        mainHandler.removeCallbacksAndMessages(null)
    }

    // ---- Internals ----

    private fun startFrameLoop() {
        if (frameLoopRunning) return
        frameLoopRunning = true
        choreographer.postFrameCallback(frameCallback)
    }

    private fun stopFrameLoop() {
        frameLoopRunning = false
        choreographer.removeFrameCallback(frameCallback)
        // Reset the speed ramp when all directions are released.
        state = state.copy(speed = 0f, idleFrames = 0)
    }

    private fun step() {
        val dirX =
            (if (heldDirections.contains(Dir.RIGHT)) 1 else 0) -
                (if (heldDirections.contains(Dir.LEFT)) 1 else 0)
        val dirY =
            (if (heldDirections.contains(Dir.DOWN)) 1 else 0) -
                (if (heldDirections.contains(Dir.UP)) 1 else 0)

        val width = root.width.toFloat()
        val height = root.height.toFloat()
        if (width <= 0f || height <= 0f) return

        val result = CursorMovement.move(state, dirX, dirY, width, height, speedScale)
        state = CursorMovement.State(result.x, result.y, result.speed, result.idleFrames)
        cursorView.setPosition(result.x, result.y)
        onCursorMoved?.invoke(result.x, result.y)

        if (result.scrollDelta != 0f) {
            onEdgeScroll?.invoke(result.scrollDelta)
        }
    }

    private fun dispatchTouch(action: Int) {
        val now = SystemClock.uptimeMillis()
        val eventTime = if (action == MotionEvent.ACTION_DOWN) now else maxOf(now, clickDownTime)
        val event = MotionEvent.obtain(clickDownTime, eventTime, action, state.x, state.y, 0)
        event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        root.dispatchTouchEvent(event)
        event.recycle()
    }

    object Dir {
        const val LEFT = 0
        const val UP = 1
        const val RIGHT = 2
        const val DOWN = 3
    }

    companion object {
        const val DEFAULT_AUTO_HIDE_MS = 5_000L
    }
}
