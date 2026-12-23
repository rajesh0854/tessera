package tessera.core

/** The eight kinds of access the app shows. Each covers one or more Android permissions. */
enum class Access { LOCATION, CAMERA, MICROPHONE, CONTACTS, SMS, PHOTOS, ACTIVITY, NEARBY }

/** How far an app's access goes. [rank] orders levels, so that a gain can be told from a loss. */
enum class Level(val rank: Int) {
    /** The app never asks for it. */
    NOT_ASKED(0),
    /** The app asks, and it isn't allowed. */
    OFF(0),
    /** Only the photos the person picked. */
    PICKED_ONLY(1),
    /** While the app is in use. */
    WHILE_IN_USE(2),
    /** Allowed, for access that has no "while in use" choice. */
    ALLOWED(2),
    /** Also when the app is closed. */
    ALL_THE_TIME(3);

    val isOn get() = rank > 0
}

/** [precise] only matters for location: false means Android gives the app an approximate place. */
data class Grant(val level: Level, val precise: Boolean = true) {
    val isOn get() = level.isOn

    fun isMoreThan(other: Grant) =
        level.rank > other.level.rank || (level.isOn && level.rank == other.level.rank && precise && !other.precise)

    companion object {
        val NotAsked = Grant(Level.NOT_ASKED)
        val Off = Grant(Level.OFF)
    }
}

/**
 * One permission from an app's manifest, as Android reports it.
 * [switchedOffByOp] is only read for apps built for Android 5.1 or older. Android always reports their
 * permissions as granted, and records the person's "Don't allow" somewhere else (an app op).
 */
data class Requested(val name: String, val granted: Boolean, val switchedOffByOp: Boolean = false)

/** Turns raw permissions into the levels a person sees in Android's settings. */
object Levels {
    private const val P = "android.permission."

    private val CONTACTS = setOf("READ_CONTACTS", "WRITE_CONTACTS")
    private val SMS = setOf("READ_SMS", "RECEIVE_SMS", "SEND_SMS", "RECEIVE_MMS", "RECEIVE_WAP_PUSH")
    private val NEARBY = setOf("BLUETOOTH_SCAN", "BLUETOOTH_CONNECT", "BLUETOOTH_ADVERTISE", "NEARBY_WIFI_DEVICES", "UWB_RANGING", "RANGING")
    /**
     * New in Android 17. Android switches it on by itself for every app built for an older version that uses the
     * internet. Nobody chose that, and counting it would put almost every app under Nearby.
     */
    private const val LOCAL_NETWORK = "ACCESS_LOCAL_NETWORK"
    private val MEDIA = setOf("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO")

    // Left out on purpose, although Android's settings file them under Contacts and SMS: GET_ACCOUNTS shows which
    // accounts are on the phone, not contacts, and READ_CELL_BROADCASTS shows emergency alerts, not messages.

    /** @param sdk the phone's API level. @param targetSdk the API level the app was built for. */
    fun of(requested: List<Requested>, sdk: Int, targetSdk: Int): Map<Access, Grant> {
        val asked = HashMap<String, Boolean>()
        for (r in requested) if (r.name.startsWith(P)) {
            val on = r.granted && !(targetSdk < 23 && r.switchedOffByOp)
            asked[r.name.removePrefix(P)] = on || asked[r.name.removePrefix(P)] == true
        }
        fun asks(names: Set<String>) = names.any { it in asked }
        fun on(name: String) = asked[name] == true
        fun simple(names: Set<String>, level: Level) = when {
            !asks(names) -> Grant.NotAsked
            names.any(::on) -> Grant(level)
            else -> Grant.Off
        }
        return mapOf(
            Access.LOCATION to location(asked),
            Access.CAMERA to simple(setOf("CAMERA"), Level.WHILE_IN_USE),
            Access.MICROPHONE to simple(setOf("RECORD_AUDIO"), Level.WHILE_IN_USE),
            Access.CONTACTS to simple(CONTACTS, Level.ALLOWED),
            Access.SMS to simple(SMS, Level.ALLOWED),
            Access.PHOTOS to photos(asked, sdk),
            Access.ACTIVITY to simple(setOf("ACTIVITY_RECOGNITION"), Level.ALLOWED),
            // Before Android 12 these are ordinary permissions with no switch, so there is nothing to show.
            Access.NEARBY to if (sdk >= 31) simple(if (sdk >= 37 && targetSdk >= 37) NEARBY + LOCAL_NETWORK else NEARBY, Level.ALLOWED) else Grant.NotAsked,
        )
    }

    private fun location(asked: Map<String, Boolean>): Grant {
        val fine = asked["ACCESS_FINE_LOCATION"]
        val coarse = asked["ACCESS_COARSE_LOCATION"]
        if (fine == null && coarse == null) return Grant.NotAsked
        if (fine != true && coarse != true) return Grant.Off
        // Background location does nothing without one of the two above, so it is read last.
        val level = if (asked["ACCESS_BACKGROUND_LOCATION"] == true) Level.ALL_THE_TIME else Level.WHILE_IN_USE
        return Grant(level, precise = fine == true)
    }

    private fun photos(asked: Map<String, Boolean>, sdk: Int): Grant {
        // Up to Android 12L one storage permission opens photos. From Android 13 it no longer does,
        // and Android adds the newer permissions to older apps by itself.
        if (sdk < 33) return when (asked["READ_EXTERNAL_STORAGE"] ?: asked["WRITE_EXTERNAL_STORAGE"]) {
            null -> Grant.NotAsked
            true -> Grant(Level.ALLOWED)
            false -> Grant.Off
        }
        val picked = asked["READ_MEDIA_VISUAL_USER_SELECTED"]
        return when {
            MEDIA.any { asked[it] == true } -> Grant(Level.ALLOWED)
            picked == true -> Grant(Level.PICKED_ONLY)
            picked == null && MEDIA.none { it in asked } -> Grant.NotAsked
            else -> Grant.Off
        }
    }
}
