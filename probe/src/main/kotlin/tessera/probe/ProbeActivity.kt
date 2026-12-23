package tessera.probe

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/** Plain on purpose: a list of questions and what this phone answered. */
class ProbeActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var questions: Questions
    private lateinit var results: LinearLayout
    private lateinit var run: Button
    private lateinit var job: Button
    private lateinit var access: Button
    private var answers: List<Answer> = emptyList()

    override fun onCreate(state: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        super.onCreate(state)
        questions = Questions(this)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        fun button(label: String, tap: () -> Unit) = Button(this).apply { text = label; isAllCaps = false; setOnClickListener { tap() } }.also { page.addView(it) }

        page.addView(text("Tessera probe", 26f, bold = true))
        page.addView(text("This test app reads the list of apps on this phone and what each may use, and shows what Android answers. Nothing leaves the phone: the app has no internet permission.", 16f))
        access = button("Allow usage access") { open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        run = button("Run every check") { runAll() }
        job = button("") { if (CheckJob.isOn(this)) CheckJob.stop(this) else CheckJob.start(this); refresh() }
        button("Save a report without app names") { save() }
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(results)

        val scroll = ScrollView(this).apply { addView(page); clipToPadding = false }
        // From Android 15 the app draws behind the status bar, so it makes its own room.
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(b.left, b.top, b.right, b.bottom)
            }
            insets
        }
        setContentView(scroll)
        if (state == null && intent.getBooleanExtra("run", false)) runAll()
    }

    override fun onResume() { super.onResume(); refresh() }
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }

    private fun refresh() {
        job.text = if (CheckJob.isOn(this)) "Stop the 15-minute check test" else "Start the 15-minute check test"
        access.visibility = if (tessera.reader.PhoneReader(this).hasUsageAccess()) View.GONE else View.VISIBLE
    }

    private fun runAll() {
        run.isEnabled = false; run.text = "Checking…"
        worker.execute {
            val found = questions.ask()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                answers = found; run.isEnabled = true; run.text = "Run every check again"; show()
            }
        }
    }

    private fun show() {
        results.removeAllViews()
        for (a in answers) {
            results.addView(text(a.question, 20f, bold = true))
            a.howToCheck?.let { results.addView(text(it, 15f)) }
            results.addView(text(a.lines.joinToString("\n") { questions.named(it) }, 14f).apply { typeface = Typeface.MONOSPACE; setTextIsSelectable(true) })
        }
    }

    private fun text(s: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; if (bold) { setTypeface(typeface, Typeface.BOLD); isAccessibilityHeading = true }
        val gap = (10 * resources.displayMetrics.density).toInt(); setPadding(0, gap, 0, gap / 2)
    }

    private fun open(i: Intent) { runCatching { startActivity(i) } }

    private fun save() {
        if (answers.isEmpty()) return runAll()
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "tessera-probe-${Build.MODEL.replace(' ', '-')}.txt"), SAVE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val to: Uri = data?.data ?: return
        if (request != SAVE || result != RESULT_OK) return
        val report = questions.report(answers)
        worker.execute { contentResolver.openOutputStream(to, "wt")?.use { it.write(report.toByteArray()) } }
    }

    private companion object { const val SAVE = 7 }
}
