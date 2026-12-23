package tessera.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import tessera.core.Access
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Mosaic's shapes. Each is 96 distances from a centre, so any shape can turn into any other,
 * and each kind of access keeps one shape everywhere.
 */
class Tile(private val radii: FloatArray) {
    fun morph(to: Tile, t: Float) = Tile(FloatArray(N) { radii[it] + (to.radii[it] - radii[it]) * t })

    fun path(size: Size, turn: Float = 0f, into: Path = Path()): Path {
        into.reset()
        val cx = size.width / 2; val cy = size.height / 2
        fun x(i: Int) = cx + cx * radii[i % N] * cos(i % N * TAU / N + turn).toFloat()
        fun y(i: Int) = cy + cy * radii[i % N] * sin(i % N * TAU / N + turn).toFloat()
        var px = (x(N - 1) + x(0)) / 2; var py = (y(N - 1) + y(0)) / 2
        into.moveTo(px, py)
        for (i in 0 until N) {
            val qx = x(i); val qy = y(i); val ex = (qx + x(i + 1)) / 2; val ey = (qy + y(i + 1)) / 2
            into.cubicTo(px + (qx - px) * 2 / 3, py + (qy - py) * 2 / 3, ex + (qx - ex) * 2 / 3, ey + (qy - ey) * 2 / 3, ex, ey)
            px = ex; py = ey
        }
        into.close(); return into
    }

    fun shape(turn: Float = 0f) = object : Shape { override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = Outline.Generic(path(size, turn)) }

    companion object {
        private const val N = 96
        private const val TAU = 2 * PI

        private fun of(soften: Int = 0, r: (Double) -> Double): Tile {
            var v = DoubleArray(N) { r(it * TAU / N) }
            repeat(soften) { val p = v; v = DoubleArray(N) { i -> (p[(i + N - 2) % N] + p[(i + N - 1) % N] + p[i] + p[(i + 1) % N] + p[(i + 2) % N]) / 5 } }
            val top = v.fold(0.0) { a, b -> max(a, b) }
            return Tile(FloatArray(N) { (v[it] / top).toFloat() })
        }
        private fun poly(sides: Int, soft: Double, rot: Double): (Double) -> Double {
            val k = PI / sides
            return { t -> val a = ((t - rot) % (2 * k) + 2 * k) % (2 * k) - k; cos(k) / cos(a) * (1 - soft) + soft * (.5 + .5 * cos(k)) }
        }
        private fun superellipse(e: Double, sx: Double, sy: Double, rot: Double = 0.0): (Double) -> Double =
            { t -> ((abs(cos(t - rot)) / sx).pow(e) + (abs(sin(t - rot)) / sy).pow(e)).pow(-1 / e) }
        private val heart: (Double) -> Double = { t ->
            val a = atan2(sin(t - PI / 2), cos(t - PI / 2))
            .9 - .3 * exp(-((abs(a) - PI) / .42).pow(2)) + .1 * exp(-(a / .45).pow(2))
        }

        val Circle = of { 1.0 }
        val Burst = of { .86 + .14 * abs(cos(5 * it)).pow(.7) }
        private val all = mapOf(
            Access.LOCATION to of(5, poly(5, .2, -PI / 2 + PI / 5)), Access.CAMERA to of { .9 + .1 * cos(8 * it) },
            Access.MICROPHONE to of(1, superellipse(3.2, 1.06, .74, -PI / 4)), Access.CONTACTS to of { .85 + .15 * cos(4 * (it - PI / 4)) },
            Access.SMS to of { .93 + .07 * cos(12 * it) }, Access.PHOTOS to of(2, superellipse(4.6, .84, .84, .2)),
            Access.ACTIVITY to of(3, heart), Access.NEARBY to of(5, poly(3, .25, -PI / 6)),
        )
        fun of(a: Access) = all.getValue(a)
    }
}
