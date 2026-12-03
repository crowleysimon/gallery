package com.crowleysimon.gallery.testing

import android.Manifest
import android.app.Activity
import android.os.SystemClock
import android.view.KeyEvent
import androidx.annotation.StringRes
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.gallery.MainActivity
import com.crowleysimon.gallery.data.AccessChecker
import com.crowleysimon.gallery.data.AccessState
import com.crowleysimon.gallery.data.DeleteCoordinator
import com.crowleysimon.gallery.data.DeleteResult
import com.crowleysimon.gallery.data.FavoriteDao
import com.crowleysimon.gallery.data.FavoriteEntity
import com.crowleysimon.gallery.data.GalleryDatabase
import com.crowleysimon.gallery.data.SettingsStore
import com.crowleysimon.gallery.domain.MediaItem
import dagger.hilt.android.testing.HiltAndroidRule
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** The access state a flow class boots with, applied before the activity exists. */
enum class FlowAccess(
    val permissionAsked: Boolean,
    val granted: List<String>,
) {
    NotRequested(permissionAsked = false, granted = emptyList()),
    Denied(permissionAsked = true, granted = emptyList()),
    Partial(
        permissionAsked = true,
        granted = listOf(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
    ),
    Full(
        permissionAsked = true,
        granted = listOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        ),
    ),
}

/**
 * Applies the pre-launch environment: permission grants, the stored
 * `permissionAsked` value and the fake library.
 *
 * This rule is deliberately OUTSIDE the Compose rule (order 2 vs 3). The
 * Compose rule starts `MainActivity` during rule application, before `@Before`
 * runs, so a grant performed in `@Before` would be too late: the activity's
 * first `onResume` would already have read "not requested" and shown the
 * onboarding screen. It is also outside so its `finally` teardown runs *after*
 * the Compose rule has destroyed the activity and every ViewModel.
 */
class FlowEnvironmentRule(
    private val access: FlowAccess,
    private val seed: List<MediaItem>,
    private val teardown: () -> Unit,
) : TestRule {
    override fun apply(base: Statement, description: Description): Statement =
        object : Statement() {
            override fun evaluate() {
                try {
                    val application = RuntimeEnvironment.getApplication()
                    FlowTestConfig.permissionAsked = access.permissionAsked
                    shadowOf(application).denyPermissions(*AccessChecker.permissions)
                    if (access.granted.isNotEmpty()) {
                        shadowOf(application).grantPermissions(*access.granted.toTypedArray())
                    }
                    FlowTestLibrary.reset(seed)
                    base.evaluate()
                } finally {
                    // Nested so a teardown failure (closed DB, cancelled store)
                    // can never leak this test's seed or permission flag into
                    // the next one.
                    try {
                        teardown()
                    } finally {
                        FlowTestConfig.reset()
                        FlowTestLibrary.reset()
                    }
                }
            }
        }
}

