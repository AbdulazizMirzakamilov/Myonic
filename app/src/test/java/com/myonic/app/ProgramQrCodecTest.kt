package com.myonic.app

import com.myonic.app.core.share.ProgramQrCodec
import com.myonic.app.data.backup.MyonicProgramShareRoot
import com.myonic.app.data.backup.SharedProgramDto
import com.myonic.app.data.backup.SharedProgramExerciseDto
import com.myonic.app.data.backup.SharedProgramWorkoutDto
import com.myonic.app.domain.analysis.WorkoutStreakCalculator
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64
import java.util.zip.Deflater

class ProgramQrCodecTest {

    private val compactJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    @Test
    fun roundTrip_preservesRussianProgramAndDefaults() {
        val root = MyonicProgramShareRoot(
            exportedAtMillis = 0L,
            program = SharedProgramDto(
                name = "Верх / Низ",
                description = "Силовая программа",
                workouts = listOf(
                    SharedProgramWorkoutDto(
                        name = "Верх А",
                        orderIndex = 1,
                        defaultDayOfWeek = 1,
                        exercises = listOf(
                            SharedProgramExerciseDto(
                                exerciseName = "Жим лёжа",
                                orderIndex = 1,
                                sets = 4,
                                reps = 6,
                                weight = 80.0,
                                rpe = 8.0,
                                restSeconds = 180,
                            ),
                            SharedProgramExerciseDto(
                                exerciseName = "Тяга штанги в наклоне",
                                orderIndex = 2,
                                sets = 4,
                                reps = 8,
                                weight = 70.0,
                            ),
                        ),
                    )
                ),
            ),
        )
        val encodedJson = compactJson.encodeToString(MyonicProgramShareRoot.serializer(), root)
        val payload = ProgramQrCodec.encodeToQrPayload(encodedJson)
        assertTrue(payload.startsWith(ProgramQrCodec.PREFIX))
        assertTrue("Expected compact program to fit in QR, got ${payload.length} chars", ProgramQrCodec.fitsInQr(payload))

        val decodedJson = ProgramQrCodec.decodeFromQrPayload(payload)
        val restored = compactJson.decodeFromString(MyonicProgramShareRoot.serializer(), decodedJson)
        assertEquals("MyonicProgram", restored.kind)
        assertEquals(1, restored.schemaVersion)
        assertEquals("Верх / Низ", restored.program.name)
        assertEquals(2, restored.program.workouts.single().exercises.size)
        assertEquals("Жим лёжа", restored.program.workouts.single().exercises.first().exerciseName)
        assertEquals(80.0, restored.program.workouts.single().exercises.first().weight!!, 0.001)
    }

    @Test(expected = IllegalArgumentException::class)
    fun decode_rejectsWrongPrefix() {
        ProgramQrCodec.decodeFromQrPayload("https://example.com")
    }

    @Test(expected = IllegalArgumentException::class)
    fun decode_rejectsCorruptedPayload() {
        ProgramQrCodec.decodeFromQrPayload("${ProgramQrCodec.PREFIX}!!!not-valid-base64!!!")
    }

    @Test(expected = IllegalArgumentException::class)
    fun decode_rejectsDecompressionBomb() {
        val huge = ByteArray(300 * 1024) { 'A'.code.toByte() }
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        val compressed = try {
            deflater.setInput(huge)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n > 0) out.write(buf, 0, n)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
        val bombPayload = ProgramQrCodec.PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
        ProgramQrCodec.decodeFromQrPayload(bombPayload)
    }

    @Test
    fun fitsInQr_returnsFalseAboveThreshold() {
        val oversized = ProgramQrCodec.PREFIX + "A".repeat(ProgramQrCodec.MAX_QR_PAYLOAD_CHARS)
        assertFalse(ProgramQrCodec.fitsInQr(oversized))
    }

    @Test
    fun encodeQrMatrix_decodesFromPaddedYPlaneEvenForDensePayload() {
        val workouts = (1..3).map { day ->
            SharedProgramWorkoutDto(
                name = "День $day",
                orderIndex = day,
                defaultDayOfWeek = day * 2 - 1,
                exercises = (1..5).map { idx ->
                    SharedProgramExerciseDto(
                        exerciseName = "Жим лёжа",
                        orderIndex = idx,
                        sets = 4,
                        reps = 6,
                        weight = 80.0 + idx * 2.5,
                        restSeconds = 180,
                    )
                },
            )
        }
        val root = MyonicProgramShareRoot(
            exportedAtMillis = 0L,
            program = SharedProgramDto(name = "Полная программа", workouts = workouts),
        )
        val payload = ProgramQrCodec.encodeToQrPayload(
            compactJson.encodeToString(MyonicProgramShareRoot.serializer(), root)
        )
        assertTrue(ProgramQrCodec.fitsInQr(payload))

        val matrix = ProgramQrCodec.encodeQrMatrix(payload)
        val scale = 6
        val w = matrix.width * scale
        val h = matrix.height * scale
        val rowStride = w + 32 // simulate OEM camera Y-plane row padding
        val yPlane = ByteArray(rowStride * h) { 0xFF.toByte() }
        for (my in 0 until matrix.height) {
            for (mx in 0 until matrix.width) {
                val lum: Byte = if (matrix.get(mx, my)) 0x10 else 0xF0.toByte()
                for (dy in 0 until scale) {
                    val rowOff = (my * scale + dy) * rowStride + mx * scale
                    for (dx in 0 until scale) {
                        yPlane[rowOff + dx] = lum
                    }
                }
            }
        }
        val reader = ProgramQrCodec.createQrReader()
        val decoded = ProgramQrCodec.decodeQrFromYPlane(yPlane, rowStride, w, h, reader)
        assertEquals(payload, decoded)
    }

    @Test
    fun streakCalculator_handlesCurrentLastWeekAndGaps() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 26) // Saturday, week starts Dec 21
        fun millis(date: LocalDate): Long = date.atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli()

        assertEquals(0, WorkoutStreakCalculator.computeWeekStreak(emptyList(), today, zone))
        // No workout this week, but trained last 2 weeks -> streak preserved at 2
        assertEquals(
            2,
            WorkoutStreakCalculator.computeWeekStreak(
                listOf(millis(LocalDate.of(2026, 12, 16)), millis(LocalDate.of(2026, 12, 9))),
                today,
                zone,
            ),
        )
        // Gap breaks streak
        assertEquals(
            1,
            WorkoutStreakCalculator.computeWeekStreak(
                listOf(millis(LocalDate.of(2026, 12, 22)), millis(LocalDate.of(2026, 12, 8))),
                today,
                zone,
            ),
        )
        // Two workouts same week count as 1 week
        assertEquals(
            2,
            WorkoutStreakCalculator.computeWeekStreak(
                listOf(
                    millis(LocalDate.of(2026, 12, 22)),
                    millis(LocalDate.of(2026, 12, 24)),
                    millis(LocalDate.of(2026, 12, 15)),
                ),
                today,
                zone,
            ),
        )
    }
}
