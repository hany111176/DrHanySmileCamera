package com.drhany.smilecamera.harness

import com.drhany.smilecamera.dental_ai.DentalImage
import com.drhany.smilecamera.dental_ai.DentalPipeline
import com.drhany.smilecamera.dental_ai.FloatPoint
import com.drhany.smilecamera.dental_ai.ToothSegment
import com.drhany.smilecamera.effects.DentalEffects
import com.drhany.smilecamera.effects.DentalMode
import com.drhany.smilecamera.effects.ToothCustomization
import com.drhany.smilecamera.face_tracking.MouthRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.random.Random

/**
 * Runs the real reconstruction pipeline on real photographs and writes the before/after images.
 *
 * This is the visual evidence the app itself cannot produce here: there is no Android device in
 * this environment, so the pipeline is driven directly - the same [DentalPipeline] the phone runs -
 * on mouth photographs, and every stage is written out as a PNG that can be inspected.
 *
 * Cases:
 *  - `normal`      a real mouth with complete teeth and facial hair: nothing may be reported.
 *  - `diastema`    a real mouth with a visible narrow gap: it is narrower than a tooth, so it must
 *                  not be called a missing tooth.
 *  - `extraction`  the same real mouth with one measured incisor digitally removed: the pipeline
 *                  must find exactly that hole and draw a tooth in it.
 *  - `broken`      the same real mouth with an incisal corner removed: it must be flagged broken.
 *  - `lowlight`    the same real mouth darkened: it must not invent teeth or gaps.
 *
 * The samples live outside the repository; point `-Dsmile.samples=/path` at a folder that holds
 * the photographs and their `.json` mouth annotations. Without them the test is skipped, which is
 * why CI stays green on a checkout that has no photographs.
 */
class RealMouthHarnessTest {

    private val samplesDir: File = sequenceOf(
        System.getProperty("smile.samples"),
        "../harness/samples",
        "/downloads/samples"
    ).filterNotNull().map { File(it) }.firstOrNull { it.isDirectory && hasSamples(it) } ?: File("")

    private val outDir = File("build/harness").apply { mkdirs() }
    private val report = StringBuilder()

    private val params = DentalEffects.of(DentalMode.MISSING_TEETH)
        .params(0.6f, ToothCustomization())

    @Test
    fun realPhotographsProduceBeforeAndAfterEvidence() {
        org.junit.Assume.assumeTrue(
            "no sample photographs next to the test (set -Dsmile.samples=...)",
            samplesDir.isDirectory
        )
        val normal = load("normal_teeth")
        val normalResult = DentalPipeline().process(normal.image, normal.mouth, params, ToothCustomization())
        writeCase("normal", normal.image, normalResult)
        assertEquals(
            "complete teeth must never be reported as missing",
            0,
            normalResult.counts.missing
        )
        assertTrue("teeth must be measured on a real mouth", normalResult.counts.teeth >= 2)

        val diastema = load("diastema")
        val diastemaResult = DentalPipeline().process(diastema.image, diastema.mouth, params, ToothCustomization())
        writeCase("diastema", diastema.image, diastemaResult)
        assertEquals(
            "a gap narrower than a tooth is not a missing tooth",
            0,
            diastemaResult.counts.missing
        )

        val extraction = removeCentralTooth(diastema.image, diastemaResult)
        val extractionResult = DentalPipeline().process(extraction, diastema.mouth, params, ToothCustomization())
        writeCase("extraction", extraction, extractionResult)
        assertTrue(
            "a digitally removed incisor must be found as a missing tooth",
            extractionResult.counts.missing >= 1
        )
        assertTrue("the missing tooth must be drawn", extractionResult.patchArgb != null)

        val broken = chipCentralTooth(normal.image, normalResult)
        val brokenResult = DentalPipeline().process(broken, normal.mouth, params, ToothCustomization())
        writeCase("broken", broken, brokenResult)
        assertTrue("a chipped incisal edge must be reported", brokenResult.counts.broken >= 1)

        val dark = darken(normal.image, 0.42f)
        val darkResult = DentalPipeline().process(dark, normal.mouth, params, ToothCustomization())
        writeCase("lowlight", dark, darkResult)
        assertEquals("a dark frame must not invent missing teeth", 0, darkResult.counts.missing)

        File(outDir, "report.txt").writeText(report.toString())
        println("HARNESS REPORT\n$report")
    }

