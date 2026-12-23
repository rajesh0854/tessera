package tessera.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import tessera.core.Access

/** The three designs. A person picks one in Settings and everything follows it. */
enum class Design(val title: String) { DAYLIGHT("Daylight"), GRID("Grid"), MOSAIC("Mosaic") }

/** Every colour a screen may use. Nothing outside the design files names a colour of its own. */
@Immutable data class Palette(
    val bg: Color, val panel: Color, val soft: Color, val line2: Color, val ink: Color, val muted: Color, val line: Color,
    val primary: Color, val onPrimary: Color, val tint: Color, val onTint: Color,
    val hero: Color, val onHero: Color, val mutedHero: Color,
    /** Worth a look, and nothing else. */
    val hot: Color, val onHot: Color, val hotSoft: Color, val onHotSoft: Color,
    val good: Color, val onGood: Color, val wifi: Color, val mobile: Color, val edge: Color, val sheet: Color,
)

@Immutable data class TypeSet(val display: TextStyle, val h1: TextStyle, val h2: TextStyle, val title: TextStyle, val body: TextStyle, val small: TextStyle, val number: TextStyle)

@Immutable class Fonts(val daylight: FontFamily, val grid: FontFamily, val mosaic: FontFamily)

@Immutable class Look(val design: Design, val dark: Boolean, val calm: Boolean, val c: Palette, val t: TypeSet) {
    val isDay get() = design == Design.DAYLIGHT
    val isGrid get() = design == Design.GRID
    val isMosaic get() = design == Design.MOSAIC
    /** Outer corner of a panel. */
    val round: Dp get() = when (design) { Design.DAYLIGHT -> 26.dp; Design.GRID -> 16.dp; Design.MOSAIC -> 28.dp }

    fun of(a: Access): Color = when (design) { Design.MOSAIC -> MOSAIC.getValue(a); else -> GLASS.getValue(a) }

