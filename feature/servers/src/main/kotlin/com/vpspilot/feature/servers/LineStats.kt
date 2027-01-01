package com.vpspilot.feature.servers

import kotlin.math.abs
import kotlin.math.roundToInt

internal fun delayBand(ms: Int) = when {
    ms <= 0 -> 3
    ms <= 200 -> 0
    ms <= 500 -> 1
    ms <= 1000 -> 2
    else -> 3
}

// Positive values are elapsed ms. Zero is timeout and -1 is another socket error.
internal class LineStats(val samples: List<Int>) {
    private val ok = samples.filter { it > 0 }.sorted()
    val low = ok.firstOrNull()
    val high = ok.lastOrNull()
    val mean = if (ok.isEmpty()) null else ok.average().roundToInt()
    val median = if (ok.isEmpty()) null else
        ((ok[(ok.size - 1) / 2] + ok[ok.size / 2]) / 2.0).roundToInt()
    val jitter = samples.zipWithNext().filter { it.first > 0 && it.second > 0 }
        .map { abs(it.first - it.second) }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    val timeouts = samples.count { it == 0 }
    val errors = samples.count { it < 0 }
    val timeoutRate = if (samples.isEmpty()) 0 else (100.0 * timeouts / samples.size).roundToInt()
    fun hints(base: Int) = ok.count { it - base in 850..1150 } to ok.count { it - base in 2850..3150 }
}
