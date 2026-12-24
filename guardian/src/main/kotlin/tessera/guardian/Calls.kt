package tessera.guardian

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import tessera.guard.Caller
import tessera.guard.Calls
import tessera.guardian.ui.GWords
import tessera.ui.Design

/** Android 10 asks about every call, and newer versions only about numbers that aren't in the contacts. */
val STRANGERS_ONLY = Build.VERSION.SDK_INT >= 30

/** Android asks about calls after the parent picked this app as the caller ID and spam app. */
class Screening : CallScreeningService() {
    override fun onScreenCall(d: Call.Details) {
        val g = guard; val s = g.book.sharing; val c = if (d.callDirection != Call.Details.DIRECTION_INCOMING) null else Calls.of(d.handle?.schemeSpecificPart, Build.VERSION.SDK_INT >= 30 && d.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED, g.facts.country())
        val counts = c != null && s.calls && g.book.kin.isNotEmpty() && Calls.counts(c, s.callRules, STRANGERS_ONLY)
        // The call always gets through. It is never blocked, and only stays silent if the parent asked for that.
        respondToCall(d, CallResponse.Builder().setSilenceCall(counts && s.callRules.silence).build()); Log.i(Guard.TAG, "call sign=${c?.sign} counts=$counts")
        if (counts) g.call(c, s.callRules.warn)
    }
}

/** The warning on top of the ringing screen. A plain window of Android's own, because it has to be there at once. */
object Warning {
    private val main = Handler(Looper.getMainLooper()); private var view: View? = null; private var from: WindowManager? = null
    fun show(c: Context, x: Caller, told: List<String>) {
        if (!Settings.canDrawOverlays(c)) return; hide()
        val l = c.guard.look(c.guard.book.setup, c); val d = c.resources.displayMetrics.density; fun px(v: Int) = (v * d).toInt()
        val (bold, plain) = when (l.design) { Design.DAYLIGHT -> tessera.ui.R.font.daylight_600 to tessera.ui.R.font.daylight_400; Design.GRID -> tessera.ui.R.font.grid_600 to tessera.ui.R.font.grid_400; Design.MOSAIC -> tessera.ui.R.font.mosaic_640 to tessera.ui.R.font.mosaic_400 }
        val back = if (l.dark) 0xFF3A170B.toInt() else 0xFFFFE6DC.toInt(); val ink = if (l.dark) 0xFFFFDCCF.toInt() else 0xFF5A1705.toInt()
        fun text(t: String, size: Float, font: Int, col: Int) = TextView(c).apply { text = t; textSize = size; typeface = resources.getFont(font); setTextColor(col); setLineSpacing(0f, 1.12f) }
        val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(px(24), px(22), px(24), px(20)); background = GradientDrawable().apply { setColor(back); cornerRadius = px(28).toFloat() }; elevation = px(12).toFloat()
            addView(text(GWords.caller(x.sign.name, x.region), 24f, bold, ink)); addView(text(GWords.advice(told), 18f, plain, ink).apply { setPadding(0, px(8), 0, px(16)) })
            addView(text("OK", 18f, bold, l.c.onHot.toArgb()).apply { gravity = Gravity.CENTER; minHeight = px(56); background = GradientDrawable().apply { setColor(l.c.hot.toArgb()); cornerRadius = px(28).toFloat() }; setOnClickListener { hide() } }, LinearLayout.LayoutParams(-1, -2)) }
        @Suppress("DEPRECATION") val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
        val w = c.getSystemService(WindowManager::class.java); val wide = minOf(c.resources.displayMetrics.widthPixels - px(32), px(480))
        try { w.addView(box, WindowManager.LayoutParams(wide, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.CENTER; title = "Tessera Guardian warning" }); view = box; from = w; Log.i(Guard.TAG, "warning on screen"); watch(c.getSystemService(AudioManager::class.java), 0, false) } catch (e: RuntimeException) { Log.w(Guard.TAG, "No warning on screen", e) }
    }
    /** Goes with the call. The phone's sound mode tells when it is over, which needs no permission. */
    private fun watch(a: AudioManager, seconds: Int, wasBusy: Boolean) { val v = view ?: return; val busy = a.mode != AudioManager.MODE_NORMAL
        main.postDelayed({ if (view === v) { if ((wasBusy && !busy) || seconds >= if (wasBusy || busy) 180 else 45) hide() else watch(a, seconds + 1, wasBusy || busy) } }, 1000) }
    fun hide() { view?.let { v -> runCatching { from?.removeView(v) } }; view = null }
}
