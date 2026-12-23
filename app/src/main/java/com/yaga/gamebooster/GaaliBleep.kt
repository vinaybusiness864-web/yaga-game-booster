package com.yaga.gamebooster

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Gaali Bleep engine: multilingual profanity detection (native script + Roman
 * transliteration) with fuzzy matching, plus 1kHz beep replacement in PCM audio.
 * Detection quality ultimately depends on the phone's speech recognizer.
 */
object GaaliBleep {

    data class Hit(val word: String, val startMs: Long, val endMs: Long)

    // Built-in patterns across major languages (Roman + native script).
    // Stored raw; matching normalizes both sides (case, punctuation, repeated letters).
    private val builtin: List<String> = listOf(
        // Hindi / Hinglish (Roman)
        "madarchod", "maderchod", "bhenchod", "behenchod", "bhenchodd", "chod", "chodu",
        "chutiya", "chutiye", "chutiyapa", "lund", "lauda", "loda", "lavde", "gaand", "gandu",
        "harami", "haramkhor", "kutta", "kutiya", "kamina", "kamine", "saala", "saale",
        "bhosdi", "bhosdike", "bhosdiwala", "randi", "raand", "hijda", "chakka",
        "tatti", "jhant", "jhaant", "bakchod", "bakchodi", "chut", "choot", "phuddi",
        "muth", "suar", "gadha", "ullu", "bewakoof", "nalayak", "besharam", "chinal",
        "gashti", "rakhail", "dalla", "bhadwa", "bhadwe", "tanchi",
        // Hindi (Devanagari)
        "मादरचोद", "बहनचोद", "भेनचोद", "चूतिया", "चुतिया", "लंड", "लौड़ा", "गांड", "गांडू",
        "हरामी", "कुत्ता", "कुतिया", "कमीना", "साला", "भोसड़ी", "रंडी", "हिजड़ा",
        "झांट", "बकचोद", "चूत", "फुद्दी", "सूअर", "गधा", "बेवकूफ", "नालायक", "बेशर्म",
        // Marathi (Roman + Devanagari)
        "aai zavadi", "aai zavadya", "zavadya", "zavadi", "bhadkhav", "bhadkhau",
        "आई झवाडी", "झवाड्या", "भडखाऊ", "लवडा", "चुत्या",
        // Punjabi (Roman + Gurmukhi)
        "bhenchod", "penchod", "lunn", "phuddu", "kutti", "haraami", "kanjar",
        "ਭੈਣਚੋਦ", "ਲੁੰਨ", "ਫੁੱਦੂ", "ਕੰਜਰ", "ਹਰਾਮੀ",
        // Bengali (Roman + Bengali script)
        "bal", "baal", "choda", "chodna", "magi", "khanki", "bokachoda", "shala",
        "বাল", "চোদা", "মাগী", "খানকি", "বোকাচোদা", "শালা",
        // Tamil (Roman + Tamil script)
        "punda", "pundai", "oombu", "thevdiya", "koodhi", "sunni", "mayiru", "baadu",
        "புண்டை", "ஊம்பு", "தேவடியா", "சுன்னி", "மயிரு",
        // Telugu (Roman + Telugu script)
        "lanja", "lanjodaka", "dengey", "dengudu", "modda", "gudda", "sulli", "pooku",
        "లంజ", "దెంగుడు", "మొడ్డ", "గుద్ద", "సుల్లి",
        // Kannada / Malayalam (Roman)
        "thika", "sule", "sullu", "nan magane", "myre", "kunna", "poori", "thendi",
        // Urdu (Roman + Urdu script)
        "madarchod", "bhenchod", "haramzada", "haramzadi", "kanjar", "gashti",
        "مادرچود", "بہن چود", "حرامزادہ", "کنجر",
        // Gujarati (Roman)
        "bhosdi", "loda", "gandu", "randi", "harami",
        // English
        "fuck", "fucking", "fucker", "motherfucker", "shit", "bullshit", "bitch",
        "bastard", "asshole", "dick", "pussy", "cock", "whore", "slut", "cunt",
        "damn", "hell", "piss", "wanker", "prick", "douche", "moron", "idiot",
        "stupid", "retard", "nigger", "nigga", "faggot",
        // Spanish / Portuguese
        "puta", "puto", "mierda", "joder", "cabron", "cabrón", "coño", "pendejo",
        "chingada", "verga", "caralho", "porra", "foda", "buceta",
        // French / German / Italian
        "merde", "putain", "connard", "salope", "enculé", "scheisse", "scheiße",
        "arschloch", "hurensohn", "fick", "cazzo", "merda", "stronzo", "puttana",
        // Russian (Roman + Cyrillic)
        "blyat", "suka", "pizdec", "huy", "ebat", "блять", "сука", "пиздец", "хуй",
        // Arabic (Roman + Arabic script)
        "sharmuta", "kos", "zab", "khara", "شرموطة", "كس", "خرا",
        // Japanese / Korean / Chinese (Roman + native)
        "kuso", "chikushou", "bakayarou", "shibal", "ssibal", "gaesaekki", "병신", "씨발",
        "cao", "tamade", "操", "他妈的", "くそ"
    )

