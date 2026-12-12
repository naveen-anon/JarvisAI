package com.jarvis.assistant.util

/**
 * Normalises speech-recognizer output into the compact English/Hinglish vocabulary
 * understood by [com.jarvis.assistant.brain.OfflineBrain].
 *
 * Two things were making Hindi commands silently fall through to the cloud (and then
 * fail with an "API error"):
 *
 * 1. Google STT often returns Devanagari ("कॉल पिताजी"). The command parser only knew
 *    Latin words, so nothing matched.
 * 2. Hindi puts the verb last ("whatsapp खोलो"). The old normaliser swapped "kholo" for
 *    "open" in place, producing "whatsapp open" — which the parser also did not match.
 *
 * We now translate common Devanagari command words, transliterate the remaining names,
 * and re-order Hindi verb-final open/play commands.
 */
object SpeechNormalizer {

    /** Devanagari command vocabulary → the English words OfflineBrain already knows. */
    private val devanagariCommands = listOf(
        // Calls / messages. Longer phrases first.
        "कॉल कर दो" to "call",
        "कॉल करो" to "call",
        "कॉल लगाओ" to "call",
        "कॉल कीजिए" to "call",
        "फोन कर दो" to "call",
        "फोन करो" to "call",
        "फोन लगाओ" to "call",
        "फोन मिलाओ" to "call",
        "डायल करो" to "dial",
        "डायल कर दो" to "dial",
        "मैसेज भेजो" to "message",
        "मैसेज करो" to "message",
        "संदेश भेजो" to "message",
        "फोन खोलो" to "open dialer",
        "डायलर खोलो" to "open dialer",
        "कॉल" to "call",
        "कोल" to "call",
        "फोन" to "call",
        "डायल" to "dial",
        "मैसेज" to "message",
        "संदेश" to "message",
        "व्हाट्सएप" to "whatsapp",
        "व्हाट्सऐप" to "whatsapp",
        "वाट्सएप" to "whatsapp",
        "टेलीग्राम" to "telegram",
        "कैमरा" to "camera",
        "सेटिंग्स" to "settings",
        "सेटिंग" to "settings",
        "यूट्यूब" to "youtube",
        "मैप्स" to "maps",
        "गैलरी" to "gallery",
        "क्रोम" to "chrome",
        "स्पॉटिफ़ाई" to "spotify",
        "स्पॉटिफाई" to "spotify",
        "म्यूजिक" to "music",
        "संगीत" to "music",
        "गाना" to "song",
        "गाने" to "song",
        "वॉल्यूम" to "volume",
        "आवाज़ बढ़ाओ" to "volume up",
        "आवाज बढ़ाओ" to "volume up",
        "आवाज़ कम करो" to "volume down",
        "आवाज कम करो" to "volume down",
        "आवाज़" to "volume",
        "आवाज" to "volume",
        "वाईफाई" to "wifi",
        "वाई-फाई" to "wifi",
        "वाई फाई" to "wifi",
        "ब्लूटूथ" to "bluetooth",
        "टॉर्च" to "flashlight",
        "फ्लैशलाइट" to "flashlight",
        "अलार्म" to "alarm",
        "टाइमर" to "timer",
        "स्टॉपवॉच" to "stopwatch",
        "बैटरी" to "battery",
        "मौसम" to "mausam",
        "कितने बजे" to "what time",
        "समय क्या" to "what time",
        "समय" to "time",
        "तारीख क्या" to "what date",
        "तारीख" to "what date",
        "आज की तारीख" to "what date",
        "कैलेंडर" to "calendar",
        "कॉन्टैक्ट" to "contacts",
        "संपर्क" to "contacts",
        "फोटो" to "photos",
        "तस्वीर" to "photos",
        "रिमाइंडर" to "reminder",
        "नोट" to "note",
        "प्रकाश" to "flashlight",
        "लाइट" to "flashlight",
        "कृपया" to "please",
        "मदद" to "help",
        "क्या कर सकते हो" to "what can you do",
        "याद रखो" to "remember",
        "याद रखना" to "remember",
        "भूल जाओ" to "forget",
        "स्क्रीन" to "screen",
        "पढ़ो" to "read",
        "खोजो" to "search",
        "सर्च करो" to "search",
        "क्या है" to "what is",
        "कहाँ है" to "where is",
        "कौन है" to "who is",
        "बंद करो" to "band karo",
        "बंद कर दो" to "band karo",
        "चालू करो" to "chalu karo",
        "खोल दो" to "kholo",
        "खोलो" to "kholo",
        "चलाओ" to "chalao",
        "बजाओ" to "bajao",
        "सेट करो" to "set karo",
        "लगाओ" to "lagao",
        "जार्विस" to "jarvis",
        "जारविस" to "jarvis",
        "जर्विस" to "jarvis"
    ).sortedByDescending { it.first.length }

