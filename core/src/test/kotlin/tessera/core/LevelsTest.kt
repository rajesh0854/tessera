package tessera.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class LevelsTest {
    private fun ask(vararg p: Pair<String, Boolean>) = p.map { Requested("android.permission." + it.first, it.second) }
    private fun loc(vararg p: Pair<String, Boolean>) = Levels.of(ask(*p), 36, 36).getValue(Access.LOCATION)

    @Test fun `location is read as Android shows it`() {
        assertEquals(Grant.NotAsked, loc("CAMERA" to true))
        assertEquals(Grant.Off, loc("ACCESS_FINE_LOCATION" to false, "ACCESS_COARSE_LOCATION" to false))
        assertEquals(Grant(Level.WHILE_IN_USE), loc("ACCESS_FINE_LOCATION" to true, "ACCESS_COARSE_LOCATION" to true, "ACCESS_BACKGROUND_LOCATION" to false))
        assertEquals(Grant(Level.WHILE_IN_USE, precise = false), loc("ACCESS_FINE_LOCATION" to false, "ACCESS_COARSE_LOCATION" to true))
        assertEquals(Grant(Level.ALL_THE_TIME), loc("ACCESS_FINE_LOCATION" to true, "ACCESS_COARSE_LOCATION" to true, "ACCESS_BACKGROUND_LOCATION" to true))
        assertEquals(Grant(Level.ALL_THE_TIME, precise = false), loc("ACCESS_FINE_LOCATION" to false, "ACCESS_COARSE_LOCATION" to true, "ACCESS_BACKGROUND_LOCATION" to true))
    }

    @Test fun `background location alone is not access`() = assertEquals(Grant.Off, loc("ACCESS_COARSE_LOCATION" to false, "ACCESS_BACKGROUND_LOCATION" to true))

    @Test fun `photos follow the version of Android`() {
        fun p(sdk: Int, vararg q: Pair<String, Boolean>) = Levels.of(ask(*q), sdk, 36).getValue(Access.PHOTOS)
        assertEquals(Grant(Level.ALLOWED), p(36, "READ_MEDIA_IMAGES" to true, "READ_MEDIA_VISUAL_USER_SELECTED" to true))
        assertEquals(Grant(Level.PICKED_ONLY), p(36, "READ_MEDIA_IMAGES" to false, "READ_MEDIA_VISUAL_USER_SELECTED" to true))
        assertEquals(Grant.Off, p(36, "READ_MEDIA_VIDEO" to false))
        assertEquals(Grant.NotAsked, p(36, "READ_EXTERNAL_STORAGE" to true)) // opens nothing from Android 13 on
        assertEquals(Grant(Level.ALLOWED), p(32, "READ_EXTERNAL_STORAGE" to true))
        assertEquals(Grant.Off, p(29, "READ_EXTERNAL_STORAGE" to false))
        assertEquals(Grant.NotAsked, p(32, "READ_MEDIA_IMAGES" to false)) // unknown to Android 12L
    }

    @Test fun `apps built for Android 5 are only on when their switch is on`() {
        val on = listOf(Requested("android.permission.CAMERA", granted = true))
        val off = listOf(Requested("android.permission.CAMERA", granted = true, switchedOffByOp = true))
        assertEquals(Grant(Level.WHILE_IN_USE), Levels.of(on, 36, 22)[Access.CAMERA])
        assertEquals(Grant.Off, Levels.of(off, 36, 22)[Access.CAMERA])
        assertEquals(Grant(Level.WHILE_IN_USE), Levels.of(off, 36, 23)[Access.CAMERA])
    }

    @Test fun `nearby has a switch only from Android 12`() {
        val r = ask("BLUETOOTH_CONNECT" to true)
        assertEquals(Grant.NotAsked, Levels.of(r, 30, 36)[Access.NEARBY])
        assertEquals(Grant(Level.ALLOWED), Levels.of(r, 31, 36)[Access.NEARBY])
    }

    @Test fun `local network counts only for apps built for Android 17`() {
        val r = ask("ACCESS_LOCAL_NETWORK" to true)
        assertEquals(Grant(Level.ALLOWED), Levels.of(r, 37, 37)[Access.NEARBY])
        assertEquals(Grant.NotAsked, Levels.of(r, 37, 36)[Access.NEARBY]) // switched on by Android, not by the person
        assertEquals(Grant.NotAsked, Levels.of(r, 36, 37)[Access.NEARBY])
    }

    @Test fun `accounts are not contacts and emergency alerts are not messages`() {
        val m = Levels.of(ask("GET_ACCOUNTS" to true, "READ_CELL_BROADCASTS" to true), 36, 36)
        assertEquals(Grant.NotAsked, m[Access.CONTACTS]); assertEquals(Grant.NotAsked, m[Access.SMS])
    }

    @Test fun `one allowed permission of a group is enough, and look-alike names are ignored`() {
        assertEquals(Grant(Level.ALLOWED), Levels.of(ask("READ_CONTACTS" to false, "WRITE_CONTACTS" to true), 36, 36)[Access.CONTACTS])
        assertEquals(Grant.NotAsked, Levels.of(listOf(Requested("com.evil.permission.CAMERA", true)), 36, 36)[Access.CAMERA])
        assertEquals(Access.entries.toSet(), Levels.of(emptyList(), 36, 36).keys)
    }

    @Test fun `gains and losses are ordered`() {
        val whenUsed = Grant(Level.WHILE_IN_USE); val rough = Grant(Level.WHILE_IN_USE, false); val always = Grant(Level.ALL_THE_TIME)
        assert(always.isMoreThan(whenUsed) && whenUsed.isMoreThan(rough) && rough.isMoreThan(Grant.Off))
        assert(!Grant.Off.isMoreThan(Grant.NotAsked) && !whenUsed.isMoreThan(whenUsed) && !rough.isMoreThan(always))
    }
}
