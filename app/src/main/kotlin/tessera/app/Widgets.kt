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
import tessera.ui.Words

class WideWidget : Widget()
class SmallWidget : Widget()

abstract class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { val done = goAsync(); c.graph.runInBackground { Widgets.update(c, c.graph.session.phone, line = null); done?.finish() } }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = Widgets.update(c, c.graph.session.phone)
}

object Widgets {
    @Volatile private var line = ""

    /** Draws every widget on the home screen again, each at its own size. [line] is kept from last time when null. */
    fun update(c: Context, p: Phone?, line: String? = null) {
        if (line != null) this.line = line
        val m = c.getSystemService(AppWidgetManager::class.java) ?: return
        val wide = m.getAppWidgetIds(ComponentName(c, WideWidget::class.java)); val small = m.getAppWidgetIds(ComponentName(c, SmallWidget::class.java))
        if (wide.isEmpty() && small.isEmpty()) return
        val density = c.resources.displayMetrics.density; val prefs = c.graph.store.prefs(); val art = WidgetArt(c.graph.look(prefs, c), Density(density), createFontFamilyResolver(c)); val n = p?.worth?.size
        val text = this.line.ifEmpty { if (p == null) "Open Tessera to start" else Words.plural(p.shown.size, "app") + " checked" }
        fun put(id: Int, isWide: Boolean) {
            val o = m.getAppWidgetOptions(id); val portrait = c.resources.configuration.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE
            fun side(a: String, b: String, normal: Int) = (o.getInt(if (portrait) a else b).takeIf { it > 0 } ?: normal)
            val w = side(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, if (isWide) 320 else 150).coerceIn(60, 640); val h = side(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 150).coerceIn(60, 420)
            val picture = if (isWide) art.wide((w * density).toInt(), (h * density).toInt(), n, text, p) else art.small((w * density).toInt(), (h * density).toInt(), n)
            val v = RemoteViews(c.packageName, R.layout.widget); v.setImageViewBitmap(R.id.art, picture.asAndroidBitmap())
            v.setContentDescription(R.id.art, "Tessera. " + (if (n == null) "Not checked yet." else if (n == 0) "Nothing needs you." else "$n worth a look.") + if (isWide) " $text." else "")
            v.setOnClickPendingIntent(R.id.art, PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java).setAction("widget").putExtra(MainActivity.GO, "home"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            m.updateAppWidget(id, v)
        }
        wide.forEach { put(it, true) }; small.forEach { put(it, false) }
    }
}
