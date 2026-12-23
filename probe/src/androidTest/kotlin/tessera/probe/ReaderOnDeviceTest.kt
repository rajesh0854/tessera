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
        if (Build.VERSION.SDK_INT >= 37) add("ACCESS_LOCAL_NETWORK")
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

    @Test fun nearbyLevels() {
        val names = buildList { if (Build.VERSION.SDK_INT >= 31) add("BLUETOOTH_CONNECT"); if (Build.VERSION.SDK_INT >= 37) add("ACCESS_LOCAL_NETWORK") }
        assertEquals(if (names.isEmpty()) Grant.NotAsked else Grant.Off, read(Access.NEARBY))
        for (n in names) { set(n, true); assertEquals(n, Grant(Level.ALLOWED), read(Access.NEARBY)); set(n, false); assertEquals(n, Grant.Off, read(Access.NEARBY)) }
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

    /** The fixture app downloads a file of a known size from the computer that runs this phone. */
    @Test fun aKnownDownloadIsCounted() {
        shell("appops set ${context.packageName} GET_USAGE_STATS allow")
        val uid = reader.snapshot().apps.getValue(app).uid
        fun received(): Long {
            shell("dumpsys netstats --poll")
            val now = System.currentTimeMillis()
            return reader.data(now - 6 * 3_600_000L, now + 6 * 3_600_000L)!!.filter { it.uid == uid }.sumOf { it.received }
        }
        // The computer counts as the local network, which Android 17 keeps behind a permission of its own.
        if (Build.VERSION.SDK_INT >= 37) set("ACCESS_LOCAL_NETWORK", true)
        val before = received()
        val id = "run-${System.nanoTime()}"
        shell("am start -W -n $app/.DownloadActivity --es id $id --es url http://10.0.2.2:8099/50mb.bin")
        var line: String? = null
        for (i in 1..90) { line = shell("logcat -d -s fixture:I").lines().firstOrNull { id in it }; if (line != null) break; Thread.sleep(1_000) }
        assertTrue("The download itself must work: $line", line != null && "downloaded=50000000" in line)
        var counted = 0L
        for (i in 1..30) { counted = received() - before; if (counted >= 50_000_000) break; Thread.sleep(1_000) }
        android.util.Log.i("probe", "counted=$counted")
        // Android counts whole packets, so slightly more than the file is right, and less never is.
        assertTrue("Android counted $counted for a file of 50000000 bytes", counted in 50_000_000L..54_000_000L)
    }

    @Test fun openingAnAppGivesItADate() {
        shell("appops set ${context.packageName} GET_USAGE_STATS allow")
        val from = System.currentTimeMillis()
        shell("am start -W -n $app/.DownloadActivity --es id none --es url http://10.0.2.2:8099/none")
        var at: Long? = null
        for (i in 1..20) { at = reader.lastOpened()!![app]; if (at != null && at >= from - 2_000) break; Thread.sleep(1_000) }
        assertTrue("Opened at $from, read as $at", at != null && at in from - 2_000..System.currentTimeMillis() + 2_000)
    }

    @Test fun anAppFileIsReadWithoutInstallingIt() {
        val file = context.packageManager.getApplicationInfo(app, 0).sourceDir
        val a = reader.archive(file)!!
        assertEquals(app, a.pkg); assertEquals("Tessera fixture", a.label)
        assertTrue("android.permission.CAMERA" in a.requested && "android.permission.READ_SMS" in a.requested)
        assertNull(reader.archive(java.io.File(context.cacheDir, "no.apk").apply { writeText("not an app") }.path))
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
