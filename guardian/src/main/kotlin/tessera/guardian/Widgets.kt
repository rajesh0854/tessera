package tessera.guardian

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import tessera.guard.Parent
import tessera.guardian.ui.GWords
import tessera.guardian.ui.icon
import tessera.ui.Icon
import tessera.ui.WidgetArt

class ButtonWidget : Widget()
class GlanceWidget : Widget()
abstract class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = Widgets.update(c)
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = Widgets.update(c)
}

object Widgets {
    fun add(from: Activity, k: Class<out Widget>) { val m = from.getSystemService(AppWidgetManager::class.java); if (!m.isRequestPinAppWidgetSupported || !m.requestPinAppWidget(ComponentName(from, k), null, null)) from.guard.say("Hold your home screen, tap Widgets and look for Tessera Guardian") }

    /** What the widget says about each parent. Times are written out, because a widget can't count minutes. */
    fun rows(c: Context, now: Long): List<WidgetArt.Row> { val b = c.guard.book; return b.wards.filter { it.p.joined || it.p.left }.map { w -> val p = w.p; val new = p.alerts.firstOrNull { it.id !in p.seen }
        val hot = if (p.isSilent(now, b.setup.silentHours)) "No word since ${GWords.at(p.heard, now).removePrefix("at ")}" else new?.let(GWords::short)
        val calm = when { p.left -> "Stopped sharing"; p.isPaused(now) -> if (p.pausedUntil == Parent.FOREVER) "Paused" else "Paused until ${GWords.at(p.pausedUntil!!, now).removePrefix("at ")}"; p.used != null -> "Last used ${GWords.at(p.used!!, now)}"; else -> "Heard ${GWords.at(p.heard, now)}" }
        WidgetArt.Row(p.name, hot ?: calm, hot != null, p.battery.takeIf { p.joined && !p.isPaused(now) }, if (new != null) icon(new.say) else if (hot != null) Icon.CLOUD_OFF else Icon.HEART) } }

    fun update(c: Context) {
        val m = c.getSystemService(AppWidgetManager::class.java) ?: return; val button = m.getAppWidgetIds(ComponentName(c, ButtonWidget::class.java)); val glance = m.getAppWidgetIds(ComponentName(c, GlanceWidget::class.java)); if (button.isEmpty() && glance.isEmpty()) return
        val g = c.guard; val b = g.book; val density = c.resources.displayMetrics.density; val art = WidgetArt(g.look(b.setup, c), Density(density), createFontFamilyResolver(c)); val portrait = c.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE; val rows = rows(c, System.currentTimeMillis())
        for (id in button + glance) {
            val o = m.getAppWidgetOptions(id); val isButton = id in button; fun side(a: String, z: String, normal: Int) = o.getInt(if (portrait) a else z).takeIf { it > 0 } ?: normal
            val w = (side(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, if (isButton) 150 else 320).coerceIn(60, 640) * density).toInt(); val h = (side(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 150).coerceIn(60, 420) * density).toInt()
            val v = RemoteViews(c.packageName, R.layout.widget); v.setImageViewBitmap(R.id.art, (if (isButton) art.button(w, h, b.setup.button) else art.glance(w, h, rows)).asAndroidBitmap())
            v.setContentDescription(R.id.art, if (isButton) "${b.setup.button}. Asks your family to call you." else if (rows.isEmpty()) "Nobody has joined yet." else rows.joinToString(" ") { "${it.name}. ${it.text}.${it.battery?.let { x -> " Battery $x percent." } ?: ""}" })
            v.setOnClickPendingIntent(R.id.art, if (isButton) PendingIntent.getBroadcast(c, 3, Intent(c, Taps::class.java).setAction(Taps.CALL_ME), PendingIntent.FLAG_IMMUTABLE) else PendingIntent.getActivity(c, 4, Intent(c, MainActivity::class.java).setAction("home").putExtra(MainActivity.GO, "home"), PendingIntent.FLAG_IMMUTABLE))
            m.updateAppWidget(id, v)
        }
    }
}