    /** Normalize: lowercase, strip punctuation, collapse 3+ repeated letters, squeeze repeats. */
    fun normalize(s: String): String {
        val sb = StringBuilder()
        for (ch in s.lowercase()) {
            if (ch.isLetterOrDigit() || ch == ' ') sb.append(ch)
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun squeeze(s: String): String {
        val sb = StringBuilder()
        var prev: Char? = null
        for (ch in s) {
            if (ch != prev) sb.append(ch)
            prev = ch
        }
        return sb.toString()
    }

    private fun levenshtein(a: String, b: String): Int {
        if (abs(a.length - b.length) > 2) return 99
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]; dp[0] = i
            for (j in 1..b.length) {
                val tmp = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return dp[b.length]
    }

    private var cachedPatterns: List<String>? = null
    private var cachedCustomKey: Int = 0

    private fun patterns(custom: Collection<String>): List<String> {
        val key = custom.hashCode()
        val cached = cachedPatterns
        if (cached != null && key == cachedCustomKey) return cached
        val all = (builtin + custom.map { it.trim() }.filter { it.isNotEmpty() })
            .map { squeeze(normalize(it)) }
            .filter { it.length >= 2 }
            .distinct()
        cachedPatterns = all; cachedCustomKey = key
        return all
    }

    /** Is this single token (or phrase) profanity? Fuzzy: exact-squeezed, contains, edit-distance. */
    fun isProfane(token: String, custom: Collection<String> = emptyList()): Boolean {
        val t = squeeze(normalize(token))
        if (t.length < 2) return false
        for (p in patterns(custom)) {
            if (p.contains(' ')) {
                if (t == p || t.contains(p)) return true
                continue
            }
            if (t == p) return true
            if (p.length >= 4 && t.contains(p)) return true
            if (t.length >= 5 && p.length >= 5) {
                val maxDist = if (t.length >= 8) 2 else 1
                if (levenshtein(t, p) <= maxDist) return true
            }
        }
        return false
    }

    /** Check a whole transcript phrase (for multi-word patterns + token scan). Returns matched words. */
    fun scanTranscript(text: String, custom: Collection<String> = emptyList()): List<String> {
        val norm = normalize(text)
        val hits = mutableListOf<String>()
        for (p in patterns(custom)) {
            if (p.contains(' ') && squeeze(norm).contains(p)) hits.add(p)
        }
        for (tok in norm.split(' ')) {
            if (tok.isNotEmpty() && isProfane(tok, custom)) hits.add(tok)
        }
        return hits.distinct()
    }

    /**
     * Estimate hit segments from transcript word order across the voiced part of the audio.
     * Best-effort: words are distributed proportionally to their character length.
     */
    fun estimateHits(pcm: ShortArray, transcript: String, custom: Collection<String>): List<Hit> {
        val words = normalize(transcript).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty() || pcm.isEmpty()) return emptyList()
        // voiced bounds (trim leading/trailing silence)
        var first = 0; var last = pcm.size - 1
        val thresh = 600
        while (first < pcm.size && abs(pcm[first].toInt()) < thresh) first++
        while (last > first && abs(pcm[last].toInt()) < thresh) last--
        if (first >= last) { first = 0; last = pcm.size - 1 }
        val totalChars = words.sumOf { it.length + 1 }.coerceAtLeast(1)
        val hits = mutableListOf<Hit>()
        var consumed = 0
        for (w in words) {
            val startFrac = consumed.toDouble() / totalChars
            consumed += w.length + 1
            val endFrac = consumed.toDouble() / totalChars
            if (isProfane(w, custom)) {
                val sSample = first + ((last - first) * startFrac).toInt()
                val eSample = first + ((last - first) * endFrac).toInt()
                hits.add(Hit(w,
                    sSample * 1000L / AudioFx.SAMPLE_RATE,
                    eSample * 1000L / AudioFx.SAMPLE_RATE))
            }
        }
        return hits
    }

    /** Replace hit segments with a 1kHz TV-style beep (with short fades). Padding widens each hit. */
    fun bleep(pcm: ShortArray, hits: List<Hit>, padBeforeMs: Long = 120, padAfterMs: Long = 180): ShortArray {
        val out = pcm.copyOf()
        val fade = AudioFx.SAMPLE_RATE / 200 // 5ms
        for (h in hits) {
            val s = (((h.startMs - padBeforeMs).coerceAtLeast(0)) * AudioFx.SAMPLE_RATE / 1000).toInt()
            val e = (((h.endMs + padAfterMs) * AudioFx.SAMPLE_RATE / 1000).toInt()).coerceAtMost(out.size)
            for (i in s until e) {
                val t = i.toDouble() / AudioFx.SAMPLE_RATE
                var amp = 11000.0
                if (i - s < fade) amp *= (i - s).toDouble() / fade
                if (e - i < fade) amp *= (e - i).toDouble() / fade
                out[i] = (sin(2 * PI * 1000.0 * t) * amp).toInt().coerceIn(-32768, 32767).toShort()
            }
        }
        return out
    }

    /** Pure beep chunk for live push-to-bleep / delayed live bleep. */
    fun beepChunk(samples: Int, phaseStart: Long): ShortArray {
        val out = ShortArray(samples)
        for (i in 0 until samples) {
            val t = (phaseStart + i).toDouble() / AudioFx.SAMPLE_RATE
            out[i] = (sin(2 * PI * 1000.0 * t) * 9000).toInt().toShort()
        }
        return out
    }
}
