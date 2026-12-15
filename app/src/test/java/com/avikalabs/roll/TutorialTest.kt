package com.avikalabs.roll

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.avikalabs.roll.data.local.RollDatabase
import com.avikalabs.roll.data.local.RollPreferences
import com.avikalabs.roll.data.model.WallpaperItem
import com.avikalabs.roll.data.model.WallpaperTarget
import com.avikalabs.roll.data.repository.RollRepository
import com.avikalabs.roll.ui.RollViewModel
import com.avikalabs.roll.ui.theme.RollTheme
import com.avikalabs.roll.ui.tutorial.LocalTutorialState
import com.avikalabs.roll.ui.tutorial.TutorialState
import com.avikalabs.roll.ui.tutorial.TutorialTargetRegistrar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TutorialTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var app: Application
    private lateinit var repository: RollRepository
    private lateinit var preferences: RollPreferences

    @Before
    fun setup() {
        runBlocking {
            context = ApplicationProvider.getApplicationContext()
            app = ApplicationProvider.getApplicationContext()
            val dao = RollDatabase.getInstance(context).rollDao()
            dao.clearItemsByTarget(WallpaperTarget.HOME)
            dao.clearItemsByTarget(WallpaperTarget.LOCK)
            repository = RollRepository.getInstance(context)
            preferences = RollPreferences(context)
            repository.resetTutorials()
        }
    }

    @Test
    fun `The first launch shows the picker_empty tips`() {
        runBlocking {
            repository.resetTutorials()
            val viewModel = RollViewModel(app)
            val tutorialState = TutorialState()
            TutorialTargetRegistrar.state = tutorialState

            composeTestRule.setContent {
                val uiState by viewModel.uiState.collectAsState()
                CompositionLocalProvider(LocalTutorialState provides tutorialState) {
                    RollTheme {
                        MainAppContent(
                            uiState = uiState,
                            viewModel = viewModel,
                            tutorialState = tutorialState
                        )
                    }
                }
            }

            composeTestRule.waitForIdle()
            assertEquals("picker_empty", tutorialState.currentTipSet?.id)
            composeTestRule.onNodeWithTag("coach_mark_overlay").assertExists()
            composeTestRule.onNodeWithText(context.getString(R.string.tutorial_picker_empty_target_toggle)).assertExists()
        }
    }

    @Test
    fun `After Got it that tip set does not show again even after the activity is recreated`() {
        runBlocking {
            repository.resetTutorials()

            val scenario = ActivityScenario.launch(MainActivity::class.java)
            scenario.onActivity {
                assertTrue(preferences.getFinishedTipSetsSync().isEmpty())
            }

            // User finishes tip set (e.g. clicking Got it)
            repository.markTipSetFinished("picker_empty")

            // Recreate activity
            scenario.recreate()
            scenario.onActivity {
                val finished = preferences.getFinishedTipSetsSync()
                assertTrue(finished.contains("picker_empty"))
            }

            val viewModel = RollViewModel(app)
            val tutorialState = TutorialState()
            TutorialTargetRegistrar.state = tutorialState

            composeTestRule.setContent {
                val uiState by viewModel.uiState.collectAsState()
                CompositionLocalProvider(LocalTutorialState provides tutorialState) {
                    RollTheme {
                        MainAppContent(
                            uiState = uiState,
                            viewModel = viewModel,
                            tutorialState = tutorialState
                        )
                    }
                }
            }

            composeTestRule.waitForIdle()
            assertNotEquals("picker_empty", tutorialState.currentTipSet?.id)
            composeTestRule.onNodeWithTag("coach_mark_overlay").assertDoesNotExist()
            scenario.close()
        }
    }

    @Test
    fun `Never show tips again stops tips on every screen`() {
        runBlocking {
            repository.setTutorialsDisabled(true)
            val viewModel = RollViewModel(app)
            val tutorialState = TutorialState()
            TutorialTargetRegistrar.state = tutorialState

            composeTestRule.setContent {
                val uiState by viewModel.uiState.collectAsState()
                CompositionLocalProvider(LocalTutorialState provides tutorialState) {
                    RollTheme {
                        MainAppContent(
                            uiState = uiState,
                            viewModel = viewModel,
                            tutorialState = tutorialState
                        )
                    }
                }
            }

            composeTestRule.waitForIdle()
            assertNull(tutorialState.currentTipSet)
            composeTestRule.onNodeWithTag("coach_mark_overlay").assertDoesNotExist()
        }
    }

    @Test
    fun `Show tips again brings them back`() {
        runBlocking {
            repository.markTipSetFinished("picker_empty")
            repository.setTutorialsDisabled(true)
        }
        assertTrue(preferences.isTutorialDisabledSync())
        assertTrue(preferences.getFinishedTipSetsSync().contains("picker_empty"))

        val viewModel = RollViewModel(app)
        viewModel.resetTutorials()

        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (!preferences.isTutorialDisabledSync() &&
                preferences.getFinishedTipSetsSync().isEmpty() &&
                viewModel.bannerMessage.value != null
            ) {
                break
            }
            Thread.sleep(20)
        }

        assertFalse(preferences.isTutorialDisabledSync())
        assertTrue(preferences.getFinishedTipSetsSync().isEmpty())
        assertEquals(context.getString(R.string.settings_tips_will_show_again), viewModel.bannerMessage.value)

        val tutorialState = TutorialState()
        TutorialTargetRegistrar.state = tutorialState
        composeTestRule.setContent {
            val uiState by viewModel.uiState.collectAsState()
            CompositionLocalProvider(LocalTutorialState provides tutorialState) {
                RollTheme {
                    MainAppContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        tutorialState = tutorialState
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        assertEquals("picker_empty", tutorialState.currentTipSet?.id)
        composeTestRule.onNodeWithTag("coach_mark_overlay").assertExists()
    }

    @Test
    fun `The overlay does not appear while the add-photo sheet or the Roll set dialog is open`() {
        runBlocking {
            repository.resetTutorials()
            val viewModel = RollViewModel(app)
            val tutorialState = TutorialState()
            TutorialTargetRegistrar.state = tutorialState

            // Dialog is open
            tutorialState.isDialogActive = true

            composeTestRule.setContent {
                val uiState by viewModel.uiState.collectAsState()
                CompositionLocalProvider(LocalTutorialState provides tutorialState) {
                    RollTheme {
                        MainAppContent(
                            uiState = uiState,
                            viewModel = viewModel,
                            tutorialState = tutorialState
                        )
                    }
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("coach_mark_overlay").assertDoesNotExist()
        }
    }

    @Test
    fun `picker_lock shows for everyone on the Lock tab`() {
        runBlocking {
            repository.resetTutorials()
            val viewModel = RollViewModel(app)
            viewModel.setActiveTarget(WallpaperTarget.LOCK)
            val tutorialState = TutorialState()
            TutorialTargetRegistrar.state = tutorialState

            composeTestRule.setContent {
                val uiState by viewModel.uiState.collectAsState()
                CompositionLocalProvider(LocalTutorialState provides tutorialState) {
                    RollTheme {
                        MainAppContent(
                            uiState = uiState,
                            viewModel = viewModel,
                            tutorialState = tutorialState
                        )
                    }
                }
            }

            composeTestRule.waitForIdle()
            assertEquals("picker_lock", tutorialState.currentTipSet?.id)
            composeTestRule.onNodeWithTag("coach_mark_overlay").assertExists()
            composeTestRule.onNodeWithText(context.getString(R.string.tutorial_picker_lock_live_wallpaper)).assertExists()
        }
    }

    @Test
    fun `cold start with existing photos and finished tip sets never shows tutorial overlay`() {
        runBlocking {
            // finished_tip_sets already contains "picker_empty" and "picker_photos" in DataStore
            preferences.markTipSetFinished("picker_empty")
            preferences.markTipSetFinished("picker_photos")

            // and photos exist in the database
            val item1 = WallpaperItem(
                id = "cold_start_item_1",
                uri = "content://media/cold1",
                target = WallpaperTarget.HOME,
                durationSeconds = 60,
                sortIndex = 0
            )
            val dao = RollDatabase.getInstance(context).rollDao()
            dao.insertItem(item1)

            // Create a fresh ViewModel and activity
            val scenario = ActivityScenario.launch(MainActivity::class.java)

            scenario.onActivity {
                val finished = preferences.getFinishedTipSetsSync()
                assertTrue(finished.contains("picker_empty"))
                assertTrue(finished.contains("picker_photos"))
            }

            val freshViewModel = RollViewModel(app)
            val tutorialState = TutorialState()
            TutorialTargetRegistrar.state = tutorialState

            composeTestRule.setContent {
                val uiState by freshViewModel.uiState.collectAsState()
                CompositionLocalProvider(LocalTutorialState provides tutorialState) {
                    RollTheme {
                        MainAppContent(
                            uiState = uiState,
                            viewModel = freshViewModel,
                            tutorialState = tutorialState
                        )
                    }
                }
            }

            composeTestRule.waitForIdle()
            // verify no tutorial overlay ever appears
            assertNull(tutorialState.currentTipSet)
            composeTestRule.onNodeWithTag("coach_mark_overlay").assertDoesNotExist()
            scenario.close()
        }
    }
}
