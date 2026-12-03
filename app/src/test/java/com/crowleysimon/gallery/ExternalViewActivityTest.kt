package com.crowleysimon.gallery

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.gallery.data.AccessChecker
import com.crowleysimon.gallery.data.GalleryDatabase
import com.crowleysimon.gallery.testing.FakeVideoPlayerFactory
import com.crowleysimon.gallery.testing.FlowTestConfig
import com.crowleysimon.gallery.testing.FlowTestLibrary
import com.crowleysimon.gallery.testing.MainDispatcherRule
import com.crowleysimon.gallery.testing.TestAppDataStore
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
import org.robolectric.Robolectric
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
    val composeRule = createEmptyComposeRule()

    @Inject
    lateinit var videoPlayerFactory: VideoPlayerFactory

    @Inject
    lateinit var database: GalleryDatabase

    @Inject
    lateinit var applicationStore: TestAppDataStore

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
        val intent = Intent(
            ApplicationProvider.getApplicationContext(),
            MainActivity::class.java,
        ).apply {
            action = Intent.ACTION_VIEW
            setDataAndType(uri, "image/jpeg")
        }

        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodes(hasTestTag("viewer-root")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("viewer-root").assertIsDisplayed()
            composeRule.onNodeWithText("sunset.jpg").assertIsDisplayed()

            scenario.onActivity { activity ->
                activity.onBackPressedDispatcher.onBackPressed()
                assertTrue(activity.isFinishing)
            }
        }
    }

    @Test
    fun actionViewVideoOpensViewerAndAutoplaysExternalUri() {
        val uri = Uri.parse("content://com.crowleysimon.files.fileprovider/files/clip.mp4")
        val intent = Intent(
            ApplicationProvider.getApplicationContext(),
            MainActivity::class.java,
        ).apply {
            action = Intent.ACTION_VIEW
            setDataAndType(uri, "video/mp4")
        }

        ActivityScenario.launch<MainActivity>(intent).use {
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodes(hasText("clip.mp4")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("viewer-root").assertIsDisplayed()
            composeRule.onNodeWithText("clip.mp4").assertIsDisplayed()

            val fakeFactory = videoPlayerFactory as FakeVideoPlayerFactory
            val player = fakeFactory.latest
            assertEquals(uri.toString(), player?.mediaUri)
            assertTrue(player?.state?.value?.isPlaying == true)
        }
    }

    @Test
    fun actionViewWithNullUriFallsBackToNormalGalleryRoot() {
        val intent = Intent(
            ApplicationProvider.getApplicationContext(),
            MainActivity::class.java,
        ).apply {
            action = Intent.ACTION_VIEW
        }

        ActivityScenario.launch<MainActivity>(intent).use {
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodes(hasTestTag("permission-screen"))
                    .fetchSemanticsNodes()
                    .isNotEmpty()
            }
            composeRule.onNodeWithTag("viewer-root").assertDoesNotExist()
        }
    }

    @Test
    fun onNewIntentWithActionViewNavigatesToNewExternalUri() {
        val firstUri = Uri.parse("content://com.crowleysimon.files.fileprovider/files/first.jpg")
        val secondUri = Uri.parse("content://com.crowleysimon.files.fileprovider/files/second.jpg")
        val initialIntent = Intent(
            ApplicationProvider.getApplicationContext(),
            MainActivity::class.java,
        ).apply {
            action = Intent.ACTION_VIEW
            setDataAndType(firstUri, "image/jpeg")
        }

        val controller = Robolectric.buildActivity(MainActivity::class.java, initialIntent).setup()
        try {
            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodes(hasText("first.jpg")).fetchSemanticsNodes().isNotEmpty()
            }

            val nextIntent = Intent(Intent.ACTION_VIEW).setDataAndType(secondUri, "image/jpeg")
            composeRule.runOnUiThread {
                controller.newIntent(nextIntent)
            }

            composeRule.waitUntil(timeoutMillis = 5_000) {
                composeRule.onAllNodes(hasText("second.jpg")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("second.jpg").assertIsDisplayed()
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
