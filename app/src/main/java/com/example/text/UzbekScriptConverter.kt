package com.example.text

/**
 * Converts Uzbek text accurately between Latin and Cyrillic scripts.
 *
 * Handles standard Uzbek digraphs (O', G', Sh, Ch, Ng), multiple apostrophe
 * variants (', ‘, ’, ʻ, ʼ, `), word-initial / post-vowel E vs Э rules,
 * Russian loanword letters (Ц, Ё, Ю, Я, Ъ, Ь), and capitalization preservation.
 */
object UzbekScriptConverter {

    private val apostrophes = setOf('\'', '‘', '’', 'ʻ', 'ʼ', '`', '′')

    private val cyrillicToLatinMap: Map<Char, String> = mapOf(
        'А' to "A", 'а' to "a",
        'Б' to "B", 'б' to "b",
        'В' to "V", 'в' to "v",
        'Г' to "G", 'г' to "g",
        'Д' to "D", 'д' to "d",
        'Ё' to "Yo", 'ё' to "yo",
        'Ж' to "J", 'ж' to "j",
        'З' to "Z", 'з' to "z",
        'И' to "I", 'и' to "i",
        'Й' to "Y", 'й' to "y",
        'К' to "K", 'к' to "k",
        'Л' to "L", 'л' to "l",
        'М' to "M", 'м' to "m",
        'Н' to "N", 'н' to "n",
        'О' to "O", 'о' to "o",
        'П' to "P", 'п' to "p",
        'Р' to "R", 'р' to "r",
        'С' to "S", 'с' to "s",
        'Т' to "T", 'т' to "t",
        'У' to "U", 'у' to "u",
        'Ф' to "F", 'ф' to "f",
        'Х' to "X", 'х' to "x",
        'Ч' to "Ch", 'ч' to "ch",
        'Ш' to "Sh", 'ш' to "sh",
        'Ъ' to "'", 'ъ' to "'",
        'Ь' to "", 'ь' to "",
        'Э' to "E", 'э' to "e",
        'Ю' to "Yu", 'ю' to "yu",
        'Я' to "Ya", 'я' to "ya",
        'Ў' to "O'", 'ў' to "o'",
        'Қ' to "Q", 'қ' to "q",
        'Ғ' to "G'", 'ғ' to "g'",
        'Ҳ' to "H", 'ҳ' to "h",
    )

    private val latinSingleToCyrillicMap: Map<Char, Char> = mapOf(
        'A' to 'А', 'a' to 'а',
        'B' to 'Б', 'b' to 'б',
        'D' to 'Д', 'd' to 'д',
        'F' to 'Ф', 'f' to 'ф',
        'G' to 'Г', 'g' to 'г',
        'H' to 'Ҳ', 'h' to 'ҳ',
        'I' to 'И', 'i' to 'и',
        'J' to 'Ж', 'j' to 'ж',
        'K' to 'К', 'k' to 'к',
        'L' to 'Л', 'l' to 'л',
        'M' to 'М', 'm' to 'м',
        'N' to 'Н', 'n' to 'н',
        'O' to 'О', 'o' to 'о',
        'P' to 'П', 'p' to 'п',
        'Q' to 'Қ', 'q' to 'қ',
        'R' to 'Р', 'r' to 'р',
        'S' to 'С', 's' to 'с',
        'T' to 'Т', 't' to 'т',
        'U' to 'У', 'u' to 'у',
        'V' to 'В', 'v' to 'в',
        'X' to 'Х', 'x' to 'х',
        'Y' to 'Й', 'y' to 'й',
        'Z' to 'З', 'z' to 'з',
    )

    private val vowels = setOf(
        'a', 'e', 'i', 'o', 'u',
        'A', 'E', 'I', 'O', 'U',
        'а', 'е', 'ё', 'и', 'о', 'у', 'э', 'ю', 'я',
        'А', 'Е', 'Ё', 'И', 'О', 'У', 'Э', 'Ю', 'Я',
    )

    private fun isWordUpper(text: String, index: Int): Boolean {
        val next = text.getOrNull(index + 1)
        val prev = text.getOrNull(index - 1)
        return (next != null && next.isLetter() && next.isUpperCase()) ||
            (prev != null && prev.isLetter() && prev.isUpperCase())
    }

