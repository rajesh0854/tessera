package tessera.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import tessera.core.Access
import tessera.core.App
import tessera.core.Csv
import tessera.core.DataUse
import tessera.core.Prefs
import tessera.ui.Phone
import tessera.ui.Words
import java.io.OutputStream
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The two reports: one to read or print, one for a spreadsheet. */
object Report {
    private fun day(t: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(t))
    private fun apps(p: Phone) = p.apps.values.filter { it.isShown || it.accessCount > 0 || it.powers.isNotEmpty() }.sortedWith(compareBy({ !it.isShown }, { it.label.lowercase() }))

    fun csv(p: Phone, week: Map<String, DataUse>?): String = "\uFEFF" + Csv.of(listOf(listOf("App", "App ID", "Worth a look", "Built in", "Where it came from", "Installed", "Last updated", "Last opened") + Access.entries.map { Words.of(it).name } + listOf("High-power access", "Sent in 7 days, bytes", "Received in 7 days, bytes", "Used off screen in 7 days, bytes")) +
        apps(p).map { a -> val u = week?.get(a.pkg)
            listOf(a.label, a.pkg, if (p.isHot(a.pkg)) "Yes" else "", if (a.system) "Yes" else "", Words.source(a), if (a.system) "" else day(a.installedAt), if (a.updatedAt > 0) day(a.updatedAt) else "", p.opened?.let { o -> o[a.pkg]?.let(::day) ?: "No record" } ?: "Not known") +
                Access.entries.map { Words.level(it, a.grant(it)) } + listOf(a.powers.joinToString("; ") { Words.power(it) }, u?.sent ?: "", u?.received ?: "", u?.offScreen ?: "") })

    fun pdf(p: Phone, prefs: Prefs, week: Map<String, DataUse>?, out: OutputStream) {
        val doc = PdfDocument(); val w = 595; val h = 842; val m = 44f; var page: PdfDocument.Page? = null; var c: Canvas? = null; var y = 0f; var n = 0
        val ink = Color.rgb(17, 22, 29); val mute = Color.rgb(94, 100, 108); val hot = Color.rgb(207, 61, 26); val line = Color.rgb(222, 225, 229)
        fun paint(size: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.SANS_SERIF }
        val title = paint(26f, ink, true); val head = paint(15f, ink, true); val body = paint(10f, ink); val strong = paint(10.5f, ink, true); val small = paint(9f, mute); val warn = paint(9f, hot, true)
        val name = SimpleDateFormat.getDateInstance(DateFormat.LONG).format(Date(p.checkedAt)) + ", " + Words.time(p.checkedAt)
        fun end() { page?.let { c!!.drawText("Tessera report, $name", m, h - 26f, small); c!!.drawText("$n", w - m - small.measureText("$n"), h - 26f, small); doc.finishPage(it) } }
        fun fresh() { end(); n++; page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, n).create()); c = page!!.canvas; y = m + 10 }
        fun room(need: Float) { if (page == null || y + need > h - 52) fresh() }
        fun cut(t: String, p: TextPaint, width: Float) = TextUtils.ellipsize(t, p, width, TextUtils.TruncateAt.END).toString()
        fun wrap(t: String, p: TextPaint, x: Float, width: Float, step: Float) { var rest = t; while (rest.isNotEmpty()) { room(step); val fit = p.breakText(rest, true, width, null).coerceAtLeast(1); val at = if (fit < rest.length) rest.lastIndexOf(' ', fit).takeIf { it > 0 } ?: fit else fit; c!!.drawText(rest.substring(0, at), x, y, p); y += step; rest = rest.substring(at).trimStart() } }
        fun section(t: String) { room(74f); y += 24; c!!.drawText(t, m, y, head); y += 10; c!!.drawLine(m, y, w - m, y, Paint().apply { color = line; strokeWidth = 1f }); y += 16 }

        fresh(); y += 14; c!!.drawText("What your apps can use", m, y, title); y += 20; c!!.drawText(name, m, y, small); y += 6
        section("At a glance")
        for ((a, b) in listOf("Apps with an icon" to "${p.shown.size}", "Worth a look" to "${p.worth.size}") + Access.entries.map { "Can use ${Words.of(it).name.lowercase().replace("sms", "SMS")}" to "${p.holding(it).size}" }) { room(16f); c!!.drawText(a, m, y, body); c!!.drawText(b, 300f - strong.measureText(b), y, strong); y += 16 }
        if (p.worth.isNotEmpty()) { section("Worth a look"); for ((a, f) in p.worth) { val case = Words.case(a, f, p, p.checkedAt); room(44f); c!!.drawText(cut(case.title, strong, w - 2 * m), m, y, strong); y += 14; for ((_, t, b) in case.facts) wrap("$t. $b", small, m, w - 2 * m, 12f); y += 6 } }
        section("Every app"); var parts = false
        for (a in apps(p)) {
            if (!parts && !a.isShown) { parts = true; section("Parts of Android that have access") }
            val on = Access.entries.filter { a.grant(it).isOn }; val uses = (on.map { "${Words.of(it).name} (${Words.level(it, a.grant(it)).lowercase()})" } + a.powers.map { Words.power(it) }).ifEmpty { listOf("No access") }.joinToString(", ")
            room(46f); val tag = if (p.isHot(a.pkg)) "Worth a look" else ""; c!!.drawText(cut(a.label, strong, w - 2 * m - 90), m, y, strong); if (tag.isNotEmpty()) c!!.drawText(tag, w - m - warn.measureText(tag), y, warn); y += 13
            wrap(uses, body, m, w - 2 * m, 13f)
            val facts = listOfNotNull(Words.source(a), if (a.system) null else "installed ${day(a.installedAt)}", week?.get(a.pkg)?.let { "${Words.size(it.sent)} sent and ${Words.size(it.received)} received in 7 days" }).joinToString(", "); wrap(facts, small, m, w - 2 * m, 12f); y += 8
        }
        section("How to read this"); wrap("This lists what Android allows each app to do. Android doesn’t say whether an app used it. Data counts come from Android and include copying to devices on your own Wi-Fi. Tessera made this report on the phone and sent it nowhere.", small, m, w - 2 * m, 12f)
        end(); doc.writeTo(out); doc.close()
    }
}