/**
 * Base for the layer-4 flow suite: the REAL `MainActivity`, the REAL Hilt graph,
 * real in-memory Room, a real DataStore on a unique file, and production
 * repositories/ViewModels. Only the device boundaries are faked:
 * `MediaStoreSource` (deterministic library), `MediaDeleter` (records the
 * request; the system dialog's answer is delivered through the real
 * `Activity.onActivityResult` path), `ExifReader`, and the media player.
 *
 * Keys go through [dispatchKey]/[held]/[burst] on the activity — the
 * interception point production uses. Compose's own key injection cannot
 * express a repeat count and never reaches `MainActivity.onKeyDown`. Use
 * [burst] for action keys (repeats must hit the same guard) and [held] only for
 * navigation keys.
 *
 * Each concrete class repeats `@HiltAndroidTest` + `@RunWith` + `@Config`
 * because Hilt checks the annotation on the concrete class and JUnit does not
 * inherit the runner/annotations.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class FlowTestBase(
    private val access: FlowAccess = FlowAccess.Full,
    private val seed: List<MediaItem> = FlowTestLibrary.defaultSeed(),
) {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    @get:Rule(order = 2)
    val environmentRule = FlowEnvironmentRule(access, seed) { teardownAfterActivity() }

    @get:Rule(order = 3)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var database: GalleryDatabase

    @Inject
    lateinit var favoriteDao: FavoriteDao

    @Inject
    lateinit var settings: SettingsStore

    @Inject
    lateinit var applicationStore: TestAppDataStore

    @Inject
    lateinit var mediaSource: FakeMediaStoreSource

    @Inject
    lateinit var mediaDeleter: FakeMediaDeleter

    @Inject
    lateinit var deleteCoordinator: DeleteCoordinator

    @Before
    fun injectGraph() {
        hiltRule.inject()
        // Every flow that reaches Delete gets a real IntentSender to launch;
        // the system dialog's answer is supplied by respondToDeleteConsent().
        mediaDeleter.sender = pendingActivitySender()
    }

    // ------------------------------------------------------------ lifecycle

    private val collectorJobs = mutableListOf<Job>()

    private fun teardownAfterActivity() {
        // The Compose rule (inner) has already destroyed the activity, so the
        // ViewModels have been cleared and the Room queries are finished.
        collectorJobs.forEach { it.cancel() }
        if (::database.isInitialized) database.close()
        if (::applicationStore.isInitialized) applicationStore.close()
    }

    // -------------------------------------------------------------- strings

    fun str(@StringRes id: Int): String = composeRule.activity.getString(id)

    // ----------------------------------------------------------------- keys

    /** One press through the real `Activity.dispatchKeyEvent` path. */
    fun key(keyCode: Int) {
        composeRule.runOnUiThread { composeRule.activity.dispatchKey(keyCode) }
        composeRule.waitForIdle()
    }

    /**
     * A held ACTION key delivered in a single frame: DOWN(0), DOWN(1) …
     * DOWN(repeats), UP — with no idle wait between events.
     *
     * Unlike [held], this does not let the first press navigate. A settled hold
     * hands the repeats to the destination screen, so an OK on the grid lands
     * in the viewer and the grid's guard is never re-entered. Bursting is what
     * proves the handler under the initial press actually rejects repeats.
     */
    fun burst(keyCode: Int, repeats: Int = 1) {
        composeRule.runOnUiThread {
            val activity = composeRule.activity
            for (repeat in 0..repeats) activity.dispatchKeyDown(keyCode, repeat)
            activity.dispatchKeyUp(keyCode, repeats)
        }
        composeRule.waitForIdle()
    }

    /**
     * A genuinely held DIRECTION key: DOWN(0), DOWN(1) … DOWN(repeats), then
     * UP. One event per frame, which is what a device produces.
     *
     * Only for navigation keys. Action keys must use [burst]: settling between
     * action repeats can navigate after the first press and deliver the rest to
     * the destination, hiding a missing guard.
     */
    fun held(keyCode: Int, repeats: Int = 3) {
        for (repeat in 0..repeats) {
            composeRule.runOnUiThread {
                composeRule.activity.dispatchKeyDown(keyCode, repeat)
            }
            composeRule.waitForIdle()
        }
        composeRule.runOnUiThread {
            composeRule.activity.dispatchKeyUp(keyCode, repeats)
        }
        composeRule.waitForIdle()
    }

    /** Back through the real `OnBackPressedDispatcher` Compose's BackHandler uses. */
    fun pressBack() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }

    // ----------------------------------------------------------------- waits

    /**
     * Waits for [text] to exist exactly once. [text] MUST be unique to the
     * destination screen: a condition already true where the user started is
     * not a wait at all. Each call site comments its origin screen.
     */
    fun awaitText(text: String, timeoutMillis: Long = 5_000) {
        composeRule.waitUntilExactlyOneExists(hasText(text), timeoutMillis)
    }

    fun awaitNoText(text: String, timeoutMillis: Long = 5_000) {
        composeRule.waitUntilDoesNotExist(hasText(text), timeoutMillis)
    }

    /** For header subtitles, which carry the family's two-space prefix. */
    fun awaitContains(text: String, timeoutMillis: Long = 5_000) {
        composeRule.waitUntilExactlyOneExists(hasText(text, substring = true), timeoutMillis)
    }

    fun awaitCount(count: Int, timeoutMillis: Long = 5_000) {
        awaitContains(
            if (count == 1) "1 item" else "$count items",
            timeoutMillis,
        )
    }

    // ------------------------------------------------------------ permissions

    fun grantFullAccess() {
        val application = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(application).grantPermissions(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
        )
        refreshAccess()
    }

    /**
     * What returning from system settings does: background and foreground the
     * activity so its `onResume` re-reads the live grants. (The method itself
     * is protected, so the lifecycle is driven the platform way.)
     */
    fun refreshAccess() {
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    /**
     * The live access state, using the same stored `permissionAsked` value the
     * production activity reads. It is not hard-coded: that flag distinguishes
     * honest first-run onboarding from the denied recovery screen.
     */
    fun currentAccess(): AccessState {
        val asked = runBlocking { settings.permissionAsked.first() }
        return AccessChecker.state(composeRule.activity, permissionAsked = asked)
    }

    /** The permissions the app most recently asked the system dialog for. */
    fun lastRequestedPermissions(): List<String> =
        shadowOf(composeRule.activity).lastRequestedPermission
            ?.requestedPermissions
            ?.toList()
            ?: emptyList()

    // -------------------------------------------------------------- database

    fun seedFavorite(uri: String, addedAtEpochSec: Long = 1_792_490_400L) {
        runBlocking { favoriteDao.upsert(FavoriteEntity(uri, addedAtEpochSec)) }
    }

    fun favoriteCount(): Int = runBlocking { favoriteDao.count() }

    /**
     * Subscribes to the REAL coordinator's result flow before a delete is
     * requested. Approving has to be proved by a [DeleteResult.Deleted] on this
     * flow: the grid refreshing because the fake provider row vanished is not
     * evidence that the approved consent wire works.
     *
     * The collector is cancelled in teardown.
     */
    fun recordDeleteResults(): MutableList<DeleteResult> {
        val results = CopyOnWriteArrayList<DeleteResult>()
        collectorJobs += CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).launch {
            deleteCoordinator.results.collect { results += it }
        }
        return results
    }

    // ------------------------------------------------------------- delete consent

    /**
     * The real activity launched the system consent contract (Robolectric
     * records the `IntentSender` request rather than showing a dialog). This
     * delivers the answer the dialog would return, through the same
     * `ComponentActivity.onActivityResult` path MainActivity's launcher
     * callback is registered on.
     *
     * `callOnActivityResult` is deprecated in newer Robolectric releases, but
     * it is the only public shadow entry point that dispatches by request code
     * (the replacement needs the original request Intent, which the
     * IntentSender contract never exposes here).
     */
    @Suppress("DEPRECATION")
    fun respondToDeleteConsent(approved: Boolean) {
        val request = composeRule.runOnIdle {
            shadowOf(composeRule.activity).lastIntentSenderRequest
        } ?: error("the delete consent launcher was never invoked")
        composeRule.runOnUiThread {
            shadowOf(composeRule.activity).callOnActivityResult(
                request.requestCode,
                if (approved) Activity.RESULT_OK else Activity.RESULT_CANCELED,
                null,
            )
        }
        composeRule.waitForIdle()
    }

    fun awaitDeleteConsentLaunched(timeoutMillis: Long = 5_000) {
        composeRule.waitUntil(timeoutMillis) {
            shadowOf(composeRule.activity).lastIntentSenderRequest != null
        }
    }

    // ----------------------------------------------------------------- helpers

    fun itemUri(index: Int): String = FlowTestLibrary.defaultSeed()[index].uri
}