    /**
     * The drawn tooth has to hold still across a sequence of frames, not just look right on one.
     *
     * There is no camera here, so the sequence is built from a real photograph by moving it by a
     * few pixels per frame, the way a head moves between frames. The drawn tooth's centre is
     * measured in image coordinates with the known shift removed, and the mean frame-to-frame
     * movement is compared with and without the stabilizer.
     */
    @Test
    fun stabilizerReducesJitterAcrossAFrameSequence() {
        org.junit.Assume.assumeTrue(
            "no sample photographs next to the test (set -Dsmile.samples=...)",
            samplesDir.isDirectory
        )
        val sample = load("diastema")
        val measured = DentalPipeline(stabilizer = null).process(sample.image, sample.mouth, params, ToothCustomization())
        val withSocket = removeCentralTooth(sample.image, measured)

        val random = Random(23)
        var dx = 0f
        var dy = 0f
        val offsets = ArrayList<Pair<Float, Float>>()
        val gains = ArrayList<Float>()
        for (frame in 0 until 24) {
            dx += random.nextFloat() * 1.6f - 0.8f
            dy += random.nextFloat() * 0.8f - 0.4f
            dx = dx.coerceIn(-4f, 4f)
            dy = dy.coerceIn(-2.5f, 2.5f)
            offsets.add(dx to dy)
            gains.add(0.96f + random.nextFloat() * 0.08f)
        }

        fun jitter(pipeline: DentalPipeline, freshEachFrame: Boolean): Double {
            var previousX = Double.NaN
            var previousY = Double.NaN
            var total = 0.0
            var count = 0
            for (i in offsets.indices) {
                val runner = if (freshEachFrame) DentalPipeline(stabilizer = null) else pipeline
                val frame = resample(withSocket, offsets[i].first, offsets[i].second, gains[i], i)
                val mouth = shiftMouth(
                    sample.mouth,
                    offsets[i].first.toInt(),
                    offsets[i].second.toInt(),
                    sample.image.width,
                    sample.image.height
                )
                val result = runner.process(frame, mouth, params, ToothCustomization())
                // Follow the same tooth: pick the missing slot nearest the last measured one, so
                // the number measures movement of one drawn tooth rather than a slot appearing
                // and disappearing elsewhere in the arch.
                val candidates = result.arch?.slots
                    ?.filter { it.kind == com.drhany.smilecamera.dental_ai.SlotKind.MISSING }
                    ?.map {
                        Pair(
                            (it.centerX + result.roi.left - offsets[i].first).toDouble(),
                            ((it.top + it.bottom) / 2.0 + result.roi.top - offsets[i].second).toDouble()
                        )
                    }
                    ?: continue
                val centre = if (previousX.isNaN()) {
                    candidates.firstOrNull()
                } else {
                    candidates.minByOrNull { kotlin.math.abs(it.first - previousX) + kotlin.math.abs(it.second - previousY) }
                } ?: continue
                val cx = centre.first
                val cy = centre.second
                if (!previousX.isNaN()) {
                    total += kotlin.math.abs(cx - previousX) + kotlin.math.abs(cy - previousY)
                    count++
                }
                previousX = cx
                previousY = cy
            }
            return if (count == 0) Double.NaN else total / count
        }

        val raw = jitter(DentalPipeline(stabilizer = null), freshEachFrame = true)
        val stabilized = jitter(DentalPipeline(), freshEachFrame = false)
        println("JITTER raw=%.2f px/frame stabilized=%.2f px/frame".format(raw, stabilized))
        assertTrue("the sequence must produce a drawn tooth", !raw.isNaN() && !stabilized.isNaN())
        assertTrue(
            "stabilization must cut the movement clearly (raw=$raw stabilized=$stabilized)",
            stabilized < raw * 0.6
        )
    }

