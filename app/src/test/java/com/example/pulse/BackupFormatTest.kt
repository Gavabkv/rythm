package com.example.pulse

import com.example.pulse.backup.BackupFormat
import com.example.pulse.backup.BackupRecording
import com.example.pulse.backup.BackupScope
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupFormatTest {

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, text) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun manifest(app: String = "ritm", version: Int = 1): Pair<String, String> =
        "manifest.json" to JSONObject().put("app", app).put("version", version).toString()

    private fun read(bytes: ByteArray) = BackupFormat.read(ByteArrayInputStream(bytes))

    @Test
    fun roundTrip() {
        val settings = JSONObject().put("voice_enabled", false).put("sensor_period_ms", 500L)
        val workouts = """[{"id":"w1","name":"Тест","blocks":[]}]"""
        val recordings = listOf(
            BackupRecording("workout_20260101_120000_000.json", """{"workout":"A"}"""),
            BackupRecording("workout_20260102_120000_000.json", """{"workout":"B"}""")
        )
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, settings, workouts, recordings)

        val content = read(out.toByteArray())!!
        assertEquals(false, content.settings!!.getBoolean("voice_enabled"))
        assertEquals(500L, content.settings!!.getLong("sensor_period_ms"))
        assertEquals(workouts, content.workouts)
        assertEquals(recordings, content.recordings)
    }

    @Test
    fun rejectsForeignZip() {
        assertNull(read(zip("hello.txt" to "world")))
    }

    @Test
    fun rejectsWrongApp() {
        assertNull(read(zip(manifest(app = "other"), "workouts.json" to "[]")))
    }

    @Test
    fun rejectsFutureVersion() {
        assertNull(read(zip(manifest(version = 2), "workouts.json" to "[]")))
    }

    @Test
    fun rejectsZipSlip() {
        assertNull(read(zip(manifest(), "workouts.json" to "[]", "recordings/../evil.json" to "{}")))
        assertNull(read(zip(manifest(), "workouts.json" to "[]", "/evil.json" to "{}")))
    }

    @Test
    fun rejectsCorruptSettings() {
        assertNull(read(zip(manifest(), "workouts.json" to "[]", "settings.json" to "{broken")))
    }

    @Test
    fun requiresWorkouts() {
        assertNull(read(zip(manifest())))
    }

    @Test
    fun writeRejectsEmptyBackup() {
        try {
            BackupFormat.write(ByteArrayOutputStream(), null, null, emptyList())
            fail("Пустая копия должна быть отклонена")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }

    @Test
    fun detectsSettingsOnlyScope() {
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, JSONObject().put("voice_enabled", false), null, emptyList())
        val content = read(out.toByteArray())!!
        assertEquals(BackupScope.SETTINGS, content.scope)
        assertNull(content.workouts)
        assertEquals(false, content.settings!!.getBoolean("voice_enabled"))
        assertTrue(content.recordings.isEmpty())
    }

    @Test
    fun detectsWorkoutsOnlyScope() {
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, null, "[]", listOf(BackupRecording("a.json", """{"workout":"A"}""")))
        val content = read(out.toByteArray())!!
        assertEquals(BackupScope.WORKOUTS, content.scope)
        assertNull(content.settings)
        assertEquals("[]", content.workouts)
        assertEquals(1, content.recordings.size)
    }

    @Test
    fun detectsFullScope() {
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, JSONObject(), "[]", emptyList())
        assertEquals(BackupScope.ALL, read(out.toByteArray())!!.scope)
    }

    @Test
    fun rejectsRecordingsWithoutWorkouts() {
        assertNull(read(zip(manifest(), "recordings/a.json" to """{"workout":"A"}""")))
    }

    @Test
    fun settingsAreOptional() {
        val content = read(zip(manifest(), "workouts.json" to "[]"))!!
        assertNull(content.settings)
        assertTrue(content.recordings.isEmpty())
    }

    @Test
    fun rejectsBackslashEntryNames() {
        assertNull(read(zip(manifest(), "workouts.json" to "[]", "recordings\\evil.json" to "{}")))
    }

    @Test
    fun rejectsOversizedSettingsEntry() {
        val huge = JSONObject().put("voice_faster_word", "x".repeat(1_100_000)).toString()
        assertNull(read(zip(manifest(), "workouts.json" to "[]", "settings.json" to huge)))
    }

    @Test
    fun truncatedZipReturnsNullInsteadOfThrowing() {
        val full = zip(manifest(), "workouts.json" to "[]", "settings.json" to """{"a":1}""")
        assertNull(read(full.copyOf(full.size / 2)))
    }

    @Test
    fun ignoresUnknownEntries() {
        val content = read(zip(manifest(), "workouts.json" to "[]", "extra/readme.txt" to "hi"))!!
        assertEquals("[]", content.workouts)
        assertTrue(content.recordings.isEmpty())
    }
}