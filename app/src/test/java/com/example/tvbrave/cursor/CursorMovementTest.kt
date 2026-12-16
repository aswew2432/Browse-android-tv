package com.example.tvbrave.cursor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CursorMovementTest {

    private val width = 1000f
    private val height = 600f

    @Test
    fun `first frame moves at base speed`() {
        val result = CursorMovement.move(
            CursorMovement.State(100f, 100f),
            dirX = 1, dirY = 0,
            width = width, height = height
        )
        assertEquals(CursorMovement.BASE_SPEED, result.x - 100f, 0.001f)
        assertEquals(CursorMovement.BASE_SPEED, result.speed, 0.001f)
    }

    @Test
    fun `speed ramps up while held`() {
        var state = CursorMovement.State(100f, 100f)
        state = CursorMovement.move(state, 1, 0, width, height).toState()
        state = CursorMovement.move(state, 1, 0, width, height).toState()
        val result = CursorMovement.move(state, 1, 0, width, height)
        assertEquals(CursorMovement.BASE_SPEED + 2 * CursorMovement.ACCELERATION, result.speed, 0.001f)
    }

    @Test
    fun `speed never exceeds max`() {
        var state = CursorMovement.State(100f, 100f)
        repeat(200) {
            state = CursorMovement.move(state, 1, 0, width, height).toState()
        }
        assertTrue(state.speed <= CursorMovement.MAX_SPEED + 0.001f)
        assertEquals(CursorMovement.MAX_SPEED, state.speed, 0.001f)
    }

    @Test
    fun `cursor clamps at horizontal edges`() {
        val result = CursorMovement.move(
            CursorMovement.State(width - 2f, 100f),
            dirX = 1, dirY = 0,
            width = width, height = height
        )
        assertEquals(width, result.x, 0.001f)

        val left = CursorMovement.move(
            CursorMovement.State(2f, 100f),
            dirX = -1, dirY = 0,
            width = width, height = height
        )
        assertEquals(0f, left.x, 0.001f)
    }

    @Test
    fun `top edge scrolls instead of moving`() {
        val result = CursorMovement.move(
            CursorMovement.State(500f, 0f),
            dirX = 0, dirY = -1,
            width = width, height = height
        )
        assertEquals(0f, result.y, 0.001f)
        assertTrue(result.scrollDelta < 0f)
        assertEquals(-CursorMovement.BASE_SPEED, result.scrollDelta, 0.001f)
    }

    @Test
    fun `bottom edge scrolls instead of moving`() {
        val result = CursorMovement.move(
            CursorMovement.State(500f, height),
            dirX = 0, dirY = 1,
            width = width, height = height
        )
        assertEquals(height, result.y, 0.001f)
        assertEquals(CursorMovement.BASE_SPEED, result.scrollDelta, 0.001f)
    }

    @Test
    fun `diagonal movement stays inside viewport`() {
        var state = CursorMovement.State(5f, 5f)
        repeat(50) {
            val r = CursorMovement.move(state, -1, -1, width, height)
            state = r.toState()
        }
        assertEquals(0f, state.x, 0.001f)
        assertEquals(0f, state.y, 0.001f)
    }

    @Test
    fun `speed ramp resets after idle`() {
        var state = CursorMovement.State(100f, 100f)
        repeat(30) {
            state = CursorMovement.move(state, 1, 0, width, height).toState()
        }
        assertTrue(state.speed > CursorMovement.BASE_SPEED)

        // Hold still long enough for the ramp to reset.
        repeat(CursorMovement.RAMP_RESET_FRAMES) {
            state = CursorMovement.move(state, 0, 0, width, height).toState()
        }
        assertEquals(0f, state.speed, 0.001f)

        // Next move starts from base speed again.
        val result = CursorMovement.move(state, 1, 0, width, height)
        assertEquals(CursorMovement.BASE_SPEED, result.speed, 0.001f)
    }

    @Test
    fun `speed scale multiplies movement but not stored ramp`() {
        val result = CursorMovement.move(
            CursorMovement.State(100f, 100f),
            dirX = 1, dirY = 0,
            width = width, height = height,
            speedScale = 2f
        )
        assertEquals(2 * CursorMovement.BASE_SPEED, result.x - 100f, 0.001f)
        assertEquals(CursorMovement.BASE_SPEED, result.speed, 0.001f)
    }

    @Test
    fun `clamp keeps positions inside viewport`() {
        val (x, y) = CursorMovement.clamp(-50f, 9999f, width, height)
        assertEquals(0f, x, 0.001f)
        assertEquals(height, y, 0.001f)
    }

    private fun CursorMovement.Result.toState(): CursorMovement.State =
        CursorMovement.State(x, y, speed, idleFrames)
}
