package com.example.data

/**
 * Offline Unicode Romanizer supporting all SimpMusic v2.9 scripts:
 * Bengali, Gujarati, Tamil, Telugu, Kannada, Malayalam, Greek, Georgian,
 * plus Japanese (Hiragana/Katakana), Korean (Hangul), and Cyrillic.
 */
object LyricsRomanizer {

    fun needsRomanization(text: String): Boolean {
        if (text.isBlank()) return false
        for (ch in text) {
            val code = ch.code
            if (
                code in 0x0980..0x09FF || // Bengali
                code in 0x0A80..0x0AFF || // Gujarati
                code in 0x0B80..0x0BFF || // Tamil
                code in 0x0C00..0x0C7F || // Telugu
                code in 0x0C80..0x0CFF || // Kannada
                code in 0x0D00..0x0D7F || // Malayalam
                code in 0x0370..0x03FF || // Greek
                code in 0x10A0..0x10FF || // Georgian
                code in 0x3040..0x30FF || // Japanese Hiragana & Katakana
                code in 0xAC00..0xD7A3 || // Korean Hangul Syllables
                code in 0x0400..0x04FF    // Cyrillic
            ) {
                return true
            }
        }
        return false
    }

    fun romanize(text: String): String {
        if (!needsRomanization(text)) return text
        val out = StringBuilder(text.length * 2)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val code = ch.code
            when {
                // Korean Hangul syllable decomposition (Revised Romanization)
                code in 0xAC00..0xD7A3 -> {
                    val sIndex = code - 0xAC00
                    val lead = sIndex / 588
                    val vowel = (sIndex % 588) / 28
                    val tail = sIndex % 28
                    out.append(HANGUL_LEAD[lead])
                    out.append(HANGUL_VOWEL[vowel])
                    out.append(HANGUL_TAIL[tail])
                    i++
                }
                // Japanese Hiragana / Katakana (including small yoon digrams like きゃ / キャ)
                code in 0x3040..0x30FF -> {
                    val norm = if (code in 0x30A1..0x30F6) (code - 0x60).toChar() else ch
                    val next = text.getOrNull(i + 1)?.let { nc ->
                        if (nc.code in 0x30A1..0x30F6) (nc.code - 0x60).toChar() else nc
                    }
                    if (norm == 'っ') {
                        // Geminate consonant (sokuon)
                        val nextRom = next?.let { KANA_MAP[it] }
                        if (!nextRom.isNullOrEmpty() && nextRom[0].isLetter()) {
                            out.append(nextRom[0])
                        }
                        i++
                    } else if (next != null && (next == 'ゃ' || next == 'ゅ' || next == 'ょ')) {
                        val combo = KANA_YOON["$norm$next"]
                        if (combo != null) {
                            out.append(combo)
                            i += 2
                        } else {
                            out.append(KANA_MAP[norm] ?: ch)
                            i++
                        }
                    } else if (ch == 'ー') {
                        val lastVowel = out.lastOrNull()
                        if (lastVowel != null && lastVowel in "aeiou") out.append(lastVowel)
                        i++
                    } else {
                        out.append(KANA_MAP[norm] ?: ch)
                        i++
                    }
                }
                // Indic abugidas (Bengali, Gujarati, Tamil, Telugu, Kannada, Malayalam)
                code in 0x0980..0x09FF -> {
                    i += appendIndicCluster(text, i, BENGALI_CONSONANTS, BENGALI_VOWELS, BENGALI_MATRAS, '\u09CD', out)
                }
                code in 0x0A80..0x0AFF -> {
                    i += appendIndicCluster(text, i, GUJARATI_CONSONANTS, GUJARATI_VOWELS, GUJARATI_MATRAS, '\u0ACD', out)
                }
                code in 0x0B80..0x0BFF -> {
                    i += appendIndicCluster(text, i, TAMIL_CONSONANTS, TAMIL_VOWELS, TAMIL_MATRAS, '\u0BCD', out)
                }
                code in 0x0C00..0x0C7F -> {
                    i += appendIndicCluster(text, i, TELUGU_CONSONANTS, TELUGU_VOWELS, TELUGU_MATRAS, '\u0C4D', out)
                }
                code in 0x0C80..0x0CFF -> {
                    i += appendIndicCluster(text, i, KANNADA_CONSONANTS, KANNADA_VOWELS, KANNADA_MATRAS, '\u0CCD', out)
                }
                code in 0x0D00..0x0D7F -> {
                    i += appendIndicCluster(text, i, MALAYALAM_CONSONANTS, MALAYALAM_VOWELS, MALAYALAM_MATRAS, '\u0D4D', out)
                }
                // Greek
                code in 0x0370..0x03FF -> {
                    out.append(GREEK_MAP[ch] ?: ch)
                    i++
                }
                // Georgian (Mkhedruli & Mtavruli)
                code in 0x10A0..0x10FF -> {
                    out.append(GEORGIAN_MAP[ch] ?: ch)
                    i++
                }
                // Cyrillic
                code in 0x0400..0x04FF -> {
                    out.append(CYRILLIC_MAP[ch] ?: ch)
                    i++
                }
                else -> {
                    out.append(ch)
                    i++
                }
            }
        }
        return out.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun appendIndicCluster(
        text: String,
        index: Int,
        consonants: Map<Char, String>,
        vowels: Map<Char, String>,
        matras: Map<Char, String>,
        virama: Char,
        out: StringBuilder
    ): Int {
        val ch = text[index]
        val consonant = consonants[ch]
        if (consonant != null) {
            val next = text.getOrNull(index + 1)
            return when {
                next == virama -> {
                    out.append(consonant)
                    2
                }
                next != null && matras.containsKey(next) -> {
                    out.append(consonant).append(matras[next])
                    2
                }
                else -> {
                    out.append(consonant).append('a')
                    1
                }
            }
        }
        val independent = vowels[ch] ?: matras[ch]
        if (independent != null) {
            out.append(independent)
            return 1
        }
        if (ch == virama) return 1
        out.append(ch)
        return 1
    }

