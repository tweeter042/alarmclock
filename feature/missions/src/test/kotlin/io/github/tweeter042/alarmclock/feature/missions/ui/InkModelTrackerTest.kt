package io.github.tweeter042.alarmclock.feature.missions.ui

import io.github.tweeter042.alarmclock.feature.missions.platform.InkLanguage
import io.github.tweeter042.alarmclock.feature.missions.support.FakeHandwriting
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.InkModelStatus
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.InkModelTracker
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class InkModelTrackerTest {

    @Test
    fun refreshDownloadAndDelete() = runTest {
        val handwriting = FakeHandwriting(downloaded = mutableSetOf(InkLanguage.ENGLISH))
        val tracker = InkModelTracker(handwriting, this)
        assertEquals(InkModelStatus.CHECKING, tracker.status(InkLanguage.THAI))

        tracker.refreshAll()
        advanceUntilIdle()
        assertEquals(InkModelStatus.DOWNLOADED, tracker.status(InkLanguage.ENGLISH))
        assertEquals(InkModelStatus.NOT_DOWNLOADED, tracker.status(InkLanguage.THAI))

        tracker.download(InkLanguage.THAI)
        assertEquals(InkModelStatus.DOWNLOADING, tracker.status(InkLanguage.THAI))
        advanceUntilIdle()
        assertEquals(InkModelStatus.DOWNLOADED, tracker.status(InkLanguage.THAI))

        tracker.delete(InkLanguage.ENGLISH)
        advanceUntilIdle()
        assertEquals(InkModelStatus.NOT_DOWNLOADED, tracker.status(InkLanguage.ENGLISH))
    }

    @Test
    fun failuresEndInFailedNotInACrash() = runTest {
        val handwriting = FakeHandwriting().apply { failDownload = true }
        val tracker = InkModelTracker(handwriting, this)
        tracker.download(InkLanguage.ENGLISH)
        advanceUntilIdle()
        assertEquals(InkModelStatus.FAILED, tracker.status(InkLanguage.ENGLISH))
        handwriting.failDownload = false
        tracker.download(InkLanguage.ENGLISH)
        advanceUntilIdle()
        assertEquals(InkModelStatus.DOWNLOADED, tracker.status(InkLanguage.ENGLISH))
    }
}
