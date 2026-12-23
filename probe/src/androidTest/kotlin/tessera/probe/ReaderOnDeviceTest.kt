package tessera.probe

import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import tessera.core.Access
import tessera.core.Grant
import tessera.core.Level
import tessera.core.Timeline
import tessera.core.What
import tessera.reader.PhoneReader

/** Switches real permissions on and off on a running Android and checks that each one is read as it is. */
@RunWith(AndroidJUnit4::class)
class ReaderOnDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val reader = PhoneReader(context)
    private val app = "tessera.fixture"

    private fun shell(cmd: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(cmd)).use { it.readBytes().decodeToString() }

    private fun set(name: String, on: Boolean) { shell("pm ${if (on) "grant" else "revoke"} $app android.permission.$name") }
    private fun read(a: Access) = reader.snapshot().apps.getValue(app).grant(a)

    private val all = buildList {
        addAll(listOf("ACCESS_BACKGROUND_LOCATION", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "CAMERA", "RECORD_AUDIO", "READ_CONTACTS", "READ_SMS", "ACTIVITY_RECOGNITION"))
        if (Build.VERSION.SDK_INT >= 31) add("BLUETOOTH_CONNECT")
        if (Build.VERSION.SDK_INT >= 33) addAll(listOf("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO")) else add("READ_EXTERNAL_STORAGE")
        if (Build.VERSION.SDK_INT >= 34) add("READ_MEDIA_VISUAL_USER_SELECTED")
    }

    @Before fun start() {
        assertTrue("The fixture app must be installed first", app in reader.snapshot().apps)
        all.forEach { set(it, false) }
    }

    @Test fun simpleSwitches() {
        val cases = mapOf("CAMERA" to (Access.CAMERA to Level.WHILE_IN_USE), "RECORD_AUDIO" to (Access.MICROPHONE to Level.WHILE_IN_USE),
            "READ_CONTACTS" to (Access.CONTACTS to Level.ALLOWED), "READ_SMS" to (Access.SMS to Level.ALLOWED), "ACTIVITY_RECOGNITION" to (Access.ACTIVITY to Level.ALLOWED))
        for ((name, want) in cases) {
            assertEquals(name, Grant.Off, read(want.first))
            set(name, true); assertEquals(name, Grant(want.second), read(want.first))
            set(name, false); assertEquals(name, Grant.Off, read(want.first))
        }
    }

    @Test fun locationLevels() {
        assertEquals(Grant.Off, read(Access.LOCATION))
        set("ACCESS_COARSE_LOCATION", true); assertEquals(Grant(Level.WHILE_IN_USE, precise = false), read(Access.LOCATION))
        set("ACCESS_FINE_LOCATION", true); assertEquals(Grant(Level.WHILE_IN_USE), read(Access.LOCATION))
        set("ACCESS_BACKGROUND_LOCATION", true); assertEquals(Grant(Level.ALL_THE_TIME), read(Access.LOCATION))
    }

    @Test fun photoLevels() {
        if (Build.VERSION.SDK_INT >= 34) { set("READ_MEDIA_VISUAL_USER_SELECTED", true); assertEquals(Grant(Level.PICKED_ONLY), read(Access.PHOTOS)) }
        set(if (Build.VERSION.SDK_INT >= 33) "READ_MEDIA_IMAGES" else "READ_EXTERNAL_STORAGE", true)
        assertEquals(Grant(Level.ALLOWED), read(Access.PHOTOS))
    }

    @Test fun oneSwitchIsOneLineInTheTimeline() {
        val before = reader.snapshot(); set("CAMERA", true); val after = reader.snapshot()
        val e = Timeline.between(before, after).filter { it.pkg == app }.single()
        assertEquals(What.ACCESS, e.what); assertEquals(Access.CAMERA, e.access); assertTrue(e.isGain)
    }

    @Test fun usageAccessOffMeansUnknownNotZero() {
        shell("appops set ${context.packageName} GET_USAGE_STATS ignore")
        assertNull(reader.lastOpened()); assertNull(reader.data(0, System.currentTimeMillis()))
        shell("appops set ${context.packageName} GET_USAGE_STATS allow")
        assertNotNull(reader.lastOpened()); assertNotNull(reader.data(0, System.currentTimeMillis()))
    }

    /** Android's shell downloads a file of a known size from the computer that runs this phone. */
    @Test fun aKnownDownloadIsCounted() {
        shell("appops set ${context.packageName} GET_USAGE_STATS allow")
        val shellUid = 2000
        fun received(): Long {
            shell("dumpsys netstats --poll")
            val now = System.currentTimeMillis()
            return reader.data(now - 6 * 3_600_000L, now + 6 * 3_600_000L)!!.filter { it.uid == shellUid }.sumOf { it.received }
        }
        val before = received()
        val got = shell("curl -s -o /dev/null -w %{size_download} http://10.0.2.2:8099/50mb.bin").trim().toLongOrNull()
        assertEquals("The download itself must work", 50_000_000L, got)
        var counted = 0L
        for (i in 1..20) { counted = received() - before; if (counted >= 50_000_000) break; Thread.sleep(1_000) }
        // Android counts whole packets, so a little more than the file is right. Less than the file never is.
        val extra = (counted - 50_000_000) / 500_000.0
        android.util.Log.i("probe", "counted $counted of 50000000, $extra percent more")
        assertTrue("Android counted $counted for 50000000 bytes", extra in 0.0..8.0)
    }

    @Test fun theListIsTheListAndroidHas() {
        val android = shell("pm list packages --user 0").lines().filter { it.startsWith("package:") }.map { it.removePrefix("package:").trim() }.toSet()
        assertEquals(android, reader.snapshot().apps.filterValues { !it.archived }.keys)
    }

    @Test fun everyQuestionGetsAnAnswer() {
        val q = Questions(context); val answers = q.ask()
        assertEquals(10, answers.size)
        for (a in answers) assertTrue(a.question + ": " + a.lines, a.lines.none { it.startsWith("Failed") })
        val label = reader.snapshot().apps.getValue(app).label
        assertTrue("The saved report must not name apps", label !in q.report(answers) && app !in q.report(answers))
    }
}
