package tessera.core

import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.test.*

class DataTest {
    private fun app(p: String, uid: Int) = App(p, p, uid, 1, 0, 0)

    @Test fun `every byte lands in exactly one entry`() = repeat(100) { seed ->
        val r = Random(seed)
        val rows = List(300) { DataRow(listOf(-5, -4, 1000, 10_001, 10_002, 10_003).random(r), r.nextBoolean(), r.nextBoolean(), r.nextLong(1_000_000), r.nextLong(1_000_000)) }
        val out = DataTotals.of(rows, listOf(app("a", 10_001), app("b", 10_002), app("c", 10_002)))
        assertEquals(rows.sumOf { it.received }, out.sumOf { it.use.received }); assertEquals(rows.sumOf { it.sent }, out.sumOf { it.use.sent })
        assertEquals(rows.filter { it.mobile }.sumOf { it.received + it.sent }, out.sumOf { it.use.mobileReceived + it.use.mobileSent })
        assertEquals(rows.filter { !it.onScreen }.sumOf { it.received + it.sent }, out.sumOf { it.use.offScreen })
        assertEquals(out.map { it.uid }.distinct(), out.map { it.uid }); assertEquals(out.sortedByDescending { it.use.total }.map { it.use.total }, out.map { it.use.total })
        assertEquals(listOf("b", "c"), out.single { it.uid == 10_002 }.pkgs); assertEquals(emptyList(), out.single { it.uid == -4 }.pkgs)
    }
}
