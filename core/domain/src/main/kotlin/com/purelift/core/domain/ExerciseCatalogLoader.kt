package com.purelift.core.domain

import com.purelift.core.model.Exercise
import kotlinx.serialization.json.Json

object ExerciseCatalogLoader {

    private val json = Json { ignoreUnknownKeys = true }

    fun loadDefaultCatalog(fallbackStreamProvider: (() -> java.io.InputStream?)? = null): List<Exercise> {
        val stream = ExerciseCatalogLoader::class.java.classLoader
            ?.getResourceAsStream("exercises_catalog.json")
            ?: fallbackStreamProvider?.invoke()
            ?: error("Missing exercises_catalog.json resource in :core:domain and assets fallback")
        val content = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return json.decodeFromString(content)
    }
}
