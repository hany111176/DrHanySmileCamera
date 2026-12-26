# Changelog

## 0.4.1

- The drawn tooth holds still. A confirmed tooth is locked in the mouth's own coordinates and moves
  only with the lips; it is re-measured every 18 frames, or as soon as the mouth changes shape. A
  new measurement has to move the lock by more than a small threshold, and a tooth the detector
  misses for a frame or two is kept for two detections before it is dropped.
- The stabilizer is an explicit state machine: SEARCH until a tooth is confirmed, then LOCKED.
  A closed mouth or a lost face resets it to SEARCH and clears the lock.
- Measured on a 24-frame sequence built from a real photograph (sub-pixel movement, exposure drift
  and sensor noise): the drawn tooth moved 70.6 px per frame without stabilization and 0.5 px per
  frame with it.
- The enamel threshold is now capped by the frame's own mean luminance, so a dim frame (luma around
  96) no longer collapses the mask to a few hundred pixels and the teeth stay measured.
- A gap is measured against the neighbouring teeth: 45% of the median tooth width, or of the
  narrower tooth when only one tooth sits on each side of the hole.
- The diagnostic line on screen now shows `stab SEARCH/LOCKED <frames>`.

## 0.4.0

- The dental pipeline is now a set of independent modules: mouth region, enamel segmentation,
  tooth detection, gap estimation, broken-tooth estimation, arch geometry, and rendering. The
  Android class is only an adapter; the same pipeline runs in a JVM harness on real photographs.
- Tooth detection works from the enamel mask instead of raw brightness. Row coverage finds the
  arch bands (two of them when the mouth is open, one when it is closed, and a saddle splits a band
  that holds both arches), column coverage finds the teeth, contact lines split them, a run that is
  too wide for one tooth is split at its deepest dips, and an empty socket breaks the arch so no
  tooth can be measured across a hole.
- A missing tooth is reported only when three measurements agree: the space is wider than a third
  of a tooth, the enamel mask does not cover it, and it is darker than the enamel on both sides.
  A diastema and a healthy low-contrast tooth are no longer filled.
- Broken edges are found against an arch fitted to the healthy teeth, with one outlier rejection
  pass, instead of against the immediate neighbours.
- The reconstruction is drawn as a real tooth shape: tapered crown, cervical-to-incisal gradient,
  interproximal contact shadow, specular streak, feathered margin, shaded from the two teeth next
  to the slot.
- Losing the face now clears every face dependent number and the patch on the same frame, so no
  count or drawn tooth survives the face.
- The heavy stages run on a worker thread that drops frames while it is busy; the camera thread
  never waits for them.
- New: a JVM harness (`RealMouthHarnessTest`) that runs the real pipeline on real mouth photographs
  and writes before/after images for the missing-tooth, broken-tooth, normal, diastema, low-light
  and facial-hair cases.

## 0.3.6

- The mouth is split into an upper and a lower arch before counting. An open mouth used to be read
  as one tall strip, which merged the upper and lower teeth and made the counters useless (0/0).
- The gap search now runs on the upper arch only, and the on-screen counters read
  "N teeth found - M gap(s) - K broken" so it is obvious what was detected.
- Faster: the analysis frame is 640x360 instead of 1280x720 and the Otsu histogram is sampled, so
  the preview keeps a usable frame rate instead of dropping to about 1 fps.
- New unit test for the arch split.

## 0.3.5

- Frame conversion is now layout-aware: one plane is treated as RGBA, three planes go through a
  proper BT.601 YUV_420_888 conversion. Reading the Y plane as if it were RGBA is what makes a
  processed frame look almost black even in good light, and it also starves the tooth mask.
- The frame is checked before conversion (buffer size, plane count) and a failed conversion now
  says why on screen instead of silently drawing nothing.
- Low light is detected: below a mean luma of 55 the screen says "Low light (luma N) - move
  somewhere brighter" instead of looking broken.
- The on-screen counters now include the frame luma.
- Added unit tests for the colour conversion (neutral grey stays grey, white and black are not
  swapped, yellow and blue keep their direction).

## 0.3.4

- A wide dark socket no longer merges the teeth on either side into one long segment: the
  detector now splits the band into covered runs and only looks for contact lines inside a run.
  That is what makes a missing tooth measurable as a gap again.
- Added an end-to-end test that walks normalised landmarks -> crop polygon -> mask -> segments ->
  missing slot on a synthetic mouth, the exact chain that was broken.

## 0.3.3

Fixes the effect never appearing even with the camera running.

- **Root cause:** the mouth polygon was built from landmarks that are normalised to the whole
  frame but were scaled by the size of the mouth crop, so the polygon landed in the wrong place
  inside the crop. The tooth mask came out nearly empty, the detector found no teeth, and nothing
  was drawn. The mapping now scales by the frame and then subtracts the crop offset, and it lives
  in `RoiMapping` with its own regression tests.
- MediaPipe timestamps are forced to increase strictly, so a repeated millisecond can no longer
  make the tracker reject frames.
- The screen now shows live counters: frames processed, face detected, mask pixels, missing/broken
  slots and the patch size, so a silent failure is visible instead of guessed.

## 0.3.2

Fixes the camera never opening on the phone.

- The camera permission is now requested automatically on first launch (and re-checked when the
  app comes back to the foreground), instead of waiting for a button.
- The camera is bound only after the preview surface exists, and the lifecycle owner is passed
  from the screen instead of being looked up on a possibly unattached view.
- Camera failures are no longer swallowed: the message is shown on screen with Retry and a link to
  the app settings.
- The front camera falls back to the back camera when the device has no front lens.
- The face model now loads in the background, so it cannot delay or block the preview.
- The empty state no longer overlaps the status pill; the layout is forced LTR with system-bar
  insets so the mode chips and buttons are not clipped on Arabic-locale phones.

## 0.3.1

- Every build is now signed with one stable release key stored only in GitHub Actions secrets
  (`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`,
  `SIGNING_KEY_PASSWORD`). A new build installs over the previous one instead of failing with
  "package conflicts with an existing package".
- The workflow verifies the signature of the produced APK before publishing it.
- Installing 0.3.1 over 0.3.0 or 0.2.0 needs one last uninstall, because those were signed with a
  throwaway debug key.

## 0.3.0

Real-time whitening on the live camera, and the missing-tooth path kept as the main job.

- Added `WhiteningEngine`: per-pixel whitening inside the feathered tooth mask. It brightens only
  the smooth part of the enamel and adds the high-frequency detail back, cuts the yellow component,
  protects shadows and specular highlights, and never clips a channel to pure white.
- Intensity is the effect: 0% leaves the frame untouched, 100% is the controlled maximum.
- Segmentation now rejects red-dominant pixels, so gums, lips and the tongue are never whitened.
- Extracted the preview mapping into a pure `PreviewMapping` (fill-centre scale, centring offset,
  front-camera mirroring) and added `FrameGeometry` for the rotation bookkeeping.
- Added a Reset button, a whitening intensity read-out and the whitening pixel counter.
- Added 18 new unit tests: whitening maths and boundaries, texture and shadow preservation, mask
  isolation, monotonic intensity, coordinate mapping, mirroring, rotation and the no-face case.
- GitHub Actions now publishes the Release and attaches the APK after a green build.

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
