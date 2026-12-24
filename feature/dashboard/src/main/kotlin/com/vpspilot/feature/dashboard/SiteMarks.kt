package com.vpspilot.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Local vector renditions on a 24-unit canvas. The adjacent label names the site.
@Composable
internal fun SiteMark(name: String) {
    val ink = MaterialTheme.colorScheme.onSurface
    val shapes = remember(name) {
        when (name) {
            // https://github.com/simple-icons/simple-icons/blob/develop/icons/x.svg
            "X" -> listOf("M14.234 10.162 22.977 0h-2.072l-7.591 8.824L7.251 0H.258l9.168 13.343L.258 24H2.33l8.016-9.318L16.749 24h6.993zm-2.837 3.299-.929-1.329L3.076 1.56h3.182l5.965 8.532 .929 1.329 7.754 11.09h-3.182z"),
            "Google" -> listOf(
                "M23.5 12.27c0-.85-.08-1.67-.22-2.45H12v4.64h6.45a5.52 5.52 0 0 1-2.4 3.62v3.01h3.87c2.27-2.09 3.58-5.17 3.58-8.82Z",
                "M12 24c3.24 0 5.96-1.08 7.94-2.91l-3.88-3.01c-1.08 .72-2.46 1.14-4.06 1.14-3.13 0-5.78-2.11-6.73-4.95H1.26v3.1A12 12 0 0 0 12 24Z",
                "M5.27 14.27a7.2 7.2 0 0 1 0-4.54V6.63H1.26a12 12 0 0 0 0 10.74Z",
                "M12 4.78c1.76 0 3.34 .61 4.58 1.79l3.44-3.44A11.5 11.5 0 0 0 12 0 12 12 0 0 0 1.26 6.63l4.01 3.1C6.22 6.89 8.87 4.78 12 4.78Z"
            )
            "YouTube" -> listOf(
                "M23.5 6.2Q23 4.3 21 4Q12 3 3 4Q1 4.3 .5 6.2Q-.5 12 .5 17.8Q1 19.7 3 20Q12 21 21 20Q23 19.7 23.5 17.8Q24.5 12 23.5 6.2Z",
                "M9.6 8.3L16 12L9.6 15.7Z"
            )
            "Gemini" -> listOf("M12 0C13.2 7 17 10.8 24 12C17 13.2 13.2 17 12 24C10.8 17 7 13.2 0 12C7 10.8 10.8 7 12 0Z")
            "GitHub" -> listOf(
                "M12 .4a12 12 0 0 0-3.79 23.39c.6 .11 .82-.26 .82-.58v-2.23c-3.34 .72-4.04-1.42-4.04-1.42-.55-1.39-1.34-1.76-1.34-1.76-1.09-.75 .08-.73 .08-.73 1.21 .08 1.84 1.24 1.84 1.24 1.07 1.84 2.81 1.31 3.5 1 .11-.78 .42-1.31 .76-1.61-2.67-.3-5.47-1.33-5.47-5.93 0-1.31 .47-2.38 1.24-3.22-.13-.31-.54-1.53 .12-3.18 0 0 1.01-.32 3.3 1.23a11.5 11.5 0 0 1 6 0c2.29-1.55 3.3-1.23 3.3-1.23 .66 1.65 .25 2.87 .12 3.18 .77 .84 1.24 1.91 1.24 3.22 0 4.61-2.81 5.62-5.48 5.92 .43 .37 .81 1.1 .81 2.22v3.3c0 .32 .22 .69 .83 .58A12 12 0 0 0 12 .4Z"
            )
            else -> listOf("M4.6 11.42V6.5A5.45 5.45 0 0 1 14.77 3.78", "M8.82 13.84V5.32L13.1 2.84")
        }.map { PathParser().parsePathString(it).toPath() }
    }
    Canvas(Modifier.size(28.dp)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) {
            when (name) {
                "Google" -> {
                    drawPath(shapes[0], Color(0xFF4285F4))
                    drawPath(shapes[1], Color(0xFF34A853))
                    drawPath(shapes[2], Color(0xFFFBBC05))
                    drawPath(shapes[3], Color(0xFFEA4335))
                }
                "YouTube" -> {
                    drawPath(shapes[0], Color(0xFFFF0033))
                    drawPath(shapes[1], Color.White)
                }
                "X", "GitHub" -> drawPath(shapes[0], ink)
                "Gemini" -> drawPath(shapes[0], Brush.linearGradient(
                    listOf(Color(0xFFEE6871), Color(0xFF9773EE), Color(0xFF317EFA), Color(0xFF41C1ED)),
                    Offset(2f, 2f), Offset(19f, 20f)))
                "ChatGPT" -> repeat(6) { i ->
                    rotate(60f * i, Offset(12f, 12f)) {
                        shapes.forEach { drawPath(it, ink, style = Stroke(width = 1.65f)) }
                    }
                }
            }
        }
    }
}
