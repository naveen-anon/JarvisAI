package com.jarvis.assistant.util

/**
 * Lightweight Devanagari → Latin transliteration.
 *
 * This is intentionally *phonetic* rather than a scholarly ISO transliteration: it is
 * used to compare a spoken contact name ("पिता जी") with the name saved in the phone
 * book ("Pita ji"), and to let the on-device command parser understand Hindi transcripts.
 *
 * It is not perfect for every conjunct in the language, but it covers the sounds that
 * matter for names, apps and voice commands. Digits are converted as well, so
 * "अलार्म ७ बजे" becomes "alarm 7 baje".
 */
object IndicTransliterator {

    private val consonants = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "n",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
        'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l", 'ऱ' to "r",
        'ऩ' to "n", 'ऱ' to "r", 'ऴ' to "zh", 'ॹ' to "z",
        // Pre-composed nukta letters (U+0958 – U+095F)
        'क़' to "q", 'ख़' to "kh", 'ग़' to "g", 'ज़' to "z",
        'ड़' to "r", 'ढ़' to "rh", 'फ़' to "f", 'य़' to "y"
    )

    private val independentVowels = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "i", 'उ' to "u",
        'ऊ' to "u", 'ऋ' to "ri", 'ॠ' to "ri", 'ऌ' to "li", 'ॡ' to "li",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o",
        'ऍ' to "e", 'ऎ' to "e", 'ऒ' to "o", 'ॐ' to "om"
    )

    private val matras = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u",
        'ृ' to "ri", 'ॄ' to "ri", 'ॢ' to "li", 'ॣ' to "li",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au",
        'ॉ' to "o", 'ॅ' to "e", 'ॆ' to "e", 'ॊ' to "o"
    )

    private val digits = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9'
    )

    private const val VIRAMA = '\u094D'   // ्
    private const val NUKTA = '\u093C'    // ़
    private const val ANUSVARA = '\u0902' // ं
    private const val CHANDRABINDU = '\u0901' // ँ
    private const val VISARGA = '\u0903'  // ः

    fun hasDevanagari(text: String): Boolean = text.any { it in '\u0900'..'\u097F' }

    fun toLatin(input: String): String {
        if (!hasDevanagari(input)) return input
        val out = StringBuilder(input.length + 8)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c in '\u0900'..'\u097F' -> {
                    // Vowel sign
                    if (c in matras) {
                        out.append(matras[c])
                        i++
                        continue
                    }
                    // Independent vowel
                    val vowel = independentVowels[c]
                    if (vowel != null) {
                        out.append(vowel)
                        i++
                        continue
                    }
                    // Modifiers
                    if (c == ANUSVARA || c == CHANDRABINDU) {
                        out.append('n')
                        i++
                        continue
                    }
                    if (c == VISARGA) {
                        out.append('h')
                        i++
                        continue
                    }
                    if (c == VIRAMA) {
                        // A stray virama just suppresses a vowel.
                        i++
                        continue
                    }
                    if (c == NUKTA) {
                        i++
                        continue
                    }
                    // Consonant
                    val base = consonants[c]
                    if (base != null) {
                        out.append(base)
                        i++
                        // Consume nukta and remap if needed.
                        if (i < input.length && input[i] == NUKTA) {
                            val nuktaBase = when (c) {
                                'क' -> "q"
                                'ख' -> "kh"
                                'ग' -> "g"
                                'ज' -> "z"
                                'ड' -> "r"
                                'ढ' -> "rh"
                                'फ' -> "f"
                                'य' -> "y"
                                else -> null
                            }
                            if (nuktaBase != null) {
                                out.setLength(out.length - base.length)
                                out.append(nuktaBase)
                            }
                            i++
                        }
                        // Virama = no inherent vowel.
                        if (i < input.length && input[i] == VIRAMA) {
                            i++
                            continue
                        }
                        // A matra replaces the inherent "a".
                        if (i < input.length && input[i] in matras) {
                            out.append(matras[input[i]])
                            i++
                            continue
                        }
                        // Modifiers can follow a consonant directly.
                        if (i < input.length && (input[i] == ANUSVARA || input[i] == CHANDRABINDU)) {
                            out.append('n')
                            i++
                        } else if (i < input.length && input[i] == VISARGA) {
                            out.append('h')
                            i++
                        }
                        out.append('a')
                        continue
                    }
                    // Unknown Devanagari mark — drop it rather than emit a box.
                    i++
                }
                c in digits -> {
                    out.append(digits[c])
                    i++
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    /** Lowercase, transliterate, and strip everything that is not a letter or digit. */
    fun searchKey(input: String): String =
        toLatin(input.lowercase())
            .replace(Regex("[^a-z0-9+]"), "")
}
