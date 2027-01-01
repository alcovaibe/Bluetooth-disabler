package com.pulse.bluetoothdisable.cover.notes

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextRange
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeManager
import org.junit.Assert.assertEquals
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

@RunWith(AndroidJUnit4::class)
class NotesSetupInstrumentedTest {
    private val compose = createAndroidComposeRule<NotesCoverSetupActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repository = LocalNotesRepository(context)
    private val manager = CoverModeManager(context)

    @Target(AnnotationTarget.FUNCTION)
    @Retention(AnnotationRetention.RUNTIME)
    private annotation class SeedSelectionNotes

    @Target(AnnotationTarget.FUNCTION)
    @Retention(AnnotationRetention.RUNTIME)
    private annotation class CorruptNotesStorage

    private data class SelectionNotes(val note: LocalNote, val blank: LocalNote, val task: LocalNote)
    private lateinit var selectionNotes: SelectionNotes

    // Prepare the actual encrypted store before the Activity/Compose rule launches the screen.
    // Close the Activity before clearing the store, so its IO jobs cannot race test cleanup.
    private val storageFixture = TestRule { base, description ->
        object : Statement() {
            override fun evaluate() {
                try {
                    manager.resetToDefault()
                    repository.clear()
                    if (description.getAnnotation(SeedSelectionNotes::class.java) != null) {
                        val note = repository.save("Schedule", "   FRAG123 " + "x".repeat(90))
                        val blank = repository.save("Title only", "")
                        val task = repository.upsert(note.copy(id = "task", type = NoteType.CHECKLIST))
                        selectionNotes = SelectionNotes(note, blank, task)
                        assertEquals(setOf(note.id, blank.id, task.id), repository.notes().map { it.id }.toSet())
                    }
                    if (description.getAnnotation(CorruptNotesStorage::class.java) != null) {
                        File(context.filesDir, LocalNotesRepository.FILE_NAME).writeText("invalid-envelope")
                    }
                    base.evaluate()
                } finally {
                    repository.clear()
                    manager.resetToDefault()
                }
            }
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(storageFixture).around(compose)

    private fun waitForSetup() {
        // First synchronize with the rule-owned Activity and its Compose root. Do not
        // poll a possibly absent root with atLeastOneRootRequired=false during startup.
        compose.waitForIdle()
        compose.onNodeWithTag("notes_setup_screen").assertExists()
        waitForEnabled("notes_setup_add")
    }

    private fun waitForEnabled(tag: String) {
        val ready = hasTestTag(tag) and isEnabled()
        val error = hasTestTag("notes_setup_storage_error") or hasTestTag("notes_setup_editor_error")
        // IO is outside the Compose clock; stop immediately on an explicit storage error.
        try {
            compose.waitUntil(60_000) {
                compose.onAllNodes(ready or error).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (timeout: ComposeTimeoutException) {
            fun present(tag: String) = compose.onAllNodesWithTag(tag)
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            var phase: NotesSetupLoadPhase? = null
            compose.activityRule.scenario.onActivity { phase = it.notesLoadPhase }
            // Report only state flags, never the contents of encrypted notes or secret fragments.
            throw AssertionError(
                "Notes setup timed out waiting for $tag: activityPhase=$phase, screen=${present("notes_setup_screen")}, " +
                    "loading=${present("notes_setup_loading")}, action=${present(tag)}, " +
                    "storageError=${present("notes_setup_storage_error")}, " +
                    "editorError=${present("notes_setup_editor_error")}",
                timeout,
            )
        }
        compose.onNodeWithTag("notes_setup_storage_error").assertDoesNotExist()
        compose.onNodeWithTag("notes_setup_editor_error").assertDoesNotExist()
        compose.onNodeWithTag("notes_setup_loading").assertDoesNotExist()
        compose.onNodeWithTag(tag).assertIsEnabled()
        compose.activityRule.scenario.onActivity { assertEquals(NotesSetupLoadPhase.READY, it.notesLoadPhase) }
    }

    @Test @SeedSelectionNotes
    fun selectionUsesOnlyTextNotesAndNeverRepeatsTheAccessFragment() {
        val (note, blank, task) = selectionNotes
        waitForSetup()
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

    @Test fun setupEditorSavesOnceAndEditingCanBeCancelledWithoutLosingBodyWhitespace() {
        waitForSetup()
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

    @Test fun generatorKeepsAllFourChoicesAndRequiresAnExplicitCount() {
        waitForSetup()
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

    @Test @CorruptNotesStorage
    fun setupStorageFailureStopsLoadingAndCanBeRetried() {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag("notes_setup_storage_error").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("notes_setup_loading").assertDoesNotExist()
        compose.activityRule.scenario.onActivity { assertEquals(NotesSetupLoadPhase.ERROR, it.notesLoadPhase) }
        // The invalid fixture is not silently discarded by the application.
        assertEquals("invalid-envelope", File(context.filesDir, LocalNotesRepository.FILE_NAME).readText())
        repository.clear()
        compose.onNodeWithTag("notes_setup_retry").performScrollTo().assertIsEnabled().performClick()
        waitForSetup()
        compose.onNodeWithTag("notes_setup_continue").assertIsNotEnabled()
        assertEquals(emptyList<LocalNote>(), repository.notes())
    }

    @Test @SeedSelectionNotes
    fun setupReloadsPersistedNotesAfterActivityRecreation() {
        val (note, blank, task) = selectionNotes
        waitForSetup()
        compose.activityRule.scenario.recreate()
        waitForSetup()
        compose.onNodeWithTag("notes_setup_note_${note.id}").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("notes_setup_note_${blank.id}").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("notes_setup_note_${task.id}").assertDoesNotExist()
        compose.onNodeWithTag("notes_setup_continue").assertIsNotEnabled()
        assertEquals(setOf(note.id, blank.id, task.id), repository.notes().map { it.id }.toSet())
        assertFalse(NotesAccessManager(context).hasRule())
    }
}
