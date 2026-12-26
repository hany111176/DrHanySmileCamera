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
        val pipeline = DentalPipeline()

        val normal = load("normal_teeth")
        val normalResult = pipeline.process(normal.image, normal.mouth, params, ToothCustomization())
        writeCase("normal", normal.image, normalResult)
        assertEquals(
            "complete teeth must never be reported as missing",
            0,
            normalResult.counts.missing
        )
        assertTrue("teeth must be measured on a real mouth", normalResult.counts.teeth >= 2)

        val diastema = load("diastema")
        val diastemaResult = pipeline.process(diastema.image, diastema.mouth, params, ToothCustomization())
        writeCase("diastema", diastema.image, diastemaResult)
        assertEquals(
            "a gap narrower than a tooth is not a missing tooth",
            0,
            diastemaResult.counts.missing
        )

        val extraction = removeCentralTooth(diastema.image, diastemaResult)
        val extractionResult = pipeline.process(extraction, diastema.mouth, params, ToothCustomization())
        writeCase("extraction", extraction, extractionResult)
        assertTrue(
            "a digitally removed incisor must be found as a missing tooth",
            extractionResult.counts.missing >= 1
        )
        assertTrue("the missing tooth must be drawn", extractionResult.patchArgb != null)

        println("BROKEN BASE " + slotDump(diastemaResult))
        val broken = chipCentralTooth(diastema.image, diastemaResult)
        val brokenResult = pipeline.process(broken, diastema.mouth, params, ToothCustomization())
        writeCase("broken", broken, brokenResult)
        println("BROKEN AFTER " + slotDump(brokenResult))
        assertTrue("a chipped incisal edge must be reported", brokenResult.counts.broken >= 1)

        val dark = darken(normal.image, 0.42f)
        val darkResult = pipeline.process(dark, normal.mouth, params, ToothCustomization())
        writeCase("lowlight", dark, darkResult)
        assertEquals("a dark frame must not invent missing teeth", 0, darkResult.counts.missing)

        File(outDir, "report.txt").writeText(report.toString())
        println("HARNESS REPORT\n$report")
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
