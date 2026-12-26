package com.drhany.smilecamera.models

import android.content.Context

/** Decides which tracker model the app runs with and whether a dental model is installed. */
class DentalModelManager(private val context: Context) {

    private val downloads = ModelDownloadManager(context)
    private val dentalModel: DentalModelProvider = UnavailableDentalModel

    val faceLandmarkerSpec = ModelVersionManager.FACE_LANDMARKER

    fun faceModelInstalled(): Boolean = downloads.isInstalled(faceLandmarkerSpec)

    fun faceModelFile() = downloads.modelFile(faceLandmarkerSpec)

    fun downloadFaceModel(): Result<java.io.File> = downloads.download(faceLandmarkerSpec)

    fun dentalModelProvider(): DentalModelProvider = dentalModel

    fun dentalModelAvailable(): Boolean = dentalModel.isAvailable
}
