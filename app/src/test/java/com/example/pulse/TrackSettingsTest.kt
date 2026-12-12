package com.example.pulse


import android.content.ContextWrapper
import android.content.SharedPreferences
import com.example.pulse.backup.BackupFormat
import com.example.pulse.settings.AppSettings
import com.example.pulse.settings.TrackStyle
import com.example.pulse.workout.GpxExportOptions
import com.example.pulse.voice.KilometerAnnouncementConfig
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class TrackSettingsTest {

    @Test
    fun metronomeStepTwoToFiveAndOldEightBecomesFive() {
        val s = settings(MemoryPreferences())
        s.setMetronomeStepPercent(2); assertEquals(2, s.metronomeStepPercent.value)
        s.setMetronomeStepPercent(3); assertEquals(3, s.metronomeStepPercent.value)
        s.setMetronomeStepPercent(4); assertEquals(4, s.metronomeStepPercent.value)
        s.setMetronomeStepPercent(5); assertEquals(5, s.metronomeStepPercent.value)
        s.setMetronomeStepPercent(8); assertEquals(5, s.metronomeStepPercent.value) // старые 8% -> 5%
        s.setMetronomeStepPercent(6); assertEquals(5, s.metronomeStepPercent.value)
    }

    @Test
    fun metronomeStepOldEightSavedMigratedToFiveOnLoad() {
        val prefs = MemoryPreferences()
        prefs.edit().putInt("metronome_step_percent", 8).apply()
        val s = settings(prefs)
        assertEquals(5, s.metronomeStepPercent.value)
        assertEquals(5, prefs.getInt("metronome_step_percent", -1)) // персистентно приведён к 5%
    }

    private val prefs = MemoryPreferences()

    private fun settings(preferences: SharedPreferences = prefs) = AppSettings(
        object : ContextWrapper(null) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = preferences
        }
    )

    @Test
    fun defaultsPreserveExistingLineAppearance() {
        val style = settings().trackStyle.value
        assertEquals(8, style.widthPx)
        assertEquals(0, style.transparencyPercent)
        assertEquals(0xFFE5484D.toInt(), style.lineColorArgb)
    }

    @Test
    fun changingOnePropertyPreservesTheOthers() {
        val settings = settings()
        settings.setTrackWidthPx(14)
        settings.setTrackTransparencyPercent(35)
        settings.setTrackColor(0xFF2878E0.toInt())
        assertEquals(TrackStyle(14, 35, 0xFF2878E0.toInt()), settings.trackStyle.value)
        settings.setTrackWidthPx(3)
        assertEquals(TrackStyle(3, 35, 0xFF2878E0.toInt()), settings.trackStyle.value)
    }

    @Test
    fun appearancePersistsWhenSettingsAreRecreated() {
        val settings = settings()
        settings.setTrackWidthPx(20)
        settings.setTrackTransparencyPercent(80)
        settings.setTrackColor(0xFF00B8C8.toInt())
        assertEquals(settings.trackStyle.value, settings().trackStyle.value)
    }

    @Test
    fun widthIsClampedToSupportedRange() {
        val settings = settings()
        settings.setTrackWidthPx(-5)
        assertEquals(1, settings.trackStyle.value.widthPx)
        settings.setTrackWidthPx(100)
        assertEquals(20, settings.trackStyle.value.widthPx)
        assertEquals(20, settings().trackStyle.value.widthPx)
    }

    @Test
    fun transparencyIsClampedToPercentageRange() {
        val settings = settings()
        settings.setTrackTransparencyPercent(-1)
        assertEquals(0, settings.trackStyle.value.transparencyPercent)
        settings.setTrackTransparencyPercent(101)
        assertEquals(100, settings.trackStyle.value.transparencyPercent)
        assertEquals(100, settings().trackStyle.value.transparencyPercent)
    }

    @Test
    fun transparencyControlsAlphaWithoutChangingRgb() {
        val color = 0xFF2878E0.toInt()
        assertEquals(color, TrackStyle(color = color).lineColorArgb)
        assertEquals(0x802878E0.toInt(), TrackStyle(transparencyPercent = 50, color = color).lineColorArgb)
        assertEquals(0x002878E0, TrackStyle(transparencyPercent = 100, color = color).lineColorArgb)
        assertEquals(0xBF2878E0.toInt(), TrackStyle(transparencyPercent = 25, color = color).lineColorArgb)
    }

    @Test
    fun importedColorAlphaDoesNotOverrideTransparencySetting() {
        val settings = settings()
        settings.setTrackTransparencyPercent(50)
        settings.setTrackColor(0x002878E0)
        assertEquals(0xFF2878E0.toInt(), settings.trackStyle.value.color)
        assertEquals(0x802878E0.toInt(), settings.trackStyle.value.lineColorArgb)
    }

    @Test
    fun trackAppearanceSurvivesBackupRoundTrip() {
        val source = settings()
        source.setTrackWidthPx(12)
        source.setTrackTransparencyPercent(65)
        source.setTrackColor(0xFF9755D9.toInt())
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, source.exportJson(), "[]", emptyList())
        val content = requireNotNull(BackupFormat.read(ByteArrayInputStream(out.toByteArray())))
        val restored = settings(MemoryPreferences())
        restored.importJson(requireNotNull(content.settings))
        assertEquals(source.trackStyle.value, restored.trackStyle.value)
        assertEquals(source.trackStyle.value.lineColorArgb, restored.trackStyle.value.lineColorArgb)
    }

    @Test
    fun restoreUpdatesExistingAppearanceImmediately() {
        val settings = settings()
        settings.importJson(
            JSONObject()
                .put("track_width_px", 4)
                .put("track_transparency_percent", 55)
                .put("track_color", 0xFF269E62.toInt())
        )
        assertEquals(TrackStyle(4, 55, 0xFF269E62.toInt()), settings.trackStyle.value)
        assertEquals(settings.trackStyle.value, settings().trackStyle.value)
    }

    @Test
    fun hrZonesFallbacksManualAgeEmpty() {
        val s = settings()
        assertTrue(s.hrZones().isEmpty())
        s.setAge(30)
        assertEquals(5, s.hrZones().size)
        assertEquals(185, s.hrZones().last().maxBpm) // 205.8 - 0.685*30 = 185, зона 100%
        s.setHrZonesManual("90,100,110,120,130,140,150,160,170,180")
        assertEquals(90, s.hrZones().first().minBpm)
        assertEquals(180, s.hrZones().last().maxBpm)
        s.setHrZonesManual(null)
        assertEquals(5, s.hrZones().size)
    }

    @Test
    fun importAcceptsValidDeviceAndZonesRejectsBadMac() {
        val s = settings()
        s.importJson(
            JSONObject()
                .put("device_address", "AA:BB:CC:DD:EE:FF")
                .put("device_name", "HR Strap")
                .put("hr_zones_manual", "90,100,110,120,130,140,150,160,170,180")
        )
        assertEquals("AA:BB:CC:DD:EE:FF", s.lastDeviceAddress)
        assertEquals(90, s.hrZones().first().minBpm)
        s.importJson(
            JSONObject().put("device_address", "not-a-mac").put("device_name", "X")
        )
        assertEquals(null, s.lastDeviceAddress)
    }

    @Test
    fun importClampsHostileSettingsToUiRanges() {
        val s = settings()
        s.importJson(
            JSONObject()
                .put("sensor_period_ms", Long.MAX_VALUE)
                .put("cadence_smoothing_sec", 999)
                .put("speed_smoothing_sec", -50)
                .put("voice_repeat_sec", 0)
                .put("voice_start_delay_sec", 99999)
                .put("age", 1000)
                .put("voice_faster_word", "x".repeat(500))
        )
        assertEquals(1000L, s.sensorPeriodMs.value)
        assertEquals(20, s.cadenceSmoothingSec.value)
        assertEquals(0, s.speedSmoothingSec.value)
        assertEquals(5, s.voiceRepeatSec.value)
        assertEquals(3600, s.voiceStartDelaySec.value)
        assertEquals(120, s.age.value)
        assertEquals(200, s.voiceFasterWord.value.length)
    }

    @Test
    fun recoverySettingsDefaultsAndImportClamp() {
        val s = settings()
        assertEquals(40, s.voiceOutOfZoneSec.value)
        assertEquals(10, s.voiceRecoverySec.value)
        s.importJson(
            JSONObject()
                .put("voice_out_of_zone_sec", 99999)
                .put("voice_recovery_sec", -5)
        )
        assertEquals(3600, s.voiceOutOfZoneSec.value)
        assertEquals(0, s.voiceRecoverySec.value)
        s.importJson(
            JSONObject()
                .put("voice_out_of_zone_sec", 25)
                .put("voice_recovery_sec", 3)
        )
        assertEquals(25, s.voiceOutOfZoneSec.value)
        assertEquals(3, s.voiceRecoverySec.value)
        assertEquals(25, s.voiceCoachConfig().outOfZoneSec)
        assertEquals(3, s.voiceCoachConfig().recoveryConfirmSec)
    }

    @Test
    fun restoreClampsOutOfRangeAppearanceValues() {
        val settings = settings()
        settings.importJson(
            JSONObject().put("track_width_px", 0).put("track_transparency_percent", 150)
                .put("map_dim_percent", 150)
        )
        assertEquals(1, settings.trackStyle.value.widthPx)
        assertEquals(100, settings.trackStyle.value.transparencyPercent)
        assertEquals(90, settings.mapDimPercent.value)
        assertEquals(1, settings.exportJson().getInt("track_width_px"))
        assertEquals(100, settings.exportJson().getInt("track_transparency_percent"))
    }

    @Test
    fun mapDimPercentPersistsAndRestores() {
        val settings = settings()
        assertEquals(35, settings.mapDimPercent.value)
        settings.setMapDimPercent(60)
        assertEquals(60, settings.exportJson().getInt("map_dim_percent"))
        settings.importJson(JSONObject().put("map_dim_percent", 20))
        assertEquals(20, settings.mapDimPercent.value)
        assertEquals(20, settings().mapDimPercent.value)
    }

    @Test
    fun olderBackupWithoutAppearanceKeepsCurrentTrackSettings() {
        val settings = settings()
        settings.setTrackWidthPx(6)
        settings.setTrackTransparencyPercent(20)
        settings.importJson(JSONObject().put("show_graphs", false))
        assertEquals(TrackStyle(6, 20), settings.trackStyle.value)
        assertEquals(false, settings.showGraphs.value)
    }

    @Test
    fun kilometerDefaultsPreservePaceAnnouncements() {
        assertEquals(KilometerAnnouncementConfig(), settings().kilometerAnnouncementConfig.value)
    }

    @Test
    fun kilometerOptionsAreIndependentAndPersisted() {
        val settings = settings()
        settings.setKmPaceEnabled(false)
        settings.setKmHrEnabled(true)
        settings.setKmDistanceEnabled(true)
        settings.setKmRecordsEnabled(true)
        assertEquals(KilometerAnnouncementConfig(false, true, true, true), settings.kilometerAnnouncementConfig.value)
        assertEquals(settings.kilometerAnnouncementConfig.value, settings().kilometerAnnouncementConfig.value)
    }

    @Test
    fun kilometerOptionsSurviveBackupAndUpdateFlows() {
        val source = settings()
        source.setKmPaceEnabled(false)
        source.setKmHrEnabled(true)
        source.setKmDistanceEnabled(true)
        source.setKmRecordsEnabled(true)
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, source.exportJson(), "[]", emptyList())
        val content = requireNotNull(BackupFormat.read(ByteArrayInputStream(out.toByteArray())))
        val restored = settings(MemoryPreferences())
        restored.importJson(requireNotNull(content.settings))
        assertEquals(source.kilometerAnnouncementConfig.value, restored.kilometerAnnouncementConfig.value)
    }

    @Test
    fun olderBackupKeepsCurrentKilometerOptions() {
        val settings = settings()
        settings.setKmHrEnabled(true)
        settings.importJson(JSONObject().put("voice_enabled", false))
        assertEquals(KilometerAnnouncementConfig(hrEnabled = true), settings.kilometerAnnouncementConfig.value)
    }

    @Test
    fun backupRestoresAllNewSettingsOverDifferentExistingValues() {
        for (mask in 0..15) {
            val source = settings(MemoryPreferences())
            val config = KilometerAnnouncementConfig(
                paceEnabled = mask and 1 != 0,
                hrEnabled = mask and 2 != 0,
                distanceEnabled = mask and 4 != 0,
                recordsEnabled = mask and 8 != 0
            )
            source.setKmPaceEnabled(config.paceEnabled)
            source.setKmHrEnabled(config.hrEnabled)
            source.setKmDistanceEnabled(config.distanceEnabled)
            source.setKmRecordsEnabled(config.recordsEnabled)
            source.setTrackWidthPx(12)
            source.setTrackTransparencyPercent(65)
            source.setTrackColor(0xFF9755D9.toInt())
            val out = ByteArrayOutputStream()
            BackupFormat.write(out, source.exportJson(), "[]", emptyList())
            val content = requireNotNull(BackupFormat.read(ByteArrayInputStream(out.toByteArray())))
            val destinationPrefs = MemoryPreferences()
            val restored = settings(destinationPrefs)
            restored.setKmPaceEnabled(!config.paceEnabled)
            restored.setKmHrEnabled(!config.hrEnabled)
            restored.setKmDistanceEnabled(!config.distanceEnabled)
            restored.setKmRecordsEnabled(!config.recordsEnabled)
            restored.setTrackWidthPx(3)
            restored.setTrackTransparencyPercent(100)
            restored.setTrackColor(0xFF2878E0.toInt())

            restored.importJson(requireNotNull(content.settings))

            assertEquals(config, restored.kilometerAnnouncementConfig.value)
            assertEquals(source.trackStyle.value, restored.trackStyle.value)
            assertEquals(source.trackStyle.value.lineColorArgb, restored.trackStyle.value.lineColorArgb)
            val reloaded = settings(destinationPrefs)
            assertEquals(config, reloaded.kilometerAnnouncementConfig.value)
            assertEquals(source.trackStyle.value, reloaded.trackStyle.value)
        }
    }

    @Test
    fun backupIncludesUntouchedDefaultsAndRestoresThemOverChangedSettings() {
        val source = settings(MemoryPreferences())
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, source.exportJson(), "[]", emptyList())
        val content = requireNotNull(BackupFormat.read(ByteArrayInputStream(out.toByteArray())))
        val exported = requireNotNull(content.settings)
        assertEquals(true, exported.getBoolean("km_pace_enabled"))
        assertEquals(false, exported.getBoolean("km_hr_enabled"))
        assertEquals(false, exported.getBoolean("km_distance_enabled"))
        assertEquals(false, exported.getBoolean("km_records_enabled"))
        assertEquals(8, exported.getInt("track_width_px"))
        assertEquals(0, exported.getInt("track_transparency_percent"))
        assertEquals(0xFFE5484D.toInt(), exported.getInt("track_color"))
        val destinationPrefs = MemoryPreferences()
        val restored = settings(destinationPrefs)
        restored.setKmPaceEnabled(false)
        restored.setKmHrEnabled(true)
        restored.setKmDistanceEnabled(true)
        restored.setKmRecordsEnabled(true)
        restored.setTrackWidthPx(20)
        restored.setTrackTransparencyPercent(100)
        restored.setTrackColor(0xFFFFFFFF.toInt())

        restored.importJson(exported)

        assertEquals(KilometerAnnouncementConfig(), restored.kilometerAnnouncementConfig.value)
        assertEquals(TrackStyle(), restored.trackStyle.value)
        val reloaded = settings(destinationPrefs)
        assertEquals(KilometerAnnouncementConfig(), reloaded.kilometerAnnouncementConfig.value)
        assertEquals(TrackStyle(), reloaded.trackStyle.value)
    }

    @Test
    fun backupRestoresUntouchedDefaultsOfOlderSettings() {
        val source = settings(MemoryPreferences())
        val targetPrefs = MemoryPreferences()
        val target = settings(targetPrefs)
        target.setVoiceEnabled(false)
        target.setKeepScreenOn(true)
        target.setShowHr(false)
        target.setShowCadence(false)
        target.setShowSpeed(false)
        target.setShowPace(false)
        target.setShowGraphs(false)
        target.setAge(42)
        target.setSpeedSmoothingSec(30)
        target.setCadenceSmoothingSec(10)
        target.setSensorPeriodMs(500)
        target.setAutoPauseEnabled(false)
        target.setMetronomeEnabled(false)
        target.setVoiceCountdownEnabled(false)
        target.setVoiceFasterWord("другой текст")
        target.setVoiceStartDelaySec(5)
        target.setVoiceRepeatSec(50)
        target.setVoiceValueDelaySec(5)
        target.setVoiceTargetDelaySec(5)
        target.importJson(source.exportJson())
        val reloaded = settings(targetPrefs).exportJson()
        val expected = source.exportJson()
        assertEquals(56, expected.length())
        assertEquals(true, target.voiceEnabled.value)
        assertEquals(false, target.keepScreenOn.value)
        assertEquals(0, target.age.value)
        assertEquals(1000L, target.sensorPeriodMs.value)
        for (key in expected.keys()) assertEquals(key, expected.get(key), reloaded.get(key))
    }

    @Test
    fun invalidLateSettingDoesNotApplyEarlierSettings() {
        val target = settings()
        val before = target.exportJson().toString()
        val invalid = JSONObject().put("keep_screen_on", true).put("track_color", "invalid")
        assertEquals(false, target.validateJson(invalid))
        assertEquals(true, runCatching { target.importJson(invalid) }.isFailure)
        assertEquals(before, target.exportJson().toString())
        assertEquals(before, settings().exportJson().toString())
    }

    @Test
    fun failedPreferencesCommitRestoresOriginalValues() {
        val target = settings()
        val before = target.exportJson().toString()
        prefs.commitsToFail = 1
        assertEquals(true, runCatching { target.importJson(JSONObject().put("voice_enabled", false)) }.isFailure)
        assertEquals(before, target.exportJson().toString())
        assertEquals(before, settings().exportJson().toString())
    }

    @Test
    fun gpxExportOptionsArePersistedAndRestored() {
        val preferences = MemoryPreferences()
        val settings = settings(preferences)
        assertEquals(GpxExportOptions(), settings.gpxExportOptions())
        settings.setGpxExportHr(false)
        settings.setGpxExportCadence(false)
        settings.setGpxExportTemperature(false)
        settings.setGpxExportAltitude(false)
        settings.setGpxExportSpeed(false)
        val expected = GpxExportOptions(
            hr = false, cadence = false, temperature = false, altitude = false, speed = false
        )
        assertEquals(expected, settings.gpxExportOptions())
        assertEquals(expected, settings(preferences).gpxExportOptions())
    }

    @Test
    fun volumeDefaultsPreserveExistingLoudness() {
        val settings = settings()
        assertEquals(listOf(100, 100, 100, 100), volumes(settings))
        val json = settings.exportJson()
        for (key in volumeKeys) assertEquals(100, json.getInt(key))
    }

    @Test
    fun volumeControlsAreIndependentAndPersisted() {
        val settings = settings()
        settings.setVoiceGuidanceVolumePercent(15)
        assertEquals(listOf(15, 100, 100, 100), volumes(settings))
        settings.setVoiceKilometerVolumePercent(35)
        assertEquals(listOf(15, 35, 100, 100), volumes(settings))
        settings.setVoiceOtherVolumePercent(65)
        assertEquals(listOf(15, 35, 65, 100), volumes(settings))
        settings.setMetronomeVolumePercent(0)
        assertEquals(listOf(15, 35, 65, 0), volumes(settings))
        assertEquals(volumes(settings), volumes(settings()))
        assertEquals(true, settings.voiceEnabled.value)
        assertEquals(true, settings.metronomeEnabled.value)
    }

    @Test
    fun volumeSettersClampToPercentageRange() {
        val settings = settings()
        val setters = listOf<(Int) -> Unit>(
            settings::setVoiceGuidanceVolumePercent, settings::setVoiceKilometerVolumePercent,
            settings::setVoiceOtherVolumePercent, settings::setMetronomeVolumePercent
        )
        for ((index, setter) in setters.withIndex()) {
            setter(-1)
            assertEquals(0, volumes(settings)[index])
            assertEquals(0, volumes(settings())[index])
            setter(101)
            assertEquals(100, volumes(settings)[index])
            assertEquals(100, volumes(settings())[index])
        }
    }

    @Test
    fun importedVolumesAreClampedAndPersisted() {
        val settings = settings()
        settings.importJson(JSONObject().apply {
            volumeKeys.forEachIndexed { index, key -> put(key, if (index % 2 == 0) -10 else 120) }
        })
        assertEquals(listOf(0, 100, 0, 100), volumes(settings))
        assertEquals(volumes(settings), volumes(settings()))
    }

    @Test
    fun backupIncludesDefaultVolumesAndRestoresThemOverChangedValues() {
        val source = settings(MemoryPreferences())
        val out = ByteArrayOutputStream()
        BackupFormat.write(out, source.exportJson(), "[]", emptyList())
        val content = requireNotNull(BackupFormat.read(ByteArrayInputStream(out.toByteArray())))
        val destination = settings()
        destination.setVoiceGuidanceVolumePercent(0)
        destination.setVoiceKilometerVolumePercent(20)
        destination.setVoiceOtherVolumePercent(40)
        destination.setMetronomeVolumePercent(60)
        destination.importJson(requireNotNull(content.settings))
        assertEquals(listOf(100, 100, 100, 100), volumes(destination))
        assertEquals(volumes(destination), volumes(settings()))
    }

    @Test
    fun olderBackupWithoutVolumesKeepsCurrentVolumes() {
        val settings = settings()
        settings.setVoiceGuidanceVolumePercent(0)
        settings.setVoiceKilometerVolumePercent(30)
        settings.setVoiceOtherVolumePercent(70)
        settings.setMetronomeVolumePercent(100)
        settings.importJson(JSONObject().put("voice_enabled", false))
        assertEquals(listOf(0, 30, 70, 100), volumes(settings))
        assertEquals(volumes(settings), volumes(settings()))
        assertEquals(false, settings.voiceEnabled.value)
    }

    @Test
    fun invalidVolumeRejectsImportWithoutChangingAnySetting() {
        val settings = settings()
        val before = settings.exportJson().toString()
        val invalid = JSONObject().put("voice_guidance_volume_percent", 0).put("metronome_volume_percent", "invalid")
        assertEquals(false, settings.validateJson(invalid))
        assertEquals(true, runCatching { settings.importJson(invalid) }.isFailure)
        assertEquals(before, settings.exportJson().toString())
        assertEquals(before, settings().exportJson().toString())
    }

    @Test
    fun failedVolumeCommitRestoresPreferencesAndFlows() {
        val settings = settings()
        settings.setVoiceGuidanceVolumePercent(10)
        settings.setVoiceKilometerVolumePercent(20)
        settings.setVoiceOtherVolumePercent(30)
        settings.setMetronomeVolumePercent(40)
        prefs.commitsToFail = 1
        assertEquals(true, runCatching {
            settings.importJson(JSONObject().apply { volumeKeys.forEach { put(it, 0) } })
        }.isFailure)
        assertEquals(listOf(10, 20, 30, 40), volumes(settings))
        assertEquals(volumes(settings), volumes(settings()))
    }

    private fun volumes(settings: AppSettings) = listOf(
        settings.voiceGuidanceVolumePercent.value, settings.voiceKilometerVolumePercent.value,
        settings.voiceOtherVolumePercent.value, settings.metronomeVolumePercent.value
    )

    private val volumeKeys = listOf(
        "voice_guidance_volume_percent", "voice_kilometer_volume_percent",
        "voice_other_volume_percent", "metronome_volume_percent"
    )

    class MemoryPreferences : SharedPreferences {
        var commitsToFail = 0
        private val values = mutableMapOf<String, Any>()
        override fun getAll(): Map<String, *> = values.toMap()
        override fun getString(key: String, defValue: String?): String? = values[key] as? String ?: defValue
        override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? = defValues
        override fun getInt(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
        override fun contains(key: String): Boolean = key in values
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private var clear = false
            override fun putString(key: String, value: String?) = apply { pending[key] = value }
            override fun putStringSet(key: String, value: Set<String>?) = apply { pending[key] = value }
            override fun putInt(key: String, value: Int) = apply { pending[key] = value }
            override fun putLong(key: String, value: Long) = apply { pending[key] = value }
            override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
            override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
            override fun remove(key: String) = apply { pending[key] = null }
            override fun clear() = apply { clear = true }
            override fun commit(): Boolean {
                if (clear) values.clear()
                for ((key, value) in pending) {
                    if (value == null) values.remove(key) else values[key] = value
                }
                if (commitsToFail > 0) {
                    commitsToFail--
                    return false
                }
                return true
            }
            override fun apply() { commit() }
        }
    }
}