    // --- Korean Hangul Revised Romanization tables ---
    private val HANGUL_LEAD = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h"
    )
    private val HANGUL_VOWEL = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"
    )
    private val HANGUL_TAIL = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l", "l", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t"
    )

    // --- Japanese Kana tables ---
    private val KANA_MAP = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'を' to "o", 'ん' to "n",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo"
    )
    private val KANA_YOON = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo"
    )

    // --- 1. Bengali (0980..09FF) ---
    private val BENGALI_VOWELS = mapOf(
        'অ' to "o", 'আ' to "a", 'ই' to "i", 'ঈ' to "i", 'উ' to "u", 'ঊ' to "u",
        'ঋ' to "ri", 'এ' to "e", 'ঐ' to "oi", 'ও' to "o", 'ঔ' to "ou",
        'ং' to "ng", 'ঃ' to "h", 'ঁ' to "n"
    )
    private val BENGALI_MATRAS = mapOf(
        'া' to "a", 'ি' to "i", 'ী' to "i", 'ু' to "u", 'ূ' to "u",
        'ৃ' to "ri", 'ে' to "e", 'ৈ' to "oi", 'ো' to "o", 'ৌ' to "ou"
    )
    private val BENGALI_CONSONANTS = mapOf(
        'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "ng",
        'চ' to "ch", 'ছ' to "chh", 'জ' to "j", 'ঝ' to "jh", 'ঞ' to "n",
        'ট' to "t", 'ঠ' to "th", 'ড' to "d", 'ঢ' to "dh", 'ণ' to "n",
        'ত' to "t", 'থ' to "th", 'দ' to "d", 'ধ' to "dh", 'ন' to "n",
        'প' to "p", 'ফ' to "ph", 'ব' to "b", 'ভ' to "bh", 'ম' to "m",
        'য' to "j", 'র' to "r", 'ল' to "l", 'শ' to "sh", 'ষ' to "sh",
        'স' to "s", 'হ' to "h", '\u09DC' to "r", '\u09DD' to "rh", '\u09DF' to "y", 'ৎ' to "t"
    )

    // --- 2. Gujarati (0A80..0AFF) ---
    private val GUJARATI_VOWELS = mapOf(
        'અ' to "a", 'આ' to "aa", 'ઇ' to "i", 'ઈ' to "ee", 'ઉ' to "u", 'ઊ' to "oo",
        'ઋ' to "ri", 'એ' to "e", 'ઐ' to "ai", 'ઓ' to "o", 'ઔ' to "au",
        'ં' to "n", 'ઃ' to "h", 'ઁ' to "n"
    )
    private val GUJARATI_MATRAS = mapOf(
        'ા' to "a", 'િ' to "i", 'ી' to "ee", 'ુ' to "u", 'ૂ' to "oo",
        'ૃ' to "ri", 'ે' to "e", 'ૈ' to "ai", 'ો' to "o", 'ૌ' to "au"
    )
    private val GUJARATI_CONSONANTS = mapOf(
        'ક' to "k", 'ખ' to "kh", 'ગ' to "g", 'ઘ' to "gh", 'ઙ' to "ng",
        'ચ' to "ch", 'છ' to "chh", 'જ' to "j", 'ઝ' to "jh", 'ઞ' to "ny",
        'ટ' to "t", 'ઠ' to "th", 'ડ' to "d", 'ઢ' to "dh", 'ણ' to "n",
        'ત' to "t", 'થ' to "th", 'દ' to "d", 'ધ' to "dh", 'ન' to "n",
        'પ' to "p", 'ફ' to "f", 'બ' to "b", 'ભ' to "bh", 'મ' to "m",
        'ય' to "y", 'ર' to "r", 'લ' to "l", 'ળ' to "l", 'વ' to "v",
        'શ' to "sh", 'ષ' to "sh", 'સ' to "s", 'હ' to "h"
    )

    // --- 3. Tamil (0B80..0BFF) ---
    private val TAMIL_VOWELS = mapOf(
        'அ' to "a", 'ஆ' to "aa", 'இ' to "i", 'ஈ' to "ee", 'உ' to "u", 'ஊ' to "oo",
        'எ' to "e", 'ஏ' to "ae", 'ஐ' to "ai", 'ஒ' to "o", 'ஓ' to "oo", 'ஔ' to "au",
        'ஃ' to "h"
    )
    private val TAMIL_MATRAS = mapOf(
        'ா' to "aa", 'ி' to "i", 'ீ' to "ee", 'ு' to "u", 'ூ' to "oo",
        'ெ' to "e", 'ே' to "ae", 'ை' to "ai", 'ொ' to "o", 'ோ' to "oo", 'ௌ' to "au"
    )
    private val TAMIL_CONSONANTS = mapOf(
        'க' to "k", 'ங' to "ng", 'ச' to "ch", 'ஞ' to "nj", 'ட' to "t", 'ண' to "n",
        'த' to "th", 'ந' to "n", 'ன' to "n", 'ப' to "p", 'ம' to "m", 'ய' to "y",
        'ர' to "r", 'ற' to "r", 'ல' to "l", 'ள' to "l", 'ழ' to "zh", 'வ' to "v",
        'ஜ' to "j", 'ஷ' to "sh", 'ஸ' to "s", 'ஹ' to "h"
    )

    // --- 4. Telugu (0C00..0C7F) ---
    private val TELUGU_VOWELS = mapOf(
        'అ' to "a", 'ఆ' to "aa", 'ఇ' to "i", 'ఈ' to "ee", 'ఉ' to "u", 'ఊ' to "oo",
        'ఋ' to "ru", 'ఎ' to "e", 'ఏ' to "ae", 'ఐ' to "ai", 'ఒ' to "o", 'ఓ' to "oo", 'ఔ' to "au",
        'ం' to "m", 'ః' to "h"
    )
    private val TELUGU_MATRAS = mapOf(
        'ా' to "aa", 'ి' to "i", 'ీ' to "ee", 'ు' to "u", 'ూ' to "oo",
        'ృ' to "ru", 'ె' to "e", 'ే' to "ae", 'ై' to "ai", 'ొ' to "o", 'ో' to "oo", 'ౌ' to "au"
    )
    private val TELUGU_CONSONANTS = mapOf(
        'క' to "k", 'ఖ' to "kh", 'గ' to "g", 'ఘ' to "gh", 'ఙ' to "ng",
        'చ' to "ch", 'ఛ' to "chh", 'జ' to "j", 'ఝ' to "jh", 'ఞ' to "ny",
        'ట' to "t", 'ఠ' to "th", 'డ' to "d", 'ఢ' to "dh", 'ణ' to "n",
        'త' to "t", 'థ' to "th", 'ద' to "d", 'ధ' to "dh", 'న' to "n",
        'ప' to "p", 'ఫ' to "ph", 'బ' to "b", 'భ' to "bh", 'మ' to "m",
        'య' to "y", 'ర' to "r", 'ల' to "l", 'ళ' to "l", 'వ' to "v",
        'శ' to "sh", 'ష' to "sh", 'స' to "s", 'హ' to "h"
    )

    // --- 5. Kannada (0C80..0CFF) ---
    private val KANNADA_VOWELS = mapOf(
        'ಅ' to "a", 'ಆ' to "aa", 'ಇ' to "i", 'ಈ' to "ee", 'ಉ' to "u", 'ಊ' to "oo",
        'ಋ' to "ru", 'ಎ' to "e", 'ಏ' to "ae", 'ಐ' to "ai", 'ಒ' to "o", 'ಓ' to "oo", 'ಔ' to "au",
        'ಂ' to "m", 'ಃ' to "h"
    )
    private val KANNADA_MATRAS = mapOf(
        'ಾ' to "aa", 'ಿ' to "i", 'ೀ' to "ee", 'ು' to "u", 'ೂ' to "oo",
        'ೃ' to "ru", 'ೆ' to "e", 'ೇ' to "ae", 'ೈ' to "ai", 'ೊ' to "o", 'ೋ' to "oo", 'ೌ' to "au"
    )
    private val KANNADA_CONSONANTS = mapOf(
        'ಕ' to "k", 'ಖ' to "kh", 'ಗ' to "g", 'ಘ' to "gh", 'ಙ' to "ng",
        'ಚ' to "ch", 'ಛ' to "chh", 'ಜ' to "j", 'ಝ' to "jh", 'ಞ' to "ny",
        'ಟ' to "t", 'ಠ' to "th", 'ಡ' to "d", 'ಢ' to "dh", 'ಣ' to "n",
        'ತ' to "t", 'ಥ' to "th", 'ದ' to "d", 'ಧ' to "dh", 'ನ' to "n",
        'ಪ' to "p", 'ಫ' to "ph", 'ಬ' to "b", 'ಭ' to "bh", 'ಮ' to "m",
        'ಯ' to "y", 'ರ' to "r", 'ಲ' to "l", 'ಳ' to "l", 'ವ' to "v",
        'ಶ' to "sh", 'ಷ' to "sh", 'ಸ' to "s", 'ಹ' to "h"
    )

    // --- 6. Malayalam (0D00..0D7F) ---
    private val MALAYALAM_VOWELS = mapOf(
        'അ' to "a", 'ആ' to "aa", 'ഇ' to "i", 'ഈ' to "ee", 'ഉ' to "u", 'ഊ' to "oo",
        'ഋ' to "ru", 'എ' to "e", 'ഏ' to "ae", 'ഐ' to "ai", 'ഒ' to "o", 'ഓ' to "oo", 'ഔ' to "au",
        'ം' to "m", 'ഃ' to "h"
    )
    private val MALAYALAM_MATRAS = mapOf(
        'ാ' to "aa", 'ി' to "i", 'ീ' to "ee", 'ു' to "u", 'ൂ' to "oo",
        'ൃ' to "ru", 'െ' to "e", 'േ' to "ae", 'ൈ' to "ai", 'ൊ' to "o", 'ോ' to "oo", 'ൗ' to "au"
    )
    private val MALAYALAM_CONSONANTS = mapOf(
        'ക' to "k", 'ഖ' to "kh", 'ഗ' to "g", 'ഘ' to "gh", 'ങ' to "ng",
        'ച' to "ch", 'ഛ' to "chh", 'ജ' to "j", 'ഝ' to "jh", 'ഞ' to "nj",
        'ട' to "t", 'ഠ' to "th", 'ഡ' to "d", 'ഢ' to "dh", 'ണ' to "n",
        'ത' to "th", 'ഥ' to "th", 'ദ' to "d", 'ധ' to "dh", 'ന' to "n",
        'പ' to "p", 'ഫ' to "ph", 'ബ' to "b", 'ഭ' to "bh", 'മ' to "m",
        'യ' to "y", 'ര' to "r", 'റ' to "r", 'ല' to "l", 'ള' to "l", 'ഴ' to "zh", 'വ' to "v",
        'ശ' to "sh", 'ഷ' to "sh", 'സ' to "s", 'ഹ' to "h"
    )

    // --- 7. Greek (0370..03FF) ---
    private val GREEK_MAP = mapOf(
        'Α' to "A", 'Ά' to "A", 'Β' to "V", 'Γ' to "G", 'Δ' to "D", 'Ε' to "E", 'Έ' to "E",
        'Ζ' to "Z", 'Η' to "I", 'Ή' to "I", 'Θ' to "Th", 'Ι' to "I", 'Ί' to "I", 'Κ' to "K",
        'Λ' to "L", 'Μ' to "M", 'Ν' to "N", 'Ξ' to "X", 'Ο' to "O", 'Ό' to "O", 'Π' to "P",
        'Ρ' to "R", 'Σ' to "S", 'Τ' to "T", 'Υ' to "Y", 'Ύ' to "Y", 'Φ' to "F", 'Χ' to "Ch",
        'Ψ' to "Ps", 'Ω' to "O", 'Ώ' to "O",
        'α' to "a", 'ά' to "a", 'β' to "v", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'έ' to "e",
        'ζ' to "z", 'η' to "i", 'ή' to "i", 'θ' to "th", 'ι' to "i", 'ί' to "i", 'ϊ' to "i",
        'κ' to "k", 'λ' to "l", 'μ' to "m", 'ν' to "n", 'ξ' to "x", 'ο' to "o", 'ό' to "o",
        'π' to "p", 'ρ' to "r", 'σ' to "s", 'ς' to "s", 'τ' to "t", 'υ' to "y", 'ύ' to "y",
        'φ' to "f", 'χ' to "ch", 'ψ' to "ps", 'ω' to "o", 'ώ' to "o"
    )

    // --- 8. Georgian (Mkhedruli 10D0..10FA) ---
    private val GEORGIAN_MAP = mapOf(
        'ა' to "a", 'ბ' to "b", 'გ' to "g", 'დ' to "d", 'ე' to "e", 'ვ' to "v", 'ზ' to "z",
        'თ' to "t", 'ი' to "i", 'კ' to "k", 'ლ' to "l", 'მ' to "m", 'ნ' to "n", 'ო' to "o",
        'პ' to "p", 'ჟ' to "zh", 'რ' to "r", 'ს' to "s", 'ტ' to "t", 'უ' to "u", 'ფ' to "p",
        'ქ' to "k", 'ღ' to "gh", 'ყ' to "q", 'შ' to "sh", 'ჩ' to "ch", 'ც' to "ts", 'ძ' to "dz",
        'წ' to "ts", 'ჭ' to "ch", 'ხ' to "kh", 'ჯ' to "j", 'ჰ' to "h"
    )

    // --- 9. Cyrillic ---
    private val CYRILLIC_MAP = mapOf(
        'А' to "A", 'Б' to "B", 'В' to "V", 'Г' to "G", 'Д' to "D", 'Е' to "E", 'Ё' to "Yo",
        'Ж' to "Zh", 'З' to "Z", 'И' to "I", 'Й' to "Y", 'К' to "K", 'Л' to "L", 'М' to "M",
        'Н' to "N", 'О' to "O", 'П' to "P", 'Р' to "R", 'С' to "S", 'Т' to "T", 'У' to "U",
        'Ф' to "F", 'Х' to "Kh", 'Ц' to "Ts", 'Ч' to "Ch", 'Ш' to "Sh", 'Щ' to "Shch",
        'Ъ' to "", 'Ы' to "Y", 'Ь' to "", 'Э' to "E", 'Ю' to "Yu", 'Я' to "Ya",
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo",
        'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m",
        'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch",
        'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya"
    )
}