    /**
     * A frame the way a camera would deliver it: moved by a fraction of a pixel, with a small
     * exposure drift and sensor noise. A whole-pixel copy of the same image would measure zero
     * jitter even without the stabilizer, which would prove nothing.
     */
    private fun resample(image: DentalImage, dx: Float, dy: Float, gain: Float, seed: Int): DentalImage {
        val out = IntArray(image.argb.size)
        val random = Random(seed * 31 + 7)
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                val sx = x - dx
                val sy = y - dy
                val x0 = sx.toInt().coerceIn(0, image.width - 1)
                val y0 = sy.toInt().coerceIn(0, image.height - 1)
                val x1 = (x0 + 1).coerceAtMost(image.width - 1)
                val y1 = (y0 + 1).coerceAtMost(image.height - 1)
                val fx = (sx - x0).coerceIn(0f, 1f)
                val fy = (sy - y0).coerceIn(0f, 1f)
                fun channel(p: Int, shift: Int) = (p shr shift) and 0xFF
                fun blend(shift: Int): Int {
                    val a = channel(image.argb[y0 * image.width + x0], shift) * (1 - fx) +
                        channel(image.argb[y0 * image.width + x1], shift) * fx
                    val b = channel(image.argb[y1 * image.width + x0], shift) * (1 - fx) +
                        channel(image.argb[y1 * image.width + x1], shift) * fx
                    return (a * (1 - fy) + b * fy).toInt()
                }
                val noise = random.nextInt(-4, 5)
                fun apply(v: Int) = (v * gain + noise).toInt().coerceIn(0, 255)
                out[y * image.width + x] = (0xFF shl 24) or
                    (apply(blend(16)) shl 16) or (apply(blend(8)) shl 8) or apply(blend(0))
            }
        }
        return DentalImage.fromArgb(image.width, image.height, out)
    }

    private fun shiftImage(image: DentalImage, dx: Int, dy: Int): DentalImage {
        val out = IntArray(image.argb.size) { 0xFF000000.toInt() }
        for (y in 0 until image.height) {
            val sy = y - dy
            if (sy < 0 || sy >= image.height) continue
            for (x in 0 until image.width) {
                val sx = x - dx
                if (sx < 0 || sx >= image.width) continue
                out[y * image.width + x] = image.argb[sy * image.width + sx]
            }
        }
        return DentalImage.fromArgb(image.width, image.height, out)
    }

    private fun shiftMouth(mouth: MouthRegion, dx: Int, dy: Int, width: Int, height: Int): MouthRegion {
        fun move(points: List<FloatPoint>) = points.map {
            FloatPoint(it.x + dx.toFloat() / width, it.y + dy.toFloat() / height)
        }
        return mouth.copy(
            innerUpper = move(mouth.innerUpper),
            innerLower = move(mouth.innerLower),
            leftCorner = FloatPoint(
                mouth.leftCorner.x + dx.toFloat() / width,
                mouth.leftCorner.y + dy.toFloat() / height
            ),
            rightCorner = FloatPoint(
                mouth.rightCorner.x + dx.toFloat() / width,
                mouth.rightCorner.y + dy.toFloat() / height
            )
        )
    }

    // ---------------------------------------------------------------- derived cases

    /** Removes one measured central tooth from a real photograph, the way an extraction looks. */
    private fun removeCentralTooth(image: DentalImage, result: DentalPipeline.Result): DentalImage {
        val segment = centralSegment(image, result) ?: return image
        val argb = image.argb.copyOf()
        val fill = interiorColour(image, segment)
        val rnd = Random(7)
        for (y in segment.top until segment.bottom) {
            for (x in segment.left until segment.right) {
                if (x < 0 || y < 0 || x >= image.width || y >= image.height) continue
                val noise = rnd.nextInt(-7, 8)
                argb[y * image.width + x] = shift(fill, noise)
            }
        }
        return DentalImage.fromArgb(image.width, image.height, argb)
    }

    /** Removes the incisal third of one measured central tooth, which is what a broken edge is. */
    private fun chipCentralTooth(image: DentalImage, result: DentalPipeline.Result): DentalImage {
        val segment = centralSegment(image, result) ?: return image
        val argb = image.argb.copyOf()
        val fill = interiorColour(image, segment)
        val visible = (segment.edgeY - segment.top).coerceAtLeast(4)
        val from = segment.edgeY - (visible * 0.45f).toInt()
        for (y in from..segment.edgeY) {
            for (x in segment.left until segment.right) {
                if (x < 0 || y < 0 || x >= image.width || y >= image.height) continue
                argb[y * image.width + x] = fill
            }
        }
        return DentalImage.fromArgb(image.width, image.height, argb)
    }

    private fun darken(image: DentalImage, factor: Float): DentalImage {
        val argb = IntArray(image.argb.size)
        for (i in argb.indices) {
            val p = image.argb[i]
            val r = (((p shr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
            val g = (((p shr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
            val b = ((p and 0xFF) * factor).toInt().coerceIn(0, 255)
            argb[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return DentalImage.fromArgb(image.width, image.height, argb)
    }

    private fun centralSegment(image: DentalImage, result: DentalPipeline.Result): ToothSegment? {
        val arch = result.arch ?: return null
        val centre = result.roi.width / 2f
        return result.let {
            // Segments are not returned directly, so rebuild them from the existing slots: the
            // existing slots carry the measured geometry of each tooth.
            arch.slots.filter { slot -> slot.kind == com.drhany.smilecamera.dental_ai.SlotKind.EXISTING }
                .minByOrNull { slot -> abs(slot.centerX - centre) }
                ?.let { slot ->
                    ToothSegment(
                        left = result.roi.left + slot.left.toInt(),
                        right = result.roi.left + slot.right.toInt(),
                        top = result.roi.top + slot.top.toInt(),
                        bottom = result.roi.top + slot.bottom.toInt(),
                        edgeY = result.roi.top + slot.bottom.toInt(),
                        meanColor = slot.color,
                        coverage = 1f,
                        confidence = slot.confidence
                    )
                }
        }
    }

    /**
     * The colour of an empty socket: the dark mouth interior with the neighbouring tooth's shade
     * mixed in, which is what the camera sees where a tooth has been extracted.
     */
    private fun interiorColour(image: DentalImage, segment: ToothSegment): Int {
        val tooth = segment.meanColor
        val r = (0.16f * ((tooth shr 16) and 0xFF) + 22).toInt().coerceIn(0, 255)
        val g = (0.14f * ((tooth shr 8) and 0xFF) + 12).toInt().coerceIn(0, 255)
        val b = (0.14f * (tooth and 0xFF) + 10).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun shift(color: Int, delta: Int): Int {
        fun c(v: Int) = (v + delta).coerceIn(0, 255)
        return (0xFF shl 24) or (c((color shr 16) and 0xFF) shl 16) or
            (c((color shr 8) and 0xFF) shl 8) or c(color and 0xFF)
    }

    // ---------------------------------------------------------------- io

    private class Sample(val image: DentalImage, val mouth: MouthRegion)

    private fun load(name: String): Sample {
        val dental = Ppm.read(File(samplesDir, "$name.ppm"))
        return Sample(dental, readMouth(File(samplesDir, "$name.json").readText()))
    }

    private fun readMouth(json: String): MouthRegion {
        fun points(key: String): List<FloatPoint> {
            val start = json.indexOf("\"$key\"")
            val open = json.indexOf('[', start)
            var depth = 0
            var end = open
            for (i in open until json.length) {
                if (json[i] == '[') depth++
                if (json[i] == ']') {
                    depth--
                    if (depth == 0) {
                        end = i
                        break
                    }
                }
            }
            val body = json.substring(open + 1, end)
            return body.split("],").mapNotNull { chunk ->
                val nums = chunk.replace("[", "").replace("]", "")
                    .split(",")
                    .mapNotNull { it.trim().toFloatOrNull() }
                if (nums.size >= 2) FloatPoint(nums[0], nums[1]) else null
            }
        }
        val upper = points("innerUpper")
        val lower = points("innerLower")
        val openness = Regex("\"openness\"\\s*:\\s*([0-9.]+)").find(json)
            ?.groupValues?.get(1)?.toFloatOrNull() ?: 0.4f
        return MouthRegion(
            innerUpper = upper,
            innerLower = lower,
            leftCorner = upper.firstOrNull() ?: FloatPoint(0f, 0f),
            rightCorner = upper.lastOrNull() ?: FloatPoint(1f, 0f),
            openness = openness,
            yaw = 0f,
            pitch = 0f,
            roll = 0f
        )
    }

    private fun writeCase(name: String, image: DentalImage, result: DentalPipeline.Result) {
        val roi = result.roi
        val after = image.argb.copyOf()
        val patch = result.patchArgb
        if (patch != null && roi.width > 0 && roi.height > 0) {
            for (y in 0 until roi.height) {
                for (x in 0 until roi.width) {
                    val src = patch[y * roi.width + x]
                    val alpha = (src ushr 24) and 0xFF
                    if (alpha == 0) continue
                    val index = (roi.top + y) * image.width + (roi.left + x)
                    if (index !in after.indices) continue
                    after[index] = over(src, after[index])
                }
            }
        }
        save(File(outDir, "$name-before.ppm"), image.width, image.height, image.argb)
        save(File(outDir, "$name-after.ppm"), image.width, image.height, after)
        if (patch != null && roi.width > 0) {
            save(File(outDir, "$name-patch.ppm"), roi.width, roi.height, patch)
        }
        val counts = result.counts
        val line = (
            "%-12s teeth=%d lower=%d split=%s band=%d..%d missing=%d broken=%d narrow=%d mask=%dpx patch=%s reason=%s".format(
                name, counts.teeth, result.lowerTeeth, result.archSplit, result.band.first,
                result.band.second, counts.missing, counts.broken, counts.narrowGaps,
                counts.maskPixels, if (patch == null) "none" else "${roi.width}x${roi.height}",
                result.reason ?: "-"
            )
            )
        println("CASE $line")
        report.appendLine(line)
    }

    private fun over(src: Int, dst: Int): Int {
        val a = ((src ushr 24) and 0xFF) / 255f
        if (a >= 1f) return (0xFF shl 24) or (src and 0x00FFFFFF)
        val d = 1f - a
        fun mix(s: Int, t: Int) = (s * a + t * d).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or
            (mix((src shr 16) and 0xFF, (dst shr 16) and 0xFF) shl 16) or
            (mix((src shr 8) and 0xFF, (dst shr 8) and 0xFF) shl 8) or
            mix(src and 0xFF, dst and 0xFF)
    }

    private fun save(file: File, width: Int, height: Int, argb: IntArray) {
        Ppm.write(file, width, height, argb)
    }

    private fun slotDump(result: DentalPipeline.Result): String {
        val arch = result.arch ?: return "no arch"
        return arch.slots.joinToString(" | ") { slot ->
            "%s x%.0f..%.0f y%.0f..%.0f c=%.2f".format(
                slot.kind, slot.left, slot.right, slot.top, slot.bottom, slot.confidence
            )
        }
    }

    private fun hasSamples(dir: File): Boolean =
        dir.listFiles()?.any { it.name.endsWith(".json") } == true
}
