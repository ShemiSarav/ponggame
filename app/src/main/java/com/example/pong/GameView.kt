package com.example.pong

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/**
 * A custom [SurfaceView] implementing a simple Pong game from scratch.
 *
 * All game logic—updates, rendering, input, and physics—is contained within
 * this class to avoid the need for any external game framework. The game
 * runs on a separate thread to maintain a steady frame rate.
 */
class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private val thread = GameThread(holder, ::tick, ::render)
    private var widthPx: Int = 0
    private var heightPx: Int = 0

    // Paint objects reused between frames to avoid allocations
    private val bgPaint = Paint().apply { color = Color.rgb(15, 17, 22) }
    private val courtPaint = Paint().apply {
        color = Color.rgb(32, 35, 45)
        strokeWidth = 6f
    }
    private val paddlePaint = Paint().apply { color = Color.rgb(70, 200, 255) }
    private val enemyPaint = Paint().apply { color = Color.rgb(255, 90, 90) }
    private val ballPaint = Paint().apply { color = Color.WHITE }
    private val textPaint = Paint().apply {
        color = Color.WHITE
        isAntiAlias = true
        textSize = 64f
        typeface = Typeface.MONOSPACE
    }

    // Game constants
    private val paddleW = 24f
    private val paddleH = 220f
    private val paddleMargin = 36f
    private val ballR = 16f

    // Mutable game state
    private val player = RectF()
    private val enemy = RectF()
    private var playerTargetY: Float = 0f
    private var ballX: Float = 0f
    private var ballY: Float = 0f
    private var ballVX: Float = 0f
    private var ballVY: Float = 0f
    private var baseSpeed: Float = 820f
    private var scoreLeft: Int = 0
    private var scoreRight: Int = 0

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        // Nothing to do here; wait until surfaceChanged is called with size info
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
        widthPx = w
        heightPx = h
        resetWorld()
        thread.startIfNeeded()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        thread.stopSafely()
    }

    /** Resumes the game loop when the view becomes active. */
    fun resume() = thread.setRunning(true)

    /** Pauses the game loop when the view is inactive (e.g., on pause). */
    fun pause() = thread.setRunning(false)

    /**
     * Reset positions and velocities, optionally serving to the right.
     *
     * @param servingRight If true, serve towards the right player; otherwise left.
     */
    private fun resetWorld(servingRight: Boolean = true) {
        // Position paddles at their starting positions
        player.set(
            widthPx - paddleMargin - paddleW,
            heightPx / 2f - paddleH / 2f,
            widthPx - paddleMargin,
            heightPx / 2f + paddleH / 2f
        )
        enemy.set(
            paddleMargin,
            heightPx / 2f - paddleH / 2f,
            paddleMargin + paddleW,
            heightPx / 2f + paddleH / 2f
        )
        playerTargetY = player.centerY()

        // Reset ball position to center
        ballX = widthPx / 2f
        ballY = heightPx / 2f
        val dir = if (servingRight) 1f else -1f
        ballVX = dir * baseSpeed
        ballVY = (baseSpeed * 0.25f) * (if (Math.random() < 0.5) -1 else 1)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE) {
            // Only move the player when touching on the player's side (right half of screen)
            if (e.x > widthPx / 2f) {
                playerTargetY = e.y
            }
        }
        return true
    }

    // -- Game loop callback: update game state --
    private fun tick(dt: Float) {
        // Move the player paddle toward the desired touch Y coordinate
        val maxStep = 1400f * dt
        val delta = playerTargetY - player.centerY()
        val step = min(abs(delta), maxStep) * sign(delta.takeIf { it != 0f } ?: 1f)
        player.offset(0f, step)
        clampPaddle(player)

        // AI: move enemy paddle toward the ball with capped speed
        val aiDelta = ballY - enemy.centerY()
        val aiStep = min(abs(aiDelta), 1000f * dt) * sign(aiDelta.takeIf { it != 0f } ?: 1f)
        enemy.offset(0f, aiStep)
        clampPaddle(enemy)

        // Update ball position
        ballX += ballVX * dt
        ballY += ballVY * dt

        // Collide with top/bottom boundaries
        if (ballY - ballR < 0f) {
            ballY = ballR
            ballVY = abs(ballVY)
        }
        if (ballY + ballR > heightPx) {
            ballY = heightPx - ballR
            ballVY = -abs(ballVY)
        }

        // Collide with paddles; handle bounce and add spin based on hit position
        if (circleIntersectsRect(ballX, ballY, ballR, player)) {
            ballX = player.left - ballR
            ballVX = -abs(ballVX) * 1.03f
            addEnglishFromHit(player)
        } else if (circleIntersectsRect(ballX, ballY, ballR, enemy)) {
            ballX = enemy.right + ballR
            ballVX = abs(ballVX) * 1.03f
            addEnglishFromHit(enemy)
        }

        // Check scoring conditions: ball goes past paddle ends
        when {
            ballX < -ballR -> {
                scoreRight += 1
                baseSpeed = max(720f, baseSpeed * 0.98f)
                resetWorld(servingRight = true)
            }
            ballX > widthPx + ballR -> {
                scoreLeft += 1
                baseSpeed = max(720f, baseSpeed * 0.98f)
                resetWorld(servingRight = false)
            }
        }
    }

    /** Adjust ball Y velocity based on where it hit the paddle. */
    private fun addEnglishFromHit(p: RectF) {
        val offset = (ballY - p.centerY()) / (paddleH * 0.5f) // normalized range -1 to 1
        ballVY += offset * 250f
    }

    /**
     * Prevent paddles from leaving the screen by clamping their positions.
     */
    private fun clampPaddle(p: RectF) {
        val dyTop = -min(0f, p.top)
        val dyBot = max(0f, p.bottom - heightPx)
        if (dyTop != 0f) {
            p.offset(0f, dyTop)
        }
        if (dyBot != 0f) {
            p.offset(0f, -dyBot)
        }
    }

    /**
     * Check for collision between a circle and an axis-aligned rectangle.
     */
    private fun circleIntersectsRect(cx: Float, cy: Float, r: Float, rect: RectF): Boolean {
        val clampedX = max(rect.left, min(cx, rect.right))
        val clampedY = max(rect.top, min(cy, rect.bottom))
        val dx = cx - clampedX
        val dy = cy - clampedY
        return dx * dx + dy * dy <= r * r
    }

    // -- Game loop callback: draw to the provided canvas --
    private fun render(canvas: Canvas) {
        // Clear screen
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), bgPaint)

        // Draw dashed center line by drawing small segments down the court
        for (y in 0 until heightPx step 40) {
            canvas.drawLine(
                widthPx / 2f,
                y.toFloat(),
                widthPx / 2f,
                (y + 20).toFloat(),
                courtPaint
            )
        }

        // Draw paddles and ball
        canvas.drawRect(enemy, enemyPaint)
        canvas.drawRect(player, paddlePaint)
        canvas.drawCircle(ballX, ballY, ballR, ballPaint)

        // Draw score; left player's score on left side and right player's on right side
        canvas.drawText("${scoreLeft}", widthPx / 2f - 120f, 80f, textPaint)
        canvas.drawText("${scoreRight}", widthPx / 2f + 80f, 80f, textPaint)
    }

    /**
     * Inner thread class driving the game loop at a fixed rate.
     */
    private class GameThread(
        private val holder: SurfaceHolder,
        private val tick: (Float) -> Unit,
        private val render: (Canvas) -> Unit
    ) : Thread("GameLoop") {
        @Volatile
        private var running: Boolean = false
        private var started: Boolean = false

        fun startIfNeeded() {
            if (!started) {
                started = true
                start()
            }
        }

        fun setRunning(v: Boolean) {
            running = v
        }

        fun stopSafely() {
            running = false
            join(500)
        }

        override fun run() {
            // Target ~60 updates per second
            val targetDt = 1f / 60f
            var accumulator = 0f
            var last = System.nanoTime()
            while (true) {
                if (!running) {
                    last = System.nanoTime()
                    sleep(8)
                    continue
                }
                val now = System.nanoTime()
                val dt = (now - last) / 1_000_000_000f
                last = now
                accumulator += min(0.1f, dt) // clamp to avoid spiral of death

                while (accumulator >= targetDt) {
                    tick(targetDt)
                    accumulator -= targetDt
                }

                val canvas: Canvas? = holder.lockCanvas()
                if (canvas != null) {
                    try {
                        render(canvas)
                    } finally {
                        holder.unlockCanvasAndPost(canvas)
                    }
                }
                // Small sleep to yield CPU to other threads
                sleep(1)
            }
        }
    }
}