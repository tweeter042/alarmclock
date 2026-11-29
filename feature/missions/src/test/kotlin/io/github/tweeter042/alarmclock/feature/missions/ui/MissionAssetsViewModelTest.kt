package io.github.tweeter042.alarmclock.feature.missions.ui

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import io.github.tweeter042.alarmclock.core.model.entity.PhotoTarget
import io.github.tweeter042.alarmclock.core.model.entity.RegisteredCode
import io.github.tweeter042.alarmclock.feature.missions.platform.ScannedCode
import io.github.tweeter042.alarmclock.feature.missions.support.FakeMissionAssetRepository
import io.github.tweeter042.alarmclock.feature.missions.support.FakePhotoLabeler
import io.github.tweeter042.alarmclock.feature.missions.support.FakePhotoStore
import io.github.tweeter042.alarmclock.feature.missions.ui.assets.AssetMessage
import io.github.tweeter042.alarmclock.feature.missions.ui.assets.MissionAssetsViewModel
import io.github.tweeter042.alarmclock.feature.missions.ui.assets.PendingCode
import io.github.tweeter042.alarmclock.feature.missions.ui.assets.PhotoDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MissionAssetsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repo = FakeMissionAssetRepository(codes = listOf(RegisteredCode(id = 1, label = "Bathroom", value = "WAKE-1", format = 256)))
    private val labeler = FakePhotoLabeler()
    private val photos = FakePhotoStore()
    private val photo: Bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = MissionAssetsViewModel(repo, labeler, photos, clock = { 1_000L })

    @Test
    fun aNewCodeWaitsForItsNameAndIsSaved() = runTest(dispatcher) {
        val vm = viewModel()
        vm.messages.test {
            vm.onCodeScanned(ScannedCode(" 4006381333931 ", 32))
            advanceUntilIdle()
            assertEquals(PendingCode("4006381333931", 32), vm.pendingCode.value)
            // More frames with a code change nothing while it waits for a name.
            vm.onCodeScanned(ScannedCode("OTHER", 256))
            advanceUntilIdle()
            assertEquals("4006381333931", vm.pendingCode.value?.value)

            vm.saveCode("  Toothpaste ")
            advanceUntilIdle()
            assertEquals(AssetMessage.CodeSaved("Toothpaste"), awaitItem())
            assertNull(vm.pendingCode.value)
            val saved = repo.codes.value.last()
            assertEquals("Toothpaste", saved.label)
            assertEquals("4006381333931", saved.value)
            assertEquals(32, saved.format)
            assertEquals(1_000L, saved.createdAt)
        }
    }

    @Test
    fun aKnownCodeIsReportedOnceAsDuplicate() = runTest(dispatcher) {
        val vm = viewModel()
        vm.messages.test {
            vm.onCodeScanned(ScannedCode("WAKE-1", 256))
            vm.onCodeScanned(ScannedCode("WAKE-1", 256))
            advanceUntilIdle()
            assertEquals(AssetMessage.Duplicate(repo.codes.value.first()), awaitItem())
            expectNoEvents()
            assertNull(vm.pendingCode.value)
        }
    }

    @Test
    fun cancellingForgetsTheScannedCode() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onCodeScanned(ScannedCode("NEW", 256))
        advanceUntilIdle()
        vm.cancelCode()
        assertNull(vm.pendingCode.value)
        vm.saveCode("ignored")
        advanceUntilIdle()
        assertEquals(1, repo.codes.value.size)
    }

    @Test
    fun aPhotoIsLabelledNamedAndSavedWithItsFile() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onPhotoCaptured(photo)
        assertTrue(vm.photoDraft.value is PhotoDraft.Labeling)
        advanceUntilIdle()
        val ready = vm.photoDraft.value as PhotoDraft.Ready
        assertEquals(labeler.result, ready.labels)

        vm.messages.test {
            vm.savePhoto("Kettle")
            advanceUntilIdle()
            assertEquals(AssetMessage.ObjectSaved("Kettle"), awaitItem())
        }
        val target = repo.photos.value.single()
        assertEquals("Kettle", target.label)
        assertEquals(labeler.result, target.labels)
        assertTrue(target.imagePath in photos.files)
        assertNull(vm.photoDraft.value)
    }

    @Test
    fun photosWithoutLabelsOrWithErrorsCannotBeSaved() = runTest(dispatcher) {
        val vm = viewModel()
        labeler.result = emptyMap()
        vm.onPhotoCaptured(photo)
        advanceUntilIdle()
        assertTrue(vm.photoDraft.value is PhotoDraft.NothingFound)
        vm.savePhoto("Wall")
        advanceUntilIdle()
        assertTrue(repo.photos.value.isEmpty())

        labeler.failure = IllegalStateException("model missing")
        vm.onPhotoCaptured(photo)
        advanceUntilIdle()
        assertTrue(vm.photoDraft.value is PhotoDraft.Failed)
        vm.cancelPhoto()
        assertNull(vm.photoDraft.value)
    }

    @Test
    fun aFailedSaveRemovesTheOrphanedFile() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onPhotoCaptured(photo)
        advanceUntilIdle()
        repo.failWrites = true
        vm.messages.test {
            vm.savePhoto("Kettle")
            advanceUntilIdle()
            assertEquals(AssetMessage.SaveFailed, awaitItem())
        }
        assertTrue(photos.files.isEmpty())
        assertEquals(1, photos.deleted.size)
        assertTrue("the draft stays so the user can retry", vm.photoDraft.value is PhotoDraft.Ready)
    }

    @Test
    fun deletingAnObjectAlsoDeletesItsPhoto() = runTest(dispatcher) {
        val target = PhotoTarget(id = 9, label = "Sink", imagePath = "/photos/sink.jpg", labels = mapOf("Sink" to 0.9f))
        repo.photos.value = listOf(target)
        photos.files["/photos/sink.jpg"] = photo
        val vm = viewModel()
        vm.messages.test {
            vm.deletePhoto(target)
            advanceUntilIdle()
            assertEquals(AssetMessage.Deleted("Sink"), awaitItem())
            vm.deleteCode(repo.codes.value.first())
            advanceUntilIdle()
            assertEquals(AssetMessage.Deleted("Bathroom"), awaitItem())
        }
        assertTrue(repo.photos.value.isEmpty())
        assertEquals(listOf("/photos/sink.jpg"), photos.deleted)
        assertTrue(repo.codes.value.isEmpty())
    }
}
