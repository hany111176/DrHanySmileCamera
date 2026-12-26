package com.drhany.smilecamera.models

/** Pinned versions of every model the app uses, so a build is reproducible. */
object ModelVersionManager {

    data class ModelSpec(
        val name: String,
        val version: String,
        val url: String,
        val sha256: String,
        val bytes: Long,
        val license: String
    )

    /** MediaPipe Face Landmarker (Apache 2.0), the tracker the whole pipeline depends on. */
    val FACE_LANDMARKER = ModelSpec(
        name = "face_landmarker.task",
        version = "float16/1",
        url = "https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task",
        sha256 = "64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff",
        bytes = 3_758_596L,
        license = "Apache License 2.0 (Google MediaPipe)"
    )

    fun all(): List<ModelSpec> = listOf(FACE_LANDMARKER)
}
