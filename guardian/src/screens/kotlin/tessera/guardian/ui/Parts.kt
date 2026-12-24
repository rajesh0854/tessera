package tessera.guardian.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import tessera.guard.Role
import tessera.ui.*

@Composable fun GuardianApp(s: GState, nav: GNav, look: Look, bars: Bars, icons: Icons, underClock: (Boolean?) -> Unit = {}) {
    val d = LocalDensity.current; val scale = if (s.setup.role == Role.PARENT && s.setup.big) 1.16f else 1f
    CompositionLocalProvider(LocalLook provides look, LocalBars provides bars, LocalIcons provides icons, LocalG provides GHere(s, nav), LocalUnderClock provides underClock, LocalDensity provides Density(d.density, d.fontScale * scale)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(look.c.bg)) {
            val side = ((maxWidth - 600.dp) / 2).coerceAtLeast(20.dp); val saved = rememberSaveableStateHolder()
            CompositionLocalProvider(LocalSide provides side) {
                AnimatedContent(nav.page, Modifier.fillMaxSize(), transitionSpec = { val k = if (nav.back) -1 else 1; if (look.calm) fadeIn(tween(120)) togetherWith fadeOut(tween(120)) else (fadeIn(tween(240)) + slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 6 * k }) togetherWith fadeOut(tween(140)) }) { p -> saved.SaveableStateProvider(p.toString()) { Screen(p) } }
                Said(s)
            }
        }
    }
}
@Composable private fun Screen(p: GPage) = when (p) {
    GPage.Start -> Start(); GPage.Join -> Join(); GPage.Agree -> Agree(); GPage.Allow -> Allow(); GPage.ParentHome -> ParentHome(); GPage.Shares -> Shares(); GPage.CallShares -> CallShares(); GPage.SentLog -> SentLog(); GPage.Pause -> PausePage(); GPage.HomeSetup -> HomeSetup()
    GPage.FamilyStart -> FamilyStart(); GPage.UnlockPage -> UnlockPage(); GPage.NewWard -> NewWard(); is GPage.Code -> CodePage(p.box); GPage.FamilyHome -> FamilyHome(); is GPage.OneWard -> OneWard(p.box); GPage.FamilySettings -> FamilySettings(); GPage.Example -> Example()
    GPage.Looks -> Looks()
}
@Composable private fun Said(s: GState) {
    val text = s.message; var shown by remember { mutableStateOf("") }; if (text != null) shown = text
    LaunchedEffect(text) { if (text != null) { delay(3400L + text.length * 30L); s.message = null } }
    Box(Modifier.fillMaxSize().padding(start = LocalSide.current, end = LocalSide.current, bottom = LocalBars.current.bottom + 96.dp), Alignment.BottomCenter) { AnimatedVisibility(text != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        Txt(shown, look.t.title.at(15), Modifier.semantics { liveRegion = LiveRegionMode.Polite }.clip(RoundedCornerShape(if (look.isGrid) 14.dp else 24.dp)).background(if (look.dark) Color(0xFFF2F5F8) else Color(0xFF11161D)).padding(horizontal = 20.dp, vertical = 14.dp), if (look.dark) Color(0xFF11161D) else Color.White) } }
}

@Composable fun Field(value: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, phone: Boolean = false, code: Boolean = false, max: Int = 60) { val l = look
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(if (l.isGrid) 14.dp else 24.dp)).background(if (l.isDay) l.c.panel else l.c.soft).border(1.dp, if (l.isDay) l.c.edge else Color.Transparent, RoundedCornerShape(if (l.isGrid) 14.dp else 24.dp)).defaultMinSize(minHeight = 62.dp).padding(horizontal = 20.dp, vertical = 12.dp), Alignment.CenterStart) {
        if (value.isEmpty()) Txt(hint, l.t.body.at(18), color = l.c.muted)
        BasicTextField(value, { onChange(it.take(max)) }, Modifier.fillMaxWidth().semantics { contentDescription = hint }, textStyle = (if (code) l.t.title.at(20) else l.t.body.at(18)).copy(color = l.c.ink), singleLine = !code, cursorBrush = SolidColor(l.c.primary), keyboardOptions = KeyboardOptions(capitalization = if (code) KeyboardCapitalization.Characters else KeyboardCapitalization.Words, autoCorrect = !code, keyboardType = if (phone) KeyboardType.Phone else KeyboardType.Text)) } }

@Composable fun Small(text: String, modifier: Modifier = Modifier) = Txt(text, look.t.small, modifier.padding(horizontal = if (look.isGrid) 0.dp else 6.dp, vertical = 12.dp), look.c.muted)
@Composable fun Lead(text: String) = Txt(text, look.t.body.at(17), Modifier.padding(bottom = 20.dp), look.c.muted)
/** Two facts side by side: a word for it, and the fact. */
@Composable fun Facts2(vararg f: Triple<Icon, String, String>) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { for ((i, a, b) in f) Column(Modifier.weight(1f).semantics(true) { }, Arrangement.spacedBy(3.dp)) { Glyph(i, 22.dp, look.c.muted); Txt(b, look.t.title.at(17), max = 2); Txt(a, look.t.small.at(13), color = look.c.muted, max = 1) } }
