package com.retrobit.app.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.VideoView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.retrobit.app.R

// The clip is ~12s; this is a safety net so a stalled player never blocks first launch.
private const val INTRO_MAX_MS = 20_000L

/**
 * Full-screen branded intro shown once on first launch and replayable from About. Tap anywhere or
 * wait for playback to finish; a timeout guarantees the app is never stuck behind the player.
 * The bundled clip is 1280x720 (16:9), so it is letterboxed to keep its aspect on any screen.
 */
@Composable
fun IntroVideo(onDone: () -> Unit) {
    val context = LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { onDone() }
    LaunchedEffect(Unit) {
        launcher.launch(Intent(context, IntroVideoActivity::class.java))
    }
}

class IntroVideoActivity : AppCompatActivity() {
    private val remotePad = com.retrobit.app.ui.screens.RemotePadInput({ dispatchKeyEvent(it) })

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val playerView = VideoView(this).apply {
            setVideoURI(Uri.parse("android.resource://$packageName/${R.raw.retrobit_intro}"))
            setOnPreparedListener { player -> player.isLooping = false; start() }
            setOnCompletionListener { finish() }
            setOnErrorListener { _, _, _ -> finish(); true }
            setOnTouchListener { _, event ->
                if (event.action == android.view.MotionEvent.ACTION_UP) finish()
                true
            }
        }
        setContentView(android.widget.FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            addView(playerView, android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.view.Gravity.CENTER
            ))
        })
        window.decorView.postDelayed({ if (!isFinishing) finish() }, INTRO_MAX_MS)
    }

    override fun onResume() {
        com.retrobit.app.ui.screens.PhonePadLan.attach(this, sink = remotePad::update)
        super.onResume()
    }

    override fun onPause() {
        com.retrobit.app.ui.screens.PhonePadLan.detach(this)
        remotePad.clear()
        super.onPause()
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_UP && !event.isCanceled) {
            finish()
        }
        return true
    }
}