    private val replacements = listOf(
        "and lies my screen" to "analyze my screen",
        "and lies the screen" to "analyze my screen",
        "anna lies screen" to "analyze my screen",
        "analysis screen" to "analyze my screen",
        "analyzer screen" to "analyze my screen",
        "analyse ice cream" to "analyze my screen",
        "on my screen what" to "what's on my screen",
        "what is on the screen" to "what's on my screen",
        "read the screen" to "read this page",
        "screen padho" to "read this page",
        "a jarvis" to "hey jarvis",
        "hay jarvis" to "hey jarvis",
        "hey jarwis" to "hey jarvis",
        "morning briefing" to "briefing",
        "daily briefing" to "briefing",
        "what is the weather" to "what's the weather",
        "weather like" to "what's the weather",
        "mausam kaisa" to "mausam",
        "serch for" to "search for",
        "search fro" to "search for",
        "google for" to "search for",
        "look up" to "search for",
        "play the song" to "play song",
        "put on youtube" to "play on youtube",
        "youtube pe chalao" to "play on youtube",
        // NOTE: "kholo"/"band karo" are *not* replaced in place any more — doing that
        // turned "whatsapp kholo" into "whatsapp open", which nothing matched.
        "awaaz badhao" to "volume up",
        "awaaz badhaao" to "volume up",
        "awaaz kam" to "volume down",
        "aaj ki tareekh" to "what date",
        "aaj ka date" to "what date",
        "tareekh kya" to "what date",
        "tareekh" to "what date",
        "kitne baje" to "what time",
        "kitna baja" to "what time",
        "samay kya" to "what time",
        "time kya" to "what time",
        "battery kitni" to "battery",
        "battery kitna" to "battery",
        "charge kitna" to "battery",
        "light jalao" to "flashlight on",
        "light band" to "flashlight off",
        "wifi chalu" to "wifi on",
        "wifi band" to "wifi off",
        "bluetooth chalu" to "bluetooth on",
        "bluetooth band" to "bluetooth off",
        "silent mode" to "mute",
        "torch on" to "flashlight on",
        "torch off" to "flashlight off",
        "torch jalao" to "flashlight on",
        "torch bujhao" to "flashlight off",
        "whats app" to "whatsapp",
        "what's app" to "whatsapp",
        "wake me at" to "set alarm for",
        "alarm at" to "set alarm for",
        "timer of" to "timer for",
        "missed notifications" to "what did i miss",
        "go home" to "go to home screen",
        "show home" to "go to home screen",
        "phone lagao" to "call",
        "phone milao" to "call",
        "phone karo" to "call",
        "call karo" to "call",
        "call lagao" to "call",
        "dial karo" to "dial",
        "message bhejo" to "message",
        "msg bhejo" to "message",
        "sms bhejo" to "message"
    )

    /** Verb-final Hindi constructions → English verb-first order. */
    private val reorderRules = listOf(
        Regex("""^(.+?)\s+(?:kholo|khol do|khol de|kholna|open karo|open kar do|open kar)$""") to "open %s",
        Regex("""^(.+?)\s+(?:chalao|chala do|bajao|baja do|play karo|play kar do)$""") to "play %s",
        Regex("""^(.+?)\s+(?:dikhao|dikha do|show karo|show kar do)$""") to "show %s"
    )

    fun normalize(raw: String): String {
        var s = raw.trim().lowercase()
            .replace(Regex("[\\s]+"), " ")
            .replace(Regex("[.?!;,\u0964\u0965\"“”]"), "")

        // 1) Translate known Devanagari command words before transliterating names.
        for ((wrong, right) in devanagariCommands) {
            if (s.contains(wrong)) s = s.replace(wrong, right)
        }

        // 2) Any remaining Devanagari is usually a contact/app name — transliterate it
        // so the contact matcher can compare it with Latin names (and vice versa).
        if (IndicTransliterator.hasDevanagari(s)) {
            s = IndicTransliterator.toLatin(s)
        }

        // 3) Existing speech-recognition fixes / synonyms. These run before the
        // verb-final reorder so phrases such as "youtube pe chalao" keep their
        // dedicated handling ("play on youtube").
        for ((wrong, right) in replacements) {
            if (s.contains(wrong)) s = s.replace(wrong, right)
        }

        // 4) Reorder Hindi verb-final commands.
        for ((rule, template) in reorderRules) {
            val m = rule.find(s) ?: continue
            val target = m.groupValues[1].trim()
            if (target.isNotBlank()) {
                s = template.format(target)
                break
            }
        }

        // 5) Clean up duplicate spaces created by replacements.
        return s.replace(Regex("\\s+"), " ").trim()
    }
}