    companion object {
        val MOSAIC = mapOf(Access.LOCATION to Color(0xFF9CCBF5), Access.CAMERA to Color(0xFFF7CB4D), Access.MICROPHONE to Color(0xFFF4AFCB), Access.CONTACTS to Color(0xFFA2DEC0),
            Access.SMS to Color(0xFFC8BAF4), Access.PHOTOS to Color(0xFFEBCBA0), Access.ACTIVITY to Color(0xFFC3E07F), Access.NEARBY to Color(0xFF93DEDF))
        val GLASS = mapOf(Access.LOCATION to Color(0xFF2F7FE8), Access.CAMERA to Color(0xFFE79A12), Access.MICROPHONE to Color(0xFFE0588A), Access.CONTACTS to Color(0xFF23A36B),
            Access.SMS to Color(0xFF7A63E0), Access.PHOTOS to Color(0xFFB07A34), Access.ACTIVITY to Color(0xFF7DA61C), Access.NEARBY to Color(0xFF16A0AA))
        /** Dark ink that reads on every Mosaic colour. */
        val DEEP = Color(0xFF08262A)

        fun of(design: Design, dark: Boolean, calm: Boolean, fonts: Fonts, accent: Pair<Color, Color>? = null): Look {
            val base = when (design) { Design.DAYLIGHT -> if (dark) dayDark else dayLight; Design.GRID -> if (dark) gridDark else gridLight; Design.MOSAIC -> if (dark) mosaicDark else mosaicLight }
            return Look(design, dark, calm, if (accent == null) base else base.copy(primary = accent.first, onPrimary = accent.second), kinds(design, fonts))
        }

        private val dayLight = Palette(bg = Color(0xFFF2F2F0), panel = Color(0xB8FFFFFF), soft = Color(0x121B355A), line2 = Color(0x261B355A), ink = Color(0xFF11161D), muted = Color(0xFF4E5966), line = Color(0x1C1B355A),
            primary = Color(0xFF11161D), onPrimary = Color.White, tint = Color(0xA6FFFFFF), onTint = Color(0xFF11161D), hero = Color(0x73FFFFFF), onHero = Color(0xFF11161D), mutedHero = Color(0xFF4E5966),
            hot = Color(0xFFCF3D1A), onHot = Color.White, hotSoft = Color(0xD9FFE6DC), onHotSoft = Color(0xFF6B1D08), good = Color(0xD9D9F1E3), onGood = Color(0xFF0D4A2B), wifi = Color(0xFF2F7FE8), mobile = Color(0xFFD97A1E),
            edge = Color(0xD9FFFFFF), sheet = Color(0xFFF7F7F5))
        private val dayDark = Palette(bg = Color(0xFF0C0E11), panel = Color(0x14FFFFFF), soft = Color(0x17FFFFFF), line2 = Color(0x30FFFFFF), ink = Color(0xFFF2F5F8), muted = Color(0xFFA9B4C0), line = Color(0x17FFFFFF),
            primary = Color(0xFFF2F5F8), onPrimary = Color(0xFF0C0E11), tint = Color(0x1AFFFFFF), onTint = Color(0xFFF2F5F8), hero = Color(0x12FFFFFF), onHero = Color(0xFFF2F5F8), mutedHero = Color(0xFFA9B4C0),
            hot = Color(0xFFFF8A66), onHot = Color(0xFF2B0D03), hotSoft = Color(0x29FF7A4A), onHotSoft = Color(0xFFFFDCCF), good = Color(0x2B37C07A), onGood = Color(0xFFBFF0D5), wifi = Color(0xFF4E97F5), mobile = Color(0xFFD07C2A),
            edge = Color(0x26FFFFFF), sheet = Color(0xFF191D22))
        private val gridLight = Palette(bg = Color.White, panel = Color.White, soft = Color(0xFFF1F1EF), line2 = Color(0xFFDBDBD7), ink = Color(0xFF0A0A0A), muted = Color(0xFF5E5E5A), line = Color(0xFFE2E2DE),
            primary = Color(0xFF0A0A0A), onPrimary = Color.White, tint = Color(0xFFF1F1EF), onTint = Color(0xFF0A0A0A), hero = Color(0xFF0A0A0A), onHero = Color.White, mutedHero = Color(0xFFA6A6A1),
            hot = Color(0xFFFF4A1C), onHot = Color(0xFF0A0A0A), hotSoft = Color(0xFFFFEDE7), onHotSoft = Color(0xFF6E1B00), good = Color(0xFFF1F1EF), onGood = Color(0xFF0A0A0A), wifi = Color(0xFF0A0A0A), mobile = Color(0xFF8E8E88),
            edge = Color(0xFFE2E2DE), sheet = Color.White)
        private val gridDark = Palette(bg = Color.Black, panel = Color.Black, soft = Color(0xFF1A1A1A), line2 = Color(0xFF343434), ink = Color(0xFFFAFAFA), muted = Color(0xFFA3A39E), line = Color(0xFF282828),
            primary = Color(0xFFFAFAFA), onPrimary = Color.Black, tint = Color(0xFF1A1A1A), onTint = Color(0xFFFAFAFA), hero = Color(0xFF1A1A1A), onHero = Color.White, mutedHero = Color(0xFFA6A6A1),
            hot = Color(0xFFFF5A2E), onHot = Color(0xFF0A0A0A), hotSoft = Color(0xFF2B1009), onHotSoft = Color(0xFFFFD6C9), good = Color(0xFF1A1A1A), onGood = Color(0xFFFAFAFA), wifi = Color(0xFFFAFAFA), mobile = Color(0xFF7C7C77),
            edge = Color(0xFF282828), sheet = Color(0xFF0D0D0D))
        private val mosaicLight = Palette(bg = Color(0xFFF3F6F4), panel = Color.White, soft = Color(0xFFE5ECE9), line2 = Color(0xFFD3DEDA), ink = DEEP, muted = Color(0xFF48605F), line = Color(0xFFD9E2DF),
            primary = Color(0xFF0C4A50), onPrimary = Color(0xFFF2FBFA), tint = Color(0xFFC3E7E5), onTint = Color(0xFF06383C), hero = Color(0xFF0B4047), onHero = Color(0xFFF0FAF9), mutedHero = Color(0xFFA9CDCC),
            hot = Color(0xFFFF7E62), onHot = Color(0xFF3D0D02), hotSoft = Color(0xFFFFDDD3), onHotSoft = Color(0xFF571606), good = Color(0xFFCDEBD6), onGood = Color(0xFF0B3B20), wifi = Color(0xFF0083A8), mobile = Color(0xFFC47F00),
            edge = Color.Transparent, sheet = Color(0xFFF3F6F4))
        private val mosaicDark = Palette(bg = Color(0xFF071517), panel = Color(0xFF102427), soft = Color(0xFF1A3337), line2 = Color(0xFF28464A), ink = Color(0xFFE5F1F0), muted = Color(0xFF9DB7B6), line = Color(0xFF1F383C),
            primary = Color(0xFF9ADFDC), onPrimary = Color(0xFF04292D), tint = Color(0xFF15484D), onTint = Color(0xFFCBF1EF), hero = Color(0xFF0E3B41), onHero = Color(0xFFF0FAF9), mutedHero = Color(0xFFA9CDCC),
            hot = Color(0xFFFF8E74), onHot = Color(0xFF3D0D02), hotSoft = Color(0xFF4B2118), onHotSoft = Color(0xFFFFD8CD), good = Color(0xFF173F2A), onGood = Color(0xFFC6EDD3), wifi = Color(0xFF1C9BBE), mobile = Color(0xFFC08416),
            edge = Color.Transparent, sheet = Color(0xFF071517))

        private fun kinds(d: Design, f: Fonts): TypeSet {
            fun s(family: FontFamily, weight: Int, size: Double, line: Double, track: Double) = TextStyle(fontFamily = family, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.em, letterSpacing = track.em,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
            // Titles break into even lines, so no word is left alone on the last one.
            fun TypeSet.even() = copy(display = display.copy(lineBreak = LineBreak.Heading), h1 = h1.copy(lineBreak = LineBreak.Heading), h2 = h2.copy(lineBreak = LineBreak.Heading))
            return when (d) {
                Design.DAYLIGHT -> f.daylight.let { TypeSet(s(it, 600, 40.0, 1.05, -.035), s(it, 600, 29.0, 1.12, -.028), s(it, 600, 20.0, 1.2, -.01), s(it, 600, 16.0, 1.3, 0.0), s(it, 400, 16.0, 1.42, 0.0), s(it, 400, 14.0, 1.4, 0.0), s(it, 300, 78.0, 1.0, -.055)) }
                Design.GRID -> f.grid.let { TypeSet(s(it, 600, 46.0, 1.0, -.055), s(it, 600, 30.0, 1.06, -.045), s(it, 600, 20.0, 1.2, -.03), s(it, 560, 16.0, 1.3, -.01), s(it, 400, 16.0, 1.42, 0.0), s(it, 400, 14.0, 1.4, 0.0), s(it, 600, 150.0, .8, -.075)) }
                Design.MOSAIC -> f.mosaic.let { TypeSet(s(it, 780, 42.0, 1.04, -.028), s(it, 780, 31.0, 1.08, -.022), s(it, 780, 20.0, 1.2, -.01), s(it, 640, 16.0, 1.3, 0.0), s(it, 400, 16.0, 1.42, 0.0), s(it, 400, 14.0, 1.4, 0.0), s(it, 780, 60.0, 1.0, -.03)) }
            }.even()
        }
    }
}

val LocalLook = staticCompositionLocalOf<Look> { error("No design chosen") }
val look: Look @Composable get() = LocalLook.current

/** The sky behind Daylight's screens. Warm when something is worth a look, clear when nothing is. */
enum class Sky { PLAIN, WARM, CLEAR }

fun Color.mix(other: Color, part: Float) = lerp(this, other, part)
fun TextStyle.at(size: Number, line: Double? = null) = copy(fontSize = size.toFloat().sp, lineHeight = line?.em ?: lineHeight)
fun TextStyle.centered() = copy(textAlign = TextAlign.Center)

/** Letters inside a drawing grow a little with the phone's text size and then stop, because the drawing can't grow with them. */
@Composable fun TextStyle.held(most: Float = 1.15f): TextStyle { val f = androidx.compose.ui.platform.LocalDensity.current.fontScale; return if (f <= most) this else copy(fontSize = fontSize * (most / f)) }
