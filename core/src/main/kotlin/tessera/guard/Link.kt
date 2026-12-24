package tessera.guard

import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The two directions a note can go. */
enum class Lane(val path: String) { FROM_PARENT("p"), FROM_FAMILY("f") }

/**
 * What the two phones share and nobody else has. It starts as a code of 16 letters and digits that one person gives the
 * other. Everything else is worked out from it, so the server only ever learns [box] and [token], and can't read a note.
 */
class Link private constructor(val code: String) {
    private fun derive(what: String, bytes: Int) = hmac(hmac(SALT, code.toByteArray()), (what + "\u0001").toByteArray()).copyOf(bytes)
    /** The name of the place on the server where notes wait. */
    val box: String = derive("box", 16).hex()
    /** Proves to the server that this phone may use the box. */
    val token: String = derive("token", 32).hex()
    private val key = SecretKeySpec(derive("key", 32), "AES")

    fun seal(n: Note, lane: Lane): String {
        val nonce = ByteArray(12).also(random::nextBytes); val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce)); c.updateAAD(about(lane))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(nonce + c.doFinal(n.write().toByteArray()))
    }
    /** Null when the note was changed on the way, belongs to another pair or lane, or makes no sense. */
    fun open(sealed: String, lane: Lane): Note? = try {
        val b = Base64.getUrlDecoder().decode(sealed); val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, b, 0, 12)); c.updateAAD(about(lane))
        Note.read(String(c.doFinal(b, 12, b.size - 12)))
    } catch (_: GeneralSecurityException) { null } catch (_: IllegalArgumentException) { null }
    private fun about(lane: Lane) = "$box/${lane.path}".toByteArray()

    /** As people see it: KQ7F-9M2X-TR4B-WJ8P. */
    val shown get() = code.chunked(4).joinToString("-")
    override fun equals(other: Any?) = other is Link && other.code == code
    override fun hashCode() = code.hashCode()
    override fun toString() = "Link"

    companion object {
        private val random = SecureRandom()
        private val SALT = "tessera guardian 1".toByteArray()
        /** 32 signs, without I, L, O and U, which are easy to mix up when read out loud or typed. */
        private const val SIGNS = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        const val LENGTH = 16

        fun new() = Link(String(CharArray(LENGTH) { SIGNS[random.nextInt(32)] }))
        /** Finds a code in what someone typed or pasted, also in the middle of a message. */
        fun find(text: String): Link? {
            fun clean(s: String) = s.uppercase().replace('O', '0').replace('I', '1').replace('L', '1')
            val whole = clean(text.filter { it.isLetterOrDigit() }); if (whole.length == LENGTH && whole.all { it in SIGNS }) return Link(whole)
            return Regex("(?<![0-9A-Za-z])[0-9A-Za-z]{4}([- ])[0-9A-Za-z]{4}\\1[0-9A-Za-z]{4}\\1[0-9A-Za-z]{4}(?![0-9A-Za-z])").findAll(text).map { m -> clean(m.value.filter { it.isLetterOrDigit() }) }.firstOrNull { c -> c.all { it in SIGNS } }?.let(::Link)
        }
        fun hash(token: String) = MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).hex()
        private fun hmac(key: ByteArray, x: ByteArray) = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(x) }
        private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
    }
}

enum class Say {
    /** Family to parent. LEFT goes both ways. */ HELLO, SEEN,
    /** Parent to family. */ JOINED, STATUS, CALL_ME, CALL, LOW, UNUSED, APP, PAUSED, RESUMED, LEFT;
    /** Something to tell the family about, and not only a new state. */
    val isAlert get() = this == CALL_ME || this == CALL || this == LOW || this == UNUSED || this == APP
}

/** One note between the phones. [with] holds the few facts that go along, and everything in it is shown to the parent. */
data class Note(val say: Say, val at: Long, val id: String = newId(), val with: Map<String, String> = emptyMap()) {
    operator fun get(k: String) = with[k]
    fun write() = (listOf("say=$say", "at=$at", "id=$id") + with.map { "+${it.key}=${it.value.replace("\\", "\\\\").replace("\n", "\\n")}" }).joinToString("\n")

    companion object {
        private val random = SecureRandom()
        fun newId() = "%016x".format(random.nextLong())
        fun read(s: String): Note? = runCatching {
            val m = s.split('\n').associate { l -> val i = l.indexOf('='); l.substring(0, i) to l.substring(i + 1) }
            Note(Say.valueOf(m.getValue("say")), m.getValue("at").toLong(), m.getValue("id"), m.filterKeys { it.startsWith("+") }.entries.associate { it.key.drop(1) to back(it.value) })
        }.getOrNull()
        private fun back(s: String): String { val b = StringBuilder(); var i = 0; while (i < s.length) { val c = s[i++]; if (c == '\\' && i < s.length) { val n = s[i++]; b.append(if (n == 'n') '\n' else n) } else b.append(c) }; return b.toString() }
    }
}

/** What the server answers when asked for notes: its clock, when each side last wrote, when the box was [made], and the notes. */
data class Post(val now: Long, val lastFromParent: Long, val lastFromFamily: Long, val made: Long, val notes: List<Item>) {
    data class Item(val seq: Long, val at: Long, val body: String)
    companion object {
        fun read(s: String): Post? = runCatching { val l = s.trim().split('\n'); val h = l[0].split(' '); Post(h[0].toLong(), h[1].toLong(), h[2].toLong(), h[3].toLong(), l.drop(1).filter { it.isNotEmpty() }.map { val f = it.split(' '); Item(f[0].toLong(), f[1].toLong(), f[2]) }) }.getOrNull()
    }
}
