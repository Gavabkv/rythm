package com.example.pulse

import android.content.ContextWrapper
import com.example.pulse.workout.Goal
import com.example.pulse.workout.Interval
import com.example.pulse.workout.Workout
import com.example.pulse.workout.WorkoutBlock
import com.example.pulse.workout.WorkoutRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class WorkoutRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun repo(): WorkoutRepository {
        val context = object : ContextWrapper(null) {
            override fun getFilesDir(): File = tmp.root
        }
        return WorkoutRepository(context)
    }

    @Test
    fun exportImportRoundTrip() {
        val repo = repo()
        val workout = Workout(
            "id1",
            "Моя тренировка",
            listOf(WorkoutBlock(3, listOf(Interval("i1", "Бег", 60, Goal.Speed(8f, 10f)))))
        )
        repo.save(workout)
        val text = repo.exportJson()

        assertTrue(repo.importJson("[]"))
        assertTrue(repo.workouts.value.isEmpty())

        assertTrue(repo.importJson(text))
        assertTrue(repo.workouts.value.contains(workout))
    }

    @Test
    fun corruptPlansFileIsBackedUpAndReplacedWithSample() {
        File(tmp.root, "workouts.json").writeText("{broken")
        val repo = repo()
        assertTrue(File(tmp.root, "workouts.json.bak").isFile)
        assertEquals("{broken", File(tmp.root, "workouts.json.bak").readText())
        assertEquals(1, repo.workouts.value.size)
        assertTrue(File(tmp.root, "workouts.json").readText().contains("Интервальная тренировка"))
    }

    @Test
    fun failedBackupCopyLeavesCorruptFileUntouched() {
        File(tmp.root, "workouts.json").writeText("{broken")
        val bakDir = File(tmp.root, "workouts.json.bak")
        bakDir.mkdirs()
        File(bakDir, "keep.txt").writeText("x")
        val repo = repo()
        assertEquals(1, repo.workouts.value.size)
        assertEquals("{broken", File(tmp.root, "workouts.json").readText())
    }

    @Test
    fun awaitPersistedWaitsForDiskWrite() = runBlocking {
        val repo = repo()
        repo.save(Workout("idX", "Долговечная", listOf(WorkoutBlock(1, listOf(Interval("iX", "Бег", 60, null))))))
        repo.awaitPersisted()
        val text = File(tmp.root, "workouts.json").readText()
        assertTrue(text.contains("Долговечная"))
    }

    @Test
    fun importRejectsInvalidJson() {
        val repo = repo()
        val before = repo.workouts.value
        assertFalse(repo.importJson("{broken"))
        assertFalse(repo.importJson("""[{"name":"без id"}]"""))
        assertEquals(before, repo.workouts.value)
    }

    @Test
    fun exportedPlanImportsAsCopyWithNewId() {
        val repo = repo()
        val workout = Workout(
            "id1",
            "Интервалы 8х400",
            listOf(WorkoutBlock(4, listOf(Interval("i1", "Бег", 60, Goal.HeartRate(120, 150)))))
        )
        val file = repo.exportWorkoutJson(workout)

        assertEquals(listOf("Интервалы 8х400"), repo.importWorkoutsJson(file))

        val imported = repo.workouts.value.last()
        assertEquals("Интервалы 8х400", imported.name)
        assertFalse(imported.id == workout.id)
        assertEquals(workout.blocks, imported.blocks)
        // Повторный импорт того же файла добавляет ещё одну копию.
        assertEquals(listOf("Интервалы 8х400"), repo.importWorkoutsJson(file))
        assertEquals(2, repo.workouts.value.count { it.name == "Интервалы 8х400" })
    }

    @Test
    fun planImportAcceptsSingleObjectAndRejectsGarbage() {
        val repo = repo()
        val before = repo.workouts.value.size
        assertNull(repo.importWorkoutsJson("{broken"))
        assertEquals(before, repo.workouts.value.size)
        assertNull(repo.importWorkoutsJson("""{"id":"x","name":"Один блок","blocks":[]}"""))
    }

    @Test
    fun importRejectsSemanticallyInvalidPlans() {
        val repo = repo()
        val before = repo.workouts.value.size
        // Пустые интервалы.
        assertNull(repo.importWorkoutsJson("""{"id":"x","name":"Пустой","blocks":[{"repeat":1,"intervals":[]}]}"""))
        // repeat вне 1..99.
        assertNull(repo.importWorkoutsJson("""{"id":"x","name":"Повторы","blocks":[{"repeat":100,"intervals":[{"id":"i","name":"Бег","durationSeconds":60}]}]}"""))
        assertNull(repo.importWorkoutsJson("""{"id":"x","name":"Повторы0","blocks":[{"repeat":0,"intervals":[{"id":"i","name":"Бег","durationSeconds":60}]}]}"""))
        // Отрицательная длительность.
        assertNull(repo.importWorkoutsJson("""{"id":"x","name":"Минус","blocks":[{"repeat":1,"intervals":[{"id":"i","name":"Бег","durationSeconds":-5}]}]}"""))
        // Инвертированная пульсовая цель.
        assertNull(repo.importWorkoutsJson("""{"id":"x","name":"Цель","blocks":[{"repeat":1,"intervals":[{"id":"i","name":"Бег","goal":{"type":"hr","min":150,"max":120}}]}]}"""))
        // Скорость с бесконечной границей.
        assertNull(repo.importWorkoutsJson("""{"id":"x","name":"Скорость","blocks":[{"repeat":1,"intervals":[{"id":"i","name":"Бег","goal":{"type":"speed","min":1e999,"max":10}}]}]}"""))
        assertEquals(before, repo.workouts.value.size)
    }

    @Test
    fun failedSettingsCommitRestoresPlansOnDiskAndInMemory() {
        val repo = repo()
        val before = repo.exportJson()
        val diskBefore = File(tmp.root, "workouts.json").readText()
        assertFalse(repo.importJson("[]") { throw IOException("settings failure") })
        assertEquals(before, repo.exportJson())
        assertEquals(diskBefore, File(tmp.root, "workouts.json").readText())
        assertTrue(tmp.root.listFiles()!!.none { it.name.contains("rollback") || it.name.endsWith(".tmp") })
    }

    @Test
    fun concurrentChangesCannotOverwriteLatestImportedState() {
        val repo = repo()
        val pool = Executors.newFixedThreadPool(8)
        val done = CountDownLatch(100)
        try {
            for (i in 0 until 100) {
                pool.execute {
                    try {
                        repo.save(Workout("id$i", "Тренировка $i", listOf(WorkoutBlock(1, listOf(Interval("i$i", "Бег", 60, null))))))
                    } finally {
                        done.countDown()
                    }
                }
            }
            assertTrue(done.await(10, TimeUnit.SECONDS))
            val expected = repo.exportJson()
            assertTrue(repo.importJson(expected))
            assertEquals(101, repo().workouts.value.size)
            assertEquals(repo.workouts.value, repo().workouts.value)
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun failedDiskWriteDoesNotReplaceInMemoryPlans() {
        val repo = repo()
        val before = repo.workouts.value
        val file = File(tmp.root, "workouts.json")
        assertTrue(file.delete())
        assertTrue(file.mkdir())
        assertFalse(repo.importJson("[]"))
        assertEquals(before, repo.workouts.value)
    }
}