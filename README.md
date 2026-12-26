# Dr Hany Smile Camera

Real-time dental restoration preview for Android. It tracks the face and lips, measures the teeth
that are actually visible, and reconstructs missing, broken and irregular front teeth in the live
camera preview.

Version 0.2.0.

## What it does

- Face and lip tracking with MediaPipe Face Landmarker (478 landmarks, 52 blendshapes).
- Mouth region segmentation that separates teeth from gums and the oral cavity.
- Tooth-by-tooth measurement, then missing-slot and broken-edge detection.
- A reconstruction engine that draws anatomically shaped enamel, coloured from the user's own
  neighbouring teeth, with a cervical-to-incisal gradient, contact shadows, a specular highlight
  placed by the estimated light direction and a soft shadow under the upper lip.
- Seven modes: Natural Restoration, Hollywood Smile, Veneers, Crowns, Missing Teeth, Broken Teeth,
  Whitening.
- Before/after split comparison with a saved side-by-side image.

## What is real and what is not

Everything listed above runs on the device today. The pipeline is geometric and photometric: it
measures the mouth in the frame, so it does not invent teeth where it can see nothing.

A trained deep-learning dental segmentation/reconstruction model is **not** included. The interface
it must implement, including the exact expected input and output tensors, is
`app/src/main/java/com/drhany/smilecamera/models/DentalModelProvider.kt`, and the app reports that
model as unavailable rather than pretending it is running.

## Privacy

All frames are processed on the phone. Nothing is uploaded, no photo is stored unless the user taps
Capture, and saved photos go through the system gallery so the user can delete them.

## Build

```bash
# The face landmark model is not committed; fetch it first (the CI workflow does this automatically)
curl -fsSL https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task \
  -o app/src/main/assets/face_landmarker.task

./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/app-debug.apk`. CI builds it on every push to `main`
and uploads it as the `DrHanySmileCamera-0.2.0-debug-apk` artifact.

## Model licences

| Model | Version | Licence |
| --- | --- | --- |
| MediaPipe Face Landmarker | float16/1 | Apache License 2.0 (Google MediaPipe) |
