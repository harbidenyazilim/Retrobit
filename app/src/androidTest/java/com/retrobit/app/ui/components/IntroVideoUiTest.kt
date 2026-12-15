package com.retrobit.app.ui.components

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IntroVideoUiTest {
    @Test
    fun videoRendersVisibleFrames() {
        ActivityScenario.launch(IntroVideoActivity::class.java).use {
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            SystemClock.sleep(2_500)
            val deadline = SystemClock.uptimeMillis() + 5_000
            var visible = false
            while (!visible && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(400)
                val bitmap = automation.takeScreenshot() ?: continue
                try {
                    var bright = 0
                    for (y in bitmap.height / 5 until bitmap.height * 4 / 5 step 12) {
                        for (x in bitmap.width / 5 until bitmap.width * 4 / 5 step 12) {
                            val color = bitmap.getPixel(x, y)
                            if ((color shr 16 and 255) + (color shr 8 and 255) + (color and 255) > 90) bright++
                        }
                    }
                    visible = bright > 80
                    if (visible) {
                        val target = InstrumentationRegistry.getInstrumentation().targetContext
                            .cacheDir.resolve("intro-video-frame.png")
                        target.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    }
                } finally {
                    bitmap.recycle()
                }
            }
            assertTrue("No visible video frame appeared", visible)
        }
    }
}
