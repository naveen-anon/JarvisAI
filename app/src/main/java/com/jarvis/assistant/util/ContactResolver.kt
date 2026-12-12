package com.jarvis.assistant.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

/**
 * Robust contact lookup for voice commands.
 *
 * Plain `DISPLAY_NAME LIKE "%pita ji%"` search is not enough in real life:
 *  - the contact may be saved in Devanagari ("पिता जी") while STT returns Latin, or vice versa;
 *  - people save relations as "Papa", "Dad", "Pita ji";
 *  - STT often inserts/removes a space or a letter.
 *
 * This resolver normalises both sides (transliteration + honourific removal + common
 * relation aliases) and then scores candidates instead of trusting a single SQL LIKE.
 */
class ContactResolver(private val context: Context) {

    data class Hit(
        val displayName: String,
        val number: String,
        val type: Int
    )

    val hasPermission: Boolean
        get() = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    fun resolve(query: String): Hit? {
        val raw = query.trim()
        if (raw.isEmpty()) return null

        // A spoken phone number is its own answer.
        val digitsOnly = raw.filter { it.isDigit() || it == '+' }
        if (digitsOnly.count { it.isDigit() } >= 5) {
            return Hit(raw, digitsOnly, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
        }

        if (!hasPermission) return null

        val queryKey = NameKey.of(raw)
        if (queryKey.isBlank()) return null

        return try {
            val candidates = readCandidates()
            var best: Hit? = null
            var bestScore = 0
            for (c in candidates) {
                val score = score(queryKey, c.key) +
                    (if (c.type == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE) 25 else 0) +
                    (if (c.primary) 10 else 0)
                if (score > bestScore) {
                    bestScore = score
                    best = Hit(c.name, c.number, c.type)
                }
            }
            if (bestScore >= MIN_SCORE) best else null
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private data class Candidate(
        val name: String,
        val number: String,
        val type: Int,
        val primary: Boolean,
        val key: String
    )

    private fun readCandidates(): List<Candidate> {
        val resolver = context.contentResolver
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            "is_primary"
        )
        val out = ArrayList<Candidate>(256)
        resolver.query(uri, projection, null, null, null)?.use { c ->
            val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val typeIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
            val primaryIdx = c.getColumnIndex("is_primary")
            if (nameIdx < 0 || numIdx < 0) return emptyList()
            var scanned = 0
            while (c.moveToNext() && scanned < MAX_SCAN) {
                scanned++
                val name = c.getString(nameIdx)?.trim().orEmpty()
                val number = c.getString(numIdx)?.trim().orEmpty()
                if (name.isBlank() || number.isBlank()) continue
                out += Candidate(
                    name = name,
                    number = number,
                    type = if (typeIdx >= 0) c.getInt(typeIdx) else 0,
                    primary = primaryIdx >= 0 && c.getInt(primaryIdx) > 0,
                    key = NameKey.of(name)
                )
            }
        }
        return out
    }

    private fun score(query: String, candidate: String): Int {
        if (query.isBlank() || candidate.isBlank()) return 0
        if (query == candidate) return 1000

        val qAlias = NameKey.canonical(query)
        val cAlias = NameKey.canonical(candidate)
        if (qAlias == cAlias) return 950

        if (candidate.startsWith(query) || query.startsWith(candidate)) return 820
        if (candidate.contains(query) || query.contains(candidate)) return 650

        val qParts = query.split(' ').filter { it.isNotBlank() }
        if (qParts.isNotEmpty() && qParts.all { candidate.contains(it) }) return 700

        val distance = levenshtein(qAlias, cAlias)
        val allowed = if (qAlias.length <= 4) 1 else 2
        if (distance <= allowed) return 500 - distance * 100

        return 0
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(
                    current[j - 1] + 1,
                    previous[j] + 1,
                    previous[j - 1] + cost
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }

    companion object {
        private const val MAX_SCAN = 4000
        private const val MIN_SCORE = 250
    }

    /**
     * Canonical comparison key for a contact name. Pure Kotlin so it can also be used
     * by other helpers/tests without an Android Context.
     */
    object NameKey {
        private val honourifics = setOf(
            "ji", "jii", "jee", "bhai", "bhaiya", "bhaiyya", "didi", "di",
            "behen", "behn", "ben", "sir", "madam", "mam", "sahab", "sahib",
            "uncle", "aunty", "auntyji", "shri", "smt", "mr", "mrs", "ms"
        )

        private val relationAliases = mapOf(
            "papa" to "pita", "papaji" to "pita", "pita" to "pita", "pitaji" to "pita",
            "father" to "pita", "dad" to "pita", "daddy" to "pita", "abbu" to "pita",
            "abba" to "pita", "baap" to "pita", "bap" to "pita",
            "mummy" to "maa", "mom" to "maa", "mommy" to "maa", "mother" to "maa",
            "maa" to "maa", "ma" to "maa", "mata" to "maa", "mataji" to "maa",
            "ammi" to "maa", "amma" to "maa",
            "bhai" to "bhai", "brother" to "bhai", "bhaiya" to "bhai",
            "behen" to "behen", "behn" to "behen", "sister" to "behen", "didi" to "behen",
            "wife" to "wife", "biwi" to "wife", "patni" to "wife",
            "husband" to "husband", "pati" to "husband",
            "beta" to "beta", "son" to "beta",
            "beti" to "beti", "daughter" to "beti"
        )

        fun of(name: String): String {
            var s = IndicTransliterator.toLatin(name.lowercase())
            s = s.replace(Regex("[^a-z0-9+ ]"), " ")
            val words = s.split(Regex("\\s+"))
                .filter { it.isNotBlank() && it !in honourifics }
                .map { canonical(it) }
            return words.joinToString(" ").trim()
        }

        fun canonical(word: String): String = relationAliases[word] ?: word
    }
}
