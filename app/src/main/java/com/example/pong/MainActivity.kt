package com.example.pong

import android.app.Activity
import android.os.Bundle
import android.view.View

/**
 * Entry point activity that hosts the custom [GameView].
 */
class MainActivity : Activity() {
    private lateinit var gameView: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Initialize our custom game view and set it as the content view.
        gameView = GameView(this)
        // Hide system UI for an immersive full‑screen experience.
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
        setContentView(gameView)
    }

    override fun onResume() {
        super.onResume()
        // Resume the game loop when the activity regains focus.
        gameView.resume()
    }

    override fun onPause() {
        super.onPause()
        // Pause the game loop to conserve resources while in the background.
        gameView.pause()
    }
}