package com.autosphere.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test

/**
 * Generates `app/src/release/generated/baselineProfiles/baseline-prof.txt`.
 *
 * A baseline profile lists the classes and methods worth AOT-compiling at
 * install time. Without one, everything on the startup path is interpreted or
 * JIT-compiled on first run, which is where the "first launch feels slow, later
 * launches feel fine" impression comes from. Compose is the big beneficiary: its
 * runtime is almost entirely library code that ART has no reason to pre-compile.
 *
 * **This is a manual task, not part of the build.** Run it against a rooted
 * emulator (an AOSP system image — Google Play images cannot dump ART profiles):
 *
 * ```
 * ./gradlew :baselineprofile:generateBaselineProfile
 * ```
 *
 * The generated file is then checked in, and `:app` packages it. Regenerate it
 * when navigation or the startup path changes materially; a stale profile is not
 * harmful, only progressively less useful.
 */
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = PACKAGE_NAME) {
        pressHome()
        startActivityAndWait()

        // Dashboard is the start destination and the screen most launches land
        // on, so its composition is the highest-value thing in the profile.
        device.waitForIdle()

        // Walk the bottom bar. Each tab's first composition is a one-time cost
        // that this profile is meant to remove.
        listOf("Queue", "Drafts", "Settings").forEach { tab ->
            device.findObject(By.text(tab))?.let { target ->
                target.click()
                device.waitForIdle()
                device.wait(Until.hasObject(By.pkg(PACKAGE_NAME)), UI_TIMEOUT_MS)
            }
        }

        // Scrolling exercises the lazy-list and image paths — the ones that
        // produce visible jank rather than a slow start.
        device.findObject(By.scrollable(true))?.let { scrollable ->
            scrollable.setGestureMargin(device.displayWidth / GESTURE_MARGIN_DIVISOR)
            scrollable.scroll(Direction.DOWN, SCROLL_PERCENT)
            device.waitForIdle()
            scrollable.scroll(Direction.UP, SCROLL_PERCENT)
            device.waitForIdle()
        }
    }

    private companion object {
        const val PACKAGE_NAME = "com.autosphere.app"
        const val UI_TIMEOUT_MS = 5_000L
        const val SCROLL_PERCENT = 0.8f

        /** Keeps the gesture clear of the system back-gesture edge zones. */
        const val GESTURE_MARGIN_DIVISOR = 5
    }
}
