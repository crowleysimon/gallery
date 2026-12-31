package com.crowleysimon.gallery

import android.net.Uri
import com.crowleysimon.gallery.data.AccessChecker
import com.crowleysimon.gallery.data.GalleryDatabase
import com.crowleysimon.gallery.testing.FakeVideoPlayerFactory
import com.crowleysimon.gallery.testing.FlowTestConfig
import com.crowleysimon.gallery.testing.FlowTestLibrary
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.TestAppDataStore
import com.crowleysimon.gallery.testing.robots.external.ExternalViewRobot
import com.crowleysimon.gallery.ui.screens.viewer.VideoPlayerFactory
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w360dp-h800dp")
class ExternalViewActivityTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    @get:Rule(order = 2)
    val external = ExternalViewRobot()

    @Inject lateinit var videoPlayerFactory: VideoPlayerFactory
    @Inject lateinit var database: GalleryDatabase
    @Inject lateinit var applicationStore: TestAppDataStore

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).denyPermissions(*AccessChecker.permissions)
        FlowTestConfig.permissionAsked = false
        FlowTestLibrary.reset(emptyList())
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) database.close()
        if (::applicationStore.isInitialized) applicationStore.close()
        FlowTestConfig.reset()
        FlowTestLibrary.reset()
    }

    @Test
    fun actionViewImageOpensViewerDirectlyEvenWithoutMediaPermissionAndBackFinishes() {
        val uri = Uri.parse("content://com.crowleysimon.files.fileprovider/files/sunset.jpg")
        external.launchView(uri, "image/jpeg") { viewer ->
            viewer.awaitViewerRoot()
            viewer.assertViewerDisplayed("sunset.jpg")
            viewer.backFinishesExternalView()
        }
    }

    @Test
    fun actionViewVideoOpensViewerAndAutoplaysExternalUri() {
        val uri = Uri.parse("content://com.crowleysimon.files.fileprovider/files/clip.mp4")
        external.launchView(uri, "video/mp4") { viewer ->
            viewer.awaitFileName("clip.mp4")
            viewer.assertViewerDisplayed("clip.mp4")

            val fakeFactory = videoPlayerFactory as FakeVideoPlayerFactory
            val player = fakeFactory.latest
            assertEquals(uri.toString(), player?.mediaUri)
            assertTrue(player?.state?.value?.isPlaying == true)
        }
    }

    @Test
    fun actionViewWithNullUriFallsBackToNormalGalleryRoot() {
        external.launchMissingData { viewer ->
            viewer.awaitPermissionScreen()
            viewer.assertNoViewer()
        }
    }

    @Test
    fun onNewIntentWithActionViewNavigatesToNewExternalUri() {
        val firstUri = Uri.parse("content://com.crowleysimon.files.fileprovider/files/first.jpg")
        val secondUri = Uri.parse("content://com.crowleysimon.files.fileprovider/files/second.jpg")
        external.launchForNewIntent(
            initialUri = firstUri,
            initialMimeType = "image/jpeg",
        ) { viewer ->
            viewer.awaitFileName("first.jpg")
            viewer.receiveNewIntent(secondUri, "image/jpeg")
            viewer.awaitFileName("second.jpg")
            viewer.assertViewerDisplayed("second.jpg")
        }
    }
}
