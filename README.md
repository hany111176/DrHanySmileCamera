# Dr Hany Smile Camera

Real-time dental restoration preview for Android. It tracks the face and lips, measures the teeth
that are actually visible, and reconstructs missing, broken and irregular front teeth in the live
camera preview.

Version 0.3.1.

## What the app is for

The primary job is **replacing a missing or extracted front tooth** in the live preview: the gap is
measured against the neighbouring teeth, a tooth is drawn at the right position, width, height and
colour, and it follows the mouth while the person talks, smiles and turns their head. Real-time
teeth whitening is the second feature, on the same pipeline.

## What it does

- Face and lip tracking with MediaPipe Face Landmarker (478 landmarks, 52 blendshapes).
- Mouth region segmentation that separates teeth from gums and the oral cavity.
- Tooth-by-tooth measurement, then missing-slot and broken-edge detection.
- A reconstruction engine that draws anatomically shaped enamel, coloured from the user's own
  neighbouring teeth, with a cervical-to-incisal gradient, contact shadows, a specular highlight
  placed by the estimated light direction and a soft shadow under the upper lip.
- Seven modes: Natural Restoration, Hollywood Smile, Veneers, Crowns, Missing Teeth, Broken Teeth,
  Whitening.
- Real-time whitening: per-pixel, inside a feathered tooth mask, with the yellow component reduced
  and the enamel texture, shadows and highlights kept. Intensity 0/25/50/75/100%; 0% leaves the
  frame untouched. Gums, lips, tongue and skin are excluded by a red-dominance test, not by a
  colour picker.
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

## Install

1. Download `DrHanySmileCamera-0.3.1-debug.apk` from the Releases page.
2. On the phone, open the file and allow "install unknown apps" for the browser when Android asks.
3. Open the app and grant the camera permission.
4. Stand in even light, look at the camera and smile; the effect follows the mouth.

Every build is signed with one stable key that lives only in the repository's Actions secrets, so a
new build installs straight over the previous one. Version 0.3.0 and earlier were signed with a
throwaway debug key, so those need a single uninstall before installing 0.3.1.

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
