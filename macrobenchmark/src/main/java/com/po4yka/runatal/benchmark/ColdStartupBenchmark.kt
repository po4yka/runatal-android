package com.po4yka.runatal.benchmark

import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Measure a cold process start with an existing library and a completed onboarding flow. */
@RunWith(AndroidJUnit4::class)
class ColdStartupBenchmark {
    @get:Rule
    val benchmark = MacrobenchmarkRule()

    @Test
    fun coldStartToToday() {
        var initialized = false
        benchmark.measureRepeated(
            packageName = "com.po4yka.runatal.benchmark",
            metrics = listOf(StartupTimingMetric()),
            startupMode = StartupMode.COLD,
            iterations = 5,
            setupBlock = {
                if (!initialized) {
                    startActivityAndWait()
                    val first = onElement { text?.toString() in setOf("Get Started", "Quote of the Day") }
                    if (first.text == "Get Started") {
                        first.click()
                        onElement { text?.toString() == "Continue" }.click()
                        onElement { text?.toString() == "Enter Runatal" }.click()
                        onElement { text?.toString() == "Quote of the Day" }
                    }
                    initialized = true
                }
                pressHome()
            }
        ) {
            startActivityAndWait()
            onElement { text?.toString() == "Quote of the Day" }
        }
    }
}
