package com.retrobit.app.ui.screens

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhonePadNetworkIntegrationTest {
    @Test
    fun exchangesAuthenticatedReportsBetweenDevices() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        val role = args.getString("networkRole")
        assumeTrue(role == "host" || role == "client")
        val short = requireNotNull(args.getString("networkCode"))
        if (role == "host") {
            val pressed = CountDownLatch(1)
            val released = CountDownLatch(1)
            val owner = Any()
            lateinit var host: PhonePadLan.Host
            instrumentation.runOnMainSync {
                PhonePadLan.attach(owner, sink = { _, bytes, _ ->
                    if ("A" in PhonePadReport.decode(bytes).mapNotNull(PhonePadReport::labelForKey)) pressed.countDown()
                    else if (pressed.count == 0L) released.countDown()
                })
                host = PhonePadLan.Host(PhonePadLan.newCode(), short)
            }
            try {
                assertTrue("No authenticated A press arrived", pressed.await(50, TimeUnit.SECONDS))
                assertTrue("No A release arrived", released.await(10, TimeUnit.SECONDS))
            } finally {
                instrumentation.runOnMainSync { host.close(); PhonePadLan.detach(owner) }
            }
        } else {
            val target = args.getString("networkHost").orEmpty()
            val connected = CountDownLatch(1)
            PhonePadLan.Client(short, target, discoveryFallback = target.isBlank()) { ready, _ ->
                if (ready) connected.countDown()
            }.use { client ->
                assertTrue("Host did not acknowledge the short code", connected.await(40, TimeUnit.SECONDS))
                instrumentation.runOnMainSync { client.key("A", true) }
                SystemClock.sleep(200)
                instrumentation.runOnMainSync { client.key("A", false) }
                SystemClock.sleep(500)
            }
        }
    }
}
