package tessera.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import tessera.ui.Phone
import tessera.ui.WidgetArt
import tessera.ui.WidgetKind
import tessera.ui.Words

class WideWidget : Widget()
class SmallWidget : Widget()
class DataWidget : Widget()
class SpaceWidget : Widget()

abstract class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { val done = goAsync(); c.graph.runInBackground { Widgets.update(c, c.graph.session.phone, line = null); done?.finish() } }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = Widgets.update(c, c.graph.session.phone)
}

object Widgets {
    @Volatile private var line = ""
    fun of(k: WidgetKind): Class<out Widget> = when (k) { WidgetKind.WIDE -> WideWidget::class.java; WidgetKind.SMALL -> SmallWidget::class.java; WidgetKind.DATA -> DataWidget::class.java; WidgetKind.SPACE -> SpaceWidget::class.java }

    /** Draws every widget on the home screen again, each at its own size. [line] is kept from last time when null. */
    fun update(c: Context, p: Phone?, line: String? = null) {
        if (line != null) this.line = line
        val m = c.getSystemService(AppWidgetManager::class.java) ?: return
        val all = WidgetKind.entries.associateWith { m.getAppWidgetIds(ComponentName(c, of(it))) }; if (all.values.all { it.isEmpty() }) return
        val density = c.resources.displayMetrics.density; val g = c.graph; val prefs = g.store.prefs(); val art = WidgetArt(g.look(prefs, c), Density(density), createFontFamilyResolver(c)); val n = p?.worth?.size
        val text = this.line.ifEmpty { if (p == null) "Open Tessera to start" else Words.plural(p.shown.size, "app") + " checked" }; val portrait = c.resources.configuration.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE
        for ((k, ids) in all) for (id in ids) {
            val o = m.getAppWidgetOptions(id); fun side(a: String, b: String, normal: Int) = (o.getInt(if (portrait) a else b).takeIf { it > 0 } ?: normal)
            val w = (side(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, if (k.wide) 320 else 150).coerceIn(60, 640) * density).toInt(); val h = (side(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 150).coerceIn(60, 420) * density).toInt()
            val worth = if (n == null) "Not checked yet." else if (n == 0) "Nothing needs you." else "$n worth a look."; val use = g.today?.let { if (prefs.mobileOnly) it.mobile else it.total }
            val (picture, says) = when (k) {
                WidgetKind.WIDE -> art.wide(w, h, n, text, p) to "$worth $text."
                WidgetKind.SMALL -> art.small(w, h, n) to worth
                WidgetKind.DATA -> art.data(w, h, g.today, prefs.mobileOnly) to if (use == null) "Usage access is off." else "${Words.size(use)} ${if (prefs.mobileOnly) "of mobile data " else ""}used today."
                WidgetKind.SPACE -> art.space(w, h, prefs.canFree) to if (prefs.canFree < 0) "Tap to look for clutter." else "You can free up ${Words.size(prefs.canFree)}."
            }
            val v = RemoteViews(c.packageName, R.layout.widget); v.setImageViewBitmap(R.id.art, picture.asAndroidBitmap()); v.setContentDescription(R.id.art, "Tessera. $says")
            val go = when (k) { WidgetKind.DATA -> "data"; WidgetKind.SPACE -> "space"; else -> "home" }
            v.setOnClickPendingIntent(R.id.art, PendingIntent.getActivity(c, 7 + k.ordinal, Intent(c, MainActivity::class.java).setAction("widget:$go").putExtra(MainActivity.GO, go), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            m.updateAppWidget(id, v)
        }
    }
}
