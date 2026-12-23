package tessera.fixture

import android.app.Activity
import android.os.Bundle
import android.util.Log
import java.net.URL
import kotlin.concurrent.thread

/** Downloads one address, throws the bytes away and writes down how many there were. */
class DownloadActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val address = intent.getStringExtra("url") ?: return finish()
        thread {
            val result = runCatching {
                var total = 0L
                URL(address).openStream().use { s -> val b = ByteArray(65_536); while (true) { val n = s.read(b); if (n < 0) break; total += n } }
                "downloaded=$total"
            }.getOrElse { "failed=${it.javaClass.simpleName} ${it.message}" }
            Log.i("fixture", "${intent.getStringExtra("id")} $result")
            runOnUiThread { finish() }
        }
    }
}
