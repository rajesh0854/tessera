package tessera.guardian

import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Firebase only rings the bell. The message is empty, and the phone then fetches the sealed note itself. */
object Push {
    fun start(g: Guard) {
        if (BuildConfig.FIREBASE_APP.isEmpty()) return
        try {
            if (FirebaseApp.getApps(g.app).isEmpty()) FirebaseApp.initializeApp(g.app, FirebaseOptions.Builder().setApplicationId(BuildConfig.FIREBASE_APP).setApiKey(BuildConfig.FIREBASE_KEY).setProjectId(BuildConfig.FIREBASE_PROJECT).setGcmSenderId(BuildConfig.FIREBASE_SENDER).build())
            FirebaseMessaging.getInstance().token.addOnSuccessListener { g.push(it) }
        } catch (e: RuntimeException) { Log.w(Guard.TAG, "No push on this phone", e) }
    }
}
class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) = guard.push(token)
    override fun onMessageReceived(m: RemoteMessage) = guard.postNow()
}