    /**
     * Converts Uzbek Cyrillic text to Uzbek Latin script.
     */
    fun cyrillicToLatin(input: String): String {
        if (input.isEmpty()) return input
        val out = StringBuilder(input.length + 8)
        for (i in input.indices) {
            val ch = input[i]
            val prev = input.getOrNull(i - 1)
            val next = input.getOrNull(i + 1)
            val allCapsNeighbor = (next != null && next.isLetter() && next.isUpperCase()) ||
                (prev != null && prev.isLetter() && prev.isUpperCase() && next?.isUpperCase() == true)

            when (ch) {
                'Е' -> {
                    val isWordStartOrPostVowel = prev == null || !prev.isLetter() || prev in vowels || prev == 'ъ' || prev == 'Ъ' || prev == 'ь' || prev == 'Ь'
                    if (isWordStartOrPostVowel) {
                        out.append(if (allCapsNeighbor) "YE" else "Ye")
                    } else {
                        out.append('E')
                    }
                }
                'е' -> {
                    val isWordStartOrPostVowel = prev == null || !prev.isLetter() || prev in vowels || prev == 'ъ' || prev == 'Ъ' || prev == 'ь' || prev == 'Ь'
                    out.append(if (isWordStartOrPostVowel) "ye" else "e")
                }
                'Ц' -> {
                    val isPostVowel = prev != null && prev in vowels
                    out.append(if (isPostVowel) { if (allCapsNeighbor) "TS" else "Ts" } else "S")
                }
                'ц' -> {
                    val isPostVowel = prev != null && prev in vowels
                    out.append(if (isPostVowel) "ts" else "s")
                }
                'Ч' -> out.append(if (allCapsNeighbor) "CH" else "Ch")
                'Ш' -> out.append(if (allCapsNeighbor) "SH" else "Sh")
                'Ё' -> out.append(if (allCapsNeighbor) "YO" else "Yo")
                'Ю' -> out.append(if (allCapsNeighbor) "YU" else "Yu")
                'Я' -> out.append(if (allCapsNeighbor) "YA" else "Ya")
                'С' -> {
                    // Prevent ambiguity when 'с' is followed by 'ҳ' (rare)
                    out.append('S')
                }
                else -> out.append(cyrillicToLatinMap[ch] ?: ch)
            }
        }
        return out.toString()
    }

    /**
     * Converts Uzbek Latin text to Uzbek Cyrillic script.
     */
    fun latinToCyrillic(input: String): String {
        if (input.isEmpty()) return input
        val out = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            val next = input.getOrNull(i + 1)
            val prev = if (out.isNotEmpty()) out[out.length - 1] else null
            val isStartOfWord = prev == null || !prev.isLetter()

            // Digraphs with apostrophes: o', g'
            if ((ch == 'o' || ch == 'O') && next != null && next in apostrophes) {
                out.append(if (ch == 'O') 'Ў' else 'ў')
                i += 2
                continue
            }
            if ((ch == 'g' || ch == 'G') && next != null && next in apostrophes) {
                out.append(if (ch == 'G') 'Ғ' else 'ғ')
                i += 2
                continue
            }

            // Consonant digraphs: sh, ch
            if ((ch == 's' || ch == 'S') && (next == 'h' || next == 'H')) {
                out.append(if (ch == 'S') 'Ш' else 'ш')
                i += 2
                continue
            }
            if ((ch == 'c' || ch == 'C') && (next == 'h' || next == 'H')) {
                out.append(if (ch == 'C') 'Ч' else 'ч')
                i += 2
                continue
            }

            // Vowel digraphs: yo, yu, ya, ye
            if ((ch == 'y' || ch == 'Y') && next != null) {
                when (next.lowercaseChar()) {
                    'o' -> {
                        val after = input.getOrNull(i + 2)
                        if (after == null || after !in apostrophes) {
                            out.append(if (ch == 'Y') 'Ё' else 'ё')
                            i += 2
                            continue
                        }
                    }
                    'u' -> {
                        out.append(if (ch == 'Y') 'Ю' else 'ю')
                        i += 2
                        continue
                    }
                    'a' -> {
                        out.append(if (ch == 'Y') 'Я' else 'я')
                        i += 2
                        continue
                    }
                    'e' -> {
                        out.append(if (ch == 'Y') 'Е' else 'е')
                        i += 2
                        continue
                    }
                }
            }

            // Word-initial or post-vowel 'ts' -> 'ц'
            if ((ch == 't' || ch == 'T') && (next == 's' || next == 'S') && prev != null && prev in vowels) {
                out.append(if (ch == 'T' && (next == 'S' || isWordUpper(input, i))) 'Ц' else 'ц')
                i += 2
                continue
            }

            // Letter 'e' / 'E' -> 'э'/'Э' at start of word or after vowel, else 'е'/'Е'
            if (ch == 'e' || ch == 'E') {
                val useHardE = isStartOfWord || (prev != null && prev in vowels)
                out.append(
                    when {
                        useHardE && ch == 'E' -> 'Э'
                        useHardE -> 'э'
                        ch == 'E' -> 'Е'
                        else -> 'е'
                    }
                )
                i += 1
                continue
            }

            // Standalone apostrophe inside a word acts as hard sign 'ъ'
            if (ch in apostrophes && prev != null && prev.isLetter() && next != null && next.isLetter()) {
                out.append('ъ')
                i += 1
                continue
            }

            out.append(latinSingleToCyrillicMap[ch] ?: ch)
            i += 1
        }
        return out.toString()
    }
}
