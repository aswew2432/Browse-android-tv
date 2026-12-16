package com.example.tvbrave.cursor

/**
 * Pure (JVM-testable) cursor movement math.
 *
 * Movement runs per animation frame while a D-pad direction is held:
 * speed starts at [BASE_SPEED] px/frame and ramps up to [MAX_SPEED] px/frame.
 * When the cursor is pinned against the top/bottom edge, further movement in
 * that direction scrolls the page instead ([Result.scrollDelta]).
 */
object CursorMovement {

    const val BASE_SPEED = 8f
    const val MAX_SPEED = 40f

    /** Speed increase per frame of continuous movement. */
    const val ACCELERATION = 1.2f

    /** Frames of inactivity after which the speed ramp resets. */
    const val RAMP_RESET_FRAMES = 6

    data class State(
        val x: Float,
        val y: Float,
        val speed: Float = 0f,
        val idleFrames: Int = 0
    )

    data class Result(
        val x: Float,
        val y: Float,
        val speed: Float,
        val idleFrames: Int,
        val scrollDelta: Float
    )

    /**
     * Advances the cursor by one frame.
     *
     * @param dirX -1 left, +1 right, 0 none.
     * @param dirY -1 up, +1 down, 0 none.
     * @param width viewport width in px.
     * @param height viewport height in px.
     * @param speedScale user setting multiplier (0.5..2.0).
     */
    fun move(
        state: State,
        dirX: Int,
        dirY: Int,
        width: Float,
        height: Float,
        speedScale: Float = 1f
    ): Result {
        val moving = dirX != 0 || dirY != 0
        if (!moving) {
            // Idle: count frames so the acceleration ramp can reset.
            val idle = state.idleFrames + 1
            return if (idle >= RAMP_RESET_FRAMES) {
                Result(state.x, state.y, 0f, idle, 0f)
            } else {
                Result(state.x, state.y, state.speed, idle, 0f)
            }
        }

        val speed = minOf(
            MAX_SPEED,
            if (state.speed <= 0f) BASE_SPEED else state.speed + ACCELERATION
        ) * speedScale.coerceIn(0.1f, 4f)

        var scrollDelta = 0f

        // Horizontal: clamp at left/right edges.
        var x = state.x + dirX * speed
        if (x < 0f) x = 0f
        if (x > width) x = width

        // Vertical: at the top/bottom edge, scroll the page instead of moving.
        var y = state.y + dirY * speed
        if (y < 0f) {
            scrollDelta = y // negative => scroll content up (towards page top)
            y = 0f
        } else if (y > height) {
            scrollDelta = y - height // positive => scroll content down
            y = height
        }

        return Result(x, y, speed / speedScale.coerceIn(0.1f, 4f), 0f, scrollDelta)
    }

    /** Clamps a raw position (e.g. from a real mouse) into the viewport. */
    fun clamp(x: Float, y: Float, width: Float, height: Float): Pair<Float, Float> =
        Pair(x.coerceIn(0f, width), y.coerceIn(0f, height))
}