// --------------------------------------------------------------- key dispatch

/**
 * Sends a key press through the REAL `Activity.dispatchKeyEvent` path, which is
 * where `MainActivity` intercepts Call/`*`/`#`. Compose's `performKeyInput`
 * never reaches that override and cannot express a repeat count.
 */
fun Activity.dispatchKey(keyCode: Int, repeatCount: Int = 0): Boolean {
    val consumed = dispatchKeyDown(keyCode, repeatCount)
    dispatchKeyUp(keyCode, repeatCount)
    return consumed
}

/** One ACTION_DOWN of a held key, returning whether the app consumed it. */
fun Activity.dispatchKeyDown(keyCode: Int, repeatCount: Int): Boolean {
    val downTime = SystemClock.uptimeMillis()
    return dispatchKeyEvent(
        KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, repeatCount),
    )
}

/** The ACTION_UP that ends a held key. */
fun Activity.dispatchKeyUp(keyCode: Int, repeatCount: Int) {
    val downTime = SystemClock.uptimeMillis()
    dispatchKeyEvent(
        KeyEvent(downTime, downTime, KeyEvent.ACTION_UP, keyCode, repeatCount),
    )
}

private fun pendingActivitySender(): android.content.IntentSender =
    android.app.PendingIntent.getActivity(
        RuntimeEnvironment.getApplication(),
        0,
        android.content.Intent(RuntimeEnvironment.getApplication(), MainActivity::class.java),
        android.app.PendingIntent.FLAG_IMMUTABLE,
    ).intentSender
