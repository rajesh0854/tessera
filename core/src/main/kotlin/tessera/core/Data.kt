package tessera.core

/** One row from Android's data counters, in bytes. */
data class DataRow(val uid: Int, val mobile: Boolean, val onScreen: Boolean, val received: Long, val sent: Long)

data class DataUse(
    val wifiReceived: Long = 0, val wifiSent: Long = 0, val mobileReceived: Long = 0, val mobileSent: Long = 0,
    /** The part used while the app was not on screen. */
    val offScreenReceived: Long = 0, val offScreenSent: Long = 0,
) {
    val offScreen get() = offScreenReceived + offScreenSent
    val wifi get() = wifiReceived + wifiSent
    val mobile get() = mobileReceived + mobileSent
    val received get() = wifiReceived + mobileReceived
    val sent get() = wifiSent + mobileSent
    val total get() = received + sent

    operator fun plus(r: DataRow) = copy(
        wifiReceived = wifiReceived + if (r.mobile) 0 else r.received,
        wifiSent = wifiSent + if (r.mobile) 0 else r.sent,
        mobileReceived = mobileReceived + if (r.mobile) r.received else 0,
        mobileSent = mobileSent + if (r.mobile) r.sent else 0,
        offScreenReceived = offScreenReceived + if (r.onScreen) 0 else r.received,
        offScreenSent = offScreenSent + if (r.onScreen) 0 else r.sent,
    )
}

/** Apps that share one Android ID can't be told apart, so they stand together in one entry. */
data class DataEntry(val uid: Int, val pkgs: List<String>, val use: DataUse)

object DataTotals {
    /** One app's own use, for apps that share their ID with no other. */
    fun byApp(entries: List<DataEntry>): Map<String, DataUse> = entries.filter { it.pkgs.size == 1 }.associate { it.pkgs[0] to it.use }

    /** The ID Android uses for apps that have been removed since. */
    const val REMOVED_APPS = -4
    /** The ID Android uses for data shared with other devices over a hotspot. */
    const val HOTSPOT = -5

    /** Every byte in [rows] lands in exactly one entry. An ID with no known app keeps an empty name list. */
    fun of(rows: List<DataRow>, apps: Collection<App>): List<DataEntry> {
        val names = apps.groupBy({ it.uid }, { it.pkg })
        return rows.groupBy { it.uid }
            .map { (uid, r) -> DataEntry(uid, names[uid].orEmpty().sorted(), r.fold(DataUse()) { sum, x -> sum + x }) }
            .filter { it.use.total > 0 }
            .sortedWith(compareByDescending<DataEntry> { it.use.total }.thenBy { it.uid })
    }
}
