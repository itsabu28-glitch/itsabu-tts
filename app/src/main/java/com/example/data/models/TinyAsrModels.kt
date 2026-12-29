package com.example.data.models

/**
 * Verified model entries from https://huggingface.co/TelegramMessenger/TinyASR/tree/main/models
 * Every download uses the exact HuggingFace `resolve/main/models/<FILE_NAME>?download=true` URL.
 *
 * Each `.tzf.gz` file is gzip-compressed and extracted to `<name>.tzf` in app-private storage
 * after download, after which the `.gz` file is deleted.
 *
 * For English, there is no English-only pack in the repository. We selected `en-ru-uk.tzf.gz`
 * (English + Russian + Ukrainian, 33.4 MB) because it best serves Central Asian / multilingual
 * users. `en-es-it-pt.tzf.gz` (32.2 MB) is also listed separately.
 */
data class LanguageModelInfo(
    val code: String,
    val displayName: String,
    val nativeName: String,
    val scriptLabel: String,
    val bundleGroup: String,
    val fileName: String,
    val expectedSizeBytes: Long,
    val note: String = "",
    val sha256: String = "",
    val isPopular: Boolean = false,
    val isUzbek: Boolean = false,
) {
    /** Exact HTTPS download URL following HuggingFace's resolve/download pattern. */
    val downloadUrl: String
        get() = "$BASE_MODEL_URL$fileName?download=true"

    /** Extracted on-device model file name (without `.gz`). */
    val extractedFileName: String
        get() = fileName.removeSuffix(".gz")

    companion object {
        const val BASE_MODEL_URL =
            "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/"
        const val SILERO_VAD_FILE = "silero_vad.onnx.gz"
        const val SILERO_VAD_SIZE_BYTES = 2_300_000L
    }
}

object TinyAsrCatalog {
    private const val MB = 1_048_576.0

    /**
     * Real, verified `.tzf.gz` files present in `TelegramMessenger/TinyASR/models/`.
     * No guessed filenames and no fake split Uzbek URLs.
     */
    val allModels: List<LanguageModelInfo> = listOf(
        LanguageModelInfo(
            code = "uz",
            displayName = "O'zbekcha (Lotin, Aralash, Kirill)",
            nativeName = "O'zbekcha (Lotin, Aralash, Kirill)",
            scriptLabel = "Lotin / Kirill",
            bundleGroup = "Uzbek",
            fileName = "uz.tzf.gz",
            expectedSizeBytes = (34.2 * MB).toLong(),
            note = "Bitta model uchala yozuvni (Lotin, Aralash, Kirill) qamrab oladi.",
            isPopular = true,
            isUzbek = true,
        ),
        LanguageModelInfo(
            code = "en-ru-uk",
            displayName = "Ingliz tili (ko'p tilli)",
            nativeName = "Ingliz tili (ko'p tilli)",
            scriptLabel = "EN · RU · UK",
            bundleGroup = "Multilingual",
            fileName = "en-ru-uk.tzf.gz",
            expectedSizeBytes = (33.4 * MB).toLong(),
            note = "Ingliz, rus va ukrain tillarini bitta modelda qamrab oladi.",
            isPopular = true,
        ),
        LanguageModelInfo(
            code = "en-es-it-pt",
            displayName = "Ingliz, ispan, italyan, portugal",
            nativeName = "EN · ES · IT · PT",
            scriptLabel = "Multilingual",
            bundleGroup = "Multilingual",
            fileName = "en-es-it-pt.tzf.gz",
            expectedSizeBytes = (32.2 * MB).toLong(),
            note = "Ingliz, ispan, italyan va portugal tillari uchun umumiy model.",
            isPopular = true,
        ),
        LanguageModelInfo(
            code = "ar",
            displayName = "Arab tili",
            nativeName = "العربية",
            scriptLabel = "Arabic",
            bundleGroup = "Middle East",
            fileName = "ar.tzf.gz",
            expectedSizeBytes = (36.0 * MB).toLong(),
            note = "TelegramMessenger/TinyASR models/ar.tzf.gz",
            isPopular = true,
        ),
        LanguageModelInfo(
            code = "fa",
            displayName = "Fors tili",
            nativeName = "فارسی",
            scriptLabel = "Arabic",
            bundleGroup = "Middle East",
            fileName = "fa.tzf.gz",
            expectedSizeBytes = (34.0 * MB).toLong(),
            note = "TelegramMessenger/TinyASR models/fa.tzf.gz",
        ),
        LanguageModelInfo(
            code = "he",
            displayName = "Ibroniy tili",
            nativeName = "עברית",
            scriptLabel = "Hebrew",
            bundleGroup = "Middle East",
            fileName = "he.tzf.gz",
            expectedSizeBytes = (33.0 * MB).toLong(),
            note = "TelegramMessenger/TinyASR models/he.tzf.gz",
        ),
        LanguageModelInfo(
            code = "be",
            displayName = "Belarus tili",
            nativeName = "Беларуская",
            scriptLabel = "Cyrillic",
            bundleGroup = "Slavic",
            fileName = "be.tzf.gz",
            expectedSizeBytes = (33.0 * MB).toLong(),
            note = "TelegramMessenger/TinyASR models/be.tzf.gz",
        ),
        LanguageModelInfo(
            code = "bg-sr-hr-bs-sl-mk",
            displayName = "Janubiy slavyan (BG/SR/HR/BS/SL/MK)",
            nativeName = "BG · SR · HR · BS · SL · MK",
            scriptLabel = "Multilingual",
            bundleGroup = "Slavic",
            fileName = "bg-sr-hr-bs-sl-mk.tzf.gz",
            expectedSizeBytes = (34.0 * MB).toLong(),
            note = "Bolgar, serb, xorvat, bosniya, sloven va makedon tillari.",
        ),
        LanguageModelInfo(
            code = "el",
            displayName = "Yunon tili",
            nativeName = "Ελληνικά",
            scriptLabel = "Greek",
            bundleGroup = "European",
            fileName = "el.tzf.gz",
            expectedSizeBytes = (33.0 * MB).toLong(),
            note = "TelegramMessenger/TinyASR models/el.tzf.gz",
        ),
        LanguageModelInfo(
            code = "bn",
            displayName = "Bengal tili",
            nativeName = "বাংলা",
            scriptLabel = "Bengali",
            bundleGroup = "South Asian",
            fileName = "bn.tzf.gz",
            expectedSizeBytes = (34.0 * MB).toLong(),
            note = "TelegramMessenger/TinyASR models/bn.tzf.gz",
        ),
        LanguageModelInfo(
            code = "am",
            displayName = "Amxar tili",
            nativeName = "አማርኛ",
            scriptLabel = "Ethiopic",
            bundleGroup = "African",
            fileName = "am.tzf.gz",
            expectedSizeBytes = (33.0 * MB).toLong(),
            note = "TelegramMessenger/TinyASR models/am.tzf.gz",
        ),
    )

    fun findByCode(code: String): LanguageModelInfo? {
        // Map legacy split Uzbek preference codes gracefully to the single real model.
        val normalized = when {
            code.startsWith("uz") -> "uz"
            code == "en" || code == "ru" || code == "uk" -> "en-ru-uk"
            else -> code
        }
        return allModels.find { it.code == normalized }
    }
}
