package com.example

import com.example.data.models.ModelErrorKind
import com.example.data.models.ModelInstallState
import com.example.data.models.ModelStateStore
import com.example.data.models.TinyAsrCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelManagerStateTest {

    @Test
    fun initialCatalog_usesVerifiedHuggingFaceModelsAndSingleUzbekEntry() {
        val store = ModelStateStore(TinyAsrCatalog.allModels)
        assertEquals(11, TinyAsrCatalog.allModels.size)

        // Exactly one Uzbek entry covering Latin, Mixed, and Cyrillic.
        assertEquals(1, TinyAsrCatalog.allModels.count { it.isUzbek })
        val uz = TinyAsrCatalog.findByCode("uz")
        assertTrue(uz != null)
        assertEquals(
            "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/uz.tzf.gz?download=true",
            uz?.downloadUrl,
        )
        assertEquals("uz.tzf", uz?.extractedFileName)

        // Legacy Uzbek codes map to the single real model.
        assertEquals("uz", TinyAsrCatalog.findByCode("uz-latn")?.code)
        assertEquals("uz", TinyAsrCatalog.findByCode("uz-mix")?.code)
        assertEquals("uz", TinyAsrCatalog.findByCode("uz-cyrl")?.code)

        // Verified multilingual English packs.
        val enRuUk = TinyAsrCatalog.findByCode("en-ru-uk")
        assertTrue(enRuUk != null)
        assertEquals(
            "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/en-ru-uk.tzf.gz?download=true",
            enRuUk?.downloadUrl,
        )
        assertEquals("en-ru-uk", TinyAsrCatalog.findByCode("en")?.code)
        assertTrue(TinyAsrCatalog.findByCode("en-es-it-pt") != null)

        assertFalse(store.hasAnyReadyModel())
        assertEquals(0L, store.totalUsedBytes())
    }

    @Test
    fun downloadingExtractingProgress_andReadyStorageAccounting() {
        val store = ModelStateStore(TinyAsrCatalog.allModels)

        store.setState("uz", ModelInstallState.Downloading(10_000_000L, 40_000_000L))
        val dl = store.getState("uz") as ModelInstallState.Downloading
        assertEquals(0.25f, dl.progress, 0.001f)
        assertFalse(store.isModelReady("uz"))

        store.setState("uz", ModelInstallState.Extracting)
        assertTrue(store.getState("uz") is ModelInstallState.Extracting)
        assertFalse(store.isModelReady("uz"))

        store.setState("uz", ModelInstallState.Ready(extractedSizeBytes = 52_000_000L))
        store.setState("en-ru-uk", ModelInstallState.Ready(extractedSizeBytes = 48_000_000L))
        assertTrue(store.isModelReady("uz"))
        assertTrue(store.isModelReady("uz-latn"))
        assertTrue(store.hasAnyReadyModel())
        assertEquals(2, store.readyCount())
        assertEquals(100_000_000L, store.totalUsedBytes())
    }

    @Test
    fun markReadyIfPresent_clearsRemovedDiskModelsAndTracksHttpErrorsWithUrl() {
        val store = ModelStateStore(TinyAsrCatalog.allModels)
        val url = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/en-ru-uk.tzf.gz?download=true"
        store.setState("uz", ModelInstallState.Ready(extractedSizeBytes = 50_000_000L))
        store.setState(
            "en-ru-uk",
            ModelInstallState.Error(
                kind = ModelErrorKind.HTTP,
                httpCode = 404,
                failedUrl = url,
            ),
        )

        store.markReadyIfPresent(mapOf("ar" to 55_000_000L))

        assertEquals(ModelInstallState.NotDownloaded, store.getState("uz"))
        assertTrue(store.isModelReady("ar"))
        val err = store.getState("en-ru-uk") as ModelInstallState.Error
        assertEquals(404, err.httpCode)
        assertEquals(url, err.failedUrl)
        assertEquals(55_000_000L, store.totalUsedBytes())
    }
}
