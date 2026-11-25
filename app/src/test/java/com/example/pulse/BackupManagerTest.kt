package com.example.pulse

import android.content.ContextWrapper
import android.content.SharedPreferences
import com.example.pulse.backup.BackupFormat
import com.example.pulse.backup.BackupManager
import com.example.pulse.backup.BackupRecording
import com.example.pulse.backup.BackupScope
import com.example.pulse.settings.AppSettings
import com.example.pulse.workout.RecordedSample
import com.example.pulse.workout.WorkoutRecordingStore
import com.example.pulse.workout.WorkoutRepository
import com.example.pulse.workout.atomicWrite
import com.example.pulse.workout.encodeRecording
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

class BackupManagerTest {
    @get:Rule
    val tmp = TemporaryFolder()
    private val preferences = TrackSettingsTest.MemoryPreferences()
    private val context get() = object : ContextWrapper(null) {
        override fun getFilesDir(): File = tmp.root
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = preferences
    }

    private fun zip(settings: JSONObject = JSONObject(), recordings: List<BackupRecording> = emptyList()): ByteArrayInputStream {
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, settings, "[]", recordings)
        return ByteArrayInputStream(out.toByteArray())
    }

    private fun zipSettingsOnly(settings: JSONObject): ByteArrayInputStream {
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, settings, null, emptyList())
        return ByteArrayInputStream(out.toByteArray())
    }

    private fun zipWorkoutsOnly(recordings: List<BackupRecording> = emptyList()): ByteArrayInputStream {
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, null, "[]", recordings)
        return ByteArrayInputStream(out.toByteArray())
    }

    private fun recording(name: String) = BackupRecording(
        name, encodeRecording("Бег", 1000, 2000, 1000, listOf(RecordedSample(0, 140, null, null, 10f)))
    )

    @Test
    fun invalidSettingsLeavePlansSettingsAndHistoryUnchanged() {
        val settings = AppSettings(context)
        val repository = WorkoutRepository(context)
        val store = WorkoutRecordingStore(context)
        val before = repository.exportJson()
        val result = BackupManager(settings, repository, store).readFrom(
            zip(JSONObject().put("keep_screen_on", true).put("voice_enabled", "invalid"), listOf(recording("valid.json")))
        )
        assertFalse(result.ok)
        assertEquals(before, repository.exportJson())
        assertFalse(settings.keepScreenOn.value)
        assertTrue(store.exportFiles().isEmpty())
    }

    @Test
    fun invalidRecordingRejectsEntireBackupBeforeChanges() {
        val settings = AppSettings(context)
        val repository = WorkoutRepository(context)
        val store = WorkoutRecordingStore(context)
        val before = repository.exportJson()
        val result = BackupManager(settings, repository, store).readFrom(
            zip(JSONObject().put("keep_screen_on", true), listOf(recording("valid.json"), BackupRecording("broken.json", "not JSON")))
        )
        assertFalse(result.ok)
        assertEquals(before, repository.exportJson())
        assertFalse(settings.keepScreenOn.value)
        assertTrue(store.exportFiles().isEmpty())
    }

    @Test
    fun failedSecondRecordingWriteRollsBackFirstAndKeepsOtherData() {
        val settings = AppSettings(context)
        val repository = WorkoutRepository(context)
        var writes = 0
        val store = WorkoutRecordingStore(context) { file, text ->
            if (++writes == 2) throw IOException("disk full")
            atomicWrite(file, text)
        }
        val before = repository.exportJson()
        val result = BackupManager(settings, repository, store).readFrom(
            zip(JSONObject().put("keep_screen_on", true), listOf(recording("a.json"), recording("b.json")))
        )
        assertFalse(result.ok)
        assertEquals(before, repository.exportJson())
        assertFalse(settings.keepScreenOn.value)
        assertTrue(store.exportFiles().isEmpty())
    }

    @Test
    fun failedSettingsCommitRollsBackPlansAndRecordings() {
        val settings = AppSettings(context)
        val repository = WorkoutRepository(context)
        val store = WorkoutRecordingStore(context)
        val before = repository.exportJson()
        val beforeDisk = File(tmp.root, "workouts.json").readText()
        preferences.commitsToFail = 1
        val result = BackupManager(settings, repository, store).readFrom(
            zip(JSONObject().put("keep_screen_on", true), listOf(recording("new.json")))
        )
        assertFalse(result.ok)
        assertEquals(before, repository.exportJson())
        assertEquals(beforeDisk, File(tmp.root, "workouts.json").readText())
        assertFalse(settings.keepScreenOn.value)
        assertFalse(AppSettings(context).keepScreenOn.value)
        assertTrue(store.exportFiles().isEmpty())
    }

    @Test
    fun existingRecordingIsNotOverwrittenOrCountedAsAdded() {
        val settings = AppSettings(context)
        val repository = WorkoutRepository(context)
        val store = WorkoutRecordingStore(context)
        val existing = recording("existing.json")
        assertTrue(store.importFile(existing.name, existing.text))
        val before = store.exportFiles().single().readText()
        val result = BackupManager(settings, repository, store).readFrom(zip(recordings = listOf(existing)))
        assertTrue(result.ok)
        assertEquals(0, result.recordingsAdded)
        assertEquals(before, store.exportFiles().single().readText())
    }

    @Test
    fun successfulRestorePersistsPlansSettingsAndRecordings() {
        val settings = AppSettings(context)
        val repository = WorkoutRepository(context)
        val store = WorkoutRecordingStore(context)
        val result = BackupManager(settings, repository, store).readFrom(
            zip(JSONObject().put("keep_screen_on", true), listOf(recording("new.json")))
        )
        assertTrue(result.ok)
        assertEquals(1, result.recordingsAdded)
        assertTrue(WorkoutRepository(context).workouts.value.isEmpty())
        assertTrue(AppSettings(context).keepScreenOn.value)
        assertEquals(1, store.summaries().size)
    }

    @Test
    fun settingsOnlyRestoreLeavesWorkoutsAndHistoryUntouched() {
        val settings = AppSettings(context)
        val repository = WorkoutRepository(context)
        val store = WorkoutRecordingStore(context)
        val existing = recording("existing.json")
        assertTrue(store.importFile(existing.name, existing.text))
        val plansBefore = repository.exportJson()
        val result = BackupManager(settings, repository, store).readFrom(
            zipSettingsOnly(JSONObject().put("keep_screen_on", true))
        )
        assertTrue(result.error, result.ok)
        assertEquals(BackupScope.SETTINGS, result.scope)
        assertEquals(0, result.recordingsAdded)
        assertEquals(plansBefore, repository.exportJson())
        assertEquals(1, store.summaries().size)
        assertTrue(AppSettings(context).keepScreenOn.value)
    }

    @Test
    fun workoutsOnlyRestoreLeavesSettingsUntouched() {
        val settings = AppSettings(context)
        val repository = WorkoutRepository(context)
        val store = WorkoutRecordingStore(context)
        settings.setKeepScreenOn(true)
        settings.setVoiceEnabled(false)
        val result = BackupManager(settings, repository, store).readFrom(
            zipWorkoutsOnly(listOf(recording("new.json")))
        )
        assertTrue(result.error, result.ok)
        assertEquals(BackupScope.WORKOUTS, result.scope)
        assertEquals(1, result.recordingsAdded)
        assertTrue(settings.keepScreenOn.value)
        assertFalse(settings.voiceEnabled.value)
        assertTrue(AppSettings(context).keepScreenOn.value)
        assertFalse(AppSettings(context).voiceEnabled.value)
        assertEquals(1, store.summaries().size)
    }

    @Test
    fun writtenScopeMatchesRequestedOne() {
        val settings = AppSettings(context)
        val manager = BackupManager(settings, WorkoutRepository(context), WorkoutRecordingStore(context))
        for (scope in BackupScope.entries) {
            val out = ByteArrayOutputStream()
            manager.writeTo(out, scope)
            val result = manager.readFrom(ByteArrayInputStream(out.toByteArray()))
            assertTrue(result.error, result.ok)
            assertEquals(scope, result.scope)
        }
    }

    @Test
    fun allVolumesSurviveBackupManagerRoundTripAndReload() {
        val settings = AppSettings(context)
        val manager = BackupManager(settings, WorkoutRepository(context), WorkoutRecordingStore(context))
        for (expected in listOf(listOf(0, 25, 75, 100), listOf(100, 75, 25, 0))) {
            settings.setVoiceGuidanceVolumePercent(expected[0])
            settings.setVoiceKilometerVolumePercent(expected[1])
            settings.setVoiceOtherVolumePercent(expected[2])
            settings.setMetronomeVolumePercent(expected[3])
            val out = ByteArrayOutputStream()
            manager.writeTo(out)
            settings.setVoiceGuidanceVolumePercent(50)
            settings.setVoiceKilometerVolumePercent(50)
            settings.setVoiceOtherVolumePercent(50)
            settings.setMetronomeVolumePercent(50)

            val result = manager.readFrom(ByteArrayInputStream(out.toByteArray()))

            assertTrue(result.error, result.ok)
            for (restored in listOf(settings, AppSettings(context))) {
                assertEquals(expected, listOf(
                    restored.voiceGuidanceVolumePercent.value, restored.voiceKilometerVolumePercent.value,
                    restored.voiceOtherVolumePercent.value, restored.metronomeVolumePercent.value
                ))
            }
        }
    }

    @Test
    fun invalidVolumePreventsRestoringPlansAndRecordings() {
        val settings = AppSettings(context)
        val repository = WorkoutRepository(context)
        val store = WorkoutRecordingStore(context)
        val before = repository.exportJson()
        val result = BackupManager(settings, repository, store).readFrom(
            zip(JSONObject().put("voice_guidance_volume_percent", 0).put("voice_other_volume_percent", "invalid"), listOf(recording("new.json")))
        )
        assertFalse(result.ok)
        assertEquals(before, repository.exportJson())
        assertEquals(100, settings.voiceGuidanceVolumePercent.value)
        assertEquals(100, AppSettings(context).voiceGuidanceVolumePercent.value)
        assertTrue(store.exportFiles().isEmpty())
    }

    @Test
    fun failedPlansWriteRollsBackImportedHistory() {
        val settings = AppSettings(context)
        val repository = WorkoutRepository(context)
        val store = WorkoutRecordingStore(context)
        val before = repository.exportJson()
        val file = File(tmp.root, "workouts.json")
        assertTrue(file.delete())
        assertTrue(file.mkdir())
        val result = BackupManager(settings, repository, store).readFrom(
            zip(JSONObject().put("keep_screen_on", true), listOf(recording("new.json")))
        )
        assertFalse(result.ok)
        assertEquals(before, repository.exportJson())
        assertFalse(settings.keepScreenOn.value)
        assertTrue(store.exportFiles().isEmpty())
    }
}
