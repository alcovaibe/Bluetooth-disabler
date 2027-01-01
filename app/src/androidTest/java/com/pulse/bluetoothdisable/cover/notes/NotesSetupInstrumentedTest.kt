package com.pulse.bluetoothdisable.cover.notes

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotesSetupInstrumentedTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repository = LocalNotesRepository(context)
    private val manager = CoverModeManager(context)

    @Before fun before() {
        manager.resetToDefault()
        repository.clear()
    }

    @After fun after() {
        repository.clear()
        manager.resetToDefault()
    }

    private fun waitForEnabled(tag: String) {
        val ready = hasTestTag(tag) and isEnabled()
        val error = hasTestTag("notes_setup_storage_error")
        // Repository reads and encrypted writes run on Dispatchers.IO, outside the
        // Compose clock. Slow emulators need a wall-clock budget for that work.
        // A missing root during Activity startup is not a storage failure.
        compose.waitUntil(60_000) {
            compose.onAllNodes(ready or error)
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNodeWithTag("notes_setup_storage_error").assertDoesNotExist()
        compose.onNodeWithTag("notes_setup_loading").assertDoesNotExist()
        compose.onNodeWithTag(tag).assertIsEnabled()
    }

    @Test fun selectionUsesOnlyTextNotesAndNeverRepeatsTheAccessFragment() {
        val note = repository.save("Schedule", "   FRAG123 " + "x".repeat(90))
        val blank = repository.save("Title only", "")
        val task = repository.upsert(note.copy(id = "task", type = NoteType.CHECKLIST))
        assertEquals(setOf(note.id, blank.id, task.id), repository.notes().map { it.id }.toSet())
        ActivityScenario.launch(NotesCoverSetupActivity::class.java).use {
            waitForEnabled("notes_setup_add")
            compose.onNodeWithTag("notes_setup_list").assertExists()
            compose.onNodeWithTag("notes_setup_note_${task.id}").assertDoesNotExist()
            val advance = compose.onNodeWithTag("notes_setup_continue")
            advance.assertIsNotEnabled()
            compose.onNodeWithTag("notes_setup_note_${blank.id}").performScrollTo().performClick()
            advance.assertIsNotEnabled()
            compose.onNodeWithTag("notes_setup_note_${note.id}").performScrollTo().performClick()
            advance.performScrollTo().assertIsEnabled().performClick()
            val field = compose.onNodeWithTag("notes_setup_fragment")
            val save = compose.onNodeWithTag("notes_setup_save")
            save.assertIsNotEnabled()
            field.performScrollTo().performTextInputSelection(TextRange(0, 3))
            save.assertIsNotEnabled()
            field.performTextInputSelection(TextRange(0, NotesPolicy.MAX_SECRET_LENGTH + 1))
            save.assertIsNotEnabled()
            field.performTextInputSelection(TextRange(3, 10))
            save.assertIsEnabled()
            compose.onNode(hasText("FRAG123", substring = true) and !hasTestTag("notes_setup_fragment"))
                .assertDoesNotExist()
            compose.onNodeWithTag("notes_setup_save_cancel").performScrollTo().performClick()
            compose.onNodeWithTag("notes_setup_note_${note.id}").assertIsSelected()
            assertFalse(NotesAccessManager(context).hasRule())
            assertEquals(CoverMode.DEFAULT, manager.activeMode())
            assertEquals(3, repository.notes().size)
        }
    }

    @Test fun setupEditorSavesOnceAndEditingCanBeCancelledWithoutLosingBodyWhitespace() {
        ActivityScenario.launch(NotesCoverSetupActivity::class.java).use {
            waitForEnabled("notes_setup_add")
            compose.onNodeWithTag("notes_setup_add").performScrollTo().performClick()
            val save = compose.onNodeWithTag("notes_setup_editor_continue")
            save.assertIsNotEnabled()
            compose.onNodeWithTag("notes_setup_title").performScrollTo().performTextInput("Class")
            compose.onNodeWithTag("notes_setup_body").performScrollTo().performTextInput("  Lesson one  ")
            save.assertIsDisplayed().assertIsEnabled().performClick()
            waitForEnabled("notes_setup_continue")
            val note = repository.notes().single()
            assertEquals("Class", note.title)
            assertEquals("  Lesson one  ", note.body)
            compose.onNodeWithTag("notes_setup_note_${note.id}").assertIsSelected()
            compose.onNodeWithTag("notes_setup_edit_${note.id}").performScrollTo().performClick()
            compose.onNodeWithTag("notes_setup_body").performScrollTo().performTextReplacement("Ignore me")
            compose.onNodeWithTag("notes_setup_editor_cancel").performClick()
            compose.onNodeWithTag("notes_setup_editor").assertDoesNotExist()
            assertEquals(note, repository.notes().single())
            assertFalse(NotesAccessManager(context).hasRule())
        }
    }

    @Test fun generatorKeepsAllFourChoicesAndRequiresAnExplicitCount() {
        ActivityScenario.launch(NotesCoverSetupActivity::class.java).use {
            waitForEnabled("notes_setup_generate")
            val open = compose.onNodeWithTag("notes_setup_generate")
            open.performScrollTo().performClick()
            listOf(2, 5, 7, 10).forEach { count ->
                compose.onNodeWithTag("notes_setup_generate_$count").performScrollTo().assertIsDisplayed()
            }
            compose.onNodeWithTag("notes_setup_generator_cancel").performClick()
            assertEquals(0, repository.notes().size)
            open.performScrollTo().performClick()
            compose.onNodeWithTag("notes_setup_generate_2").performScrollTo().performClick()
            waitForEnabled("notes_setup_generate")
            assertEquals(2, repository.notes().size)
            compose.onNodeWithTag("notes_setup_continue").assertIsNotEnabled()
            assertFalse(NotesAccessManager(context).hasRule())
        }
    }
}
