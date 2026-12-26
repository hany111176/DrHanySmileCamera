# Changelog

## 0.2.0

First functional release of Dr Hany Smile Camera.

- Added real-time face, lip and jaw tracking (MediaPipe Face Landmarker, GPU with CPU fallback).
- Added mouth-region tooth segmentation with a per-frame Otsu threshold.
- Added tooth-by-tooth measurement, missing-slot detection and broken-edge detection.
- Added the dental arch fit and per-slot geometry estimation.
- Added the enamel renderer: anatomical tooth outlines, gradients, contact shadows, highlight,
  incisal translucency and lip shadow.
- Added seven restoration modes and the intensity and customisation controls.
- Added the before/after split comparison and side-by-side saving.
- Added adaptive performance handling: the preview never blocks, detection cadence adapts.
- Added the pinned-checksum model fetch and the GitHub Actions APK build with unit tests.
- Added the documented interface for a trained dental model (not shipped).
