package com.pulse.bluetoothdisable.cover.calendar

import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import com.pulse.bluetoothdisable.theme.ThemeManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.pulse.bluetoothdisable.MainActivity
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeManager
import com.pulse.bluetoothdisable.cover.CoverModeNavigator
import com.pulse.bluetoothdisable.cover.CoverModeStore
import com.pulse.bluetoothdisable.cover.calculator.CalculatorAccessCodeManager
import com.pulse.bluetoothdisable.launcher.LauncherIconController
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.testing.DeviceOwnerFixture
import com.pulse.bluetoothdisable.testing.pressSystemBack
import java.time.LocalDate
import kotlin.math.abs
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalendarCoverInstrumentedTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = CoverModeManager(context)
    private val deviceOwner = DeviceOwnerFixture(context)
    private val date = LocalDate.of(2012, 12, 12)

    @Before fun before() {
        com.pulse.bluetoothdisable.ui.tour.MainTourStore(context).claim(100, 100)
        manager.resetToDefault()
        LanguageManager.setSelectedLanguage(context, LanguageManager.ENGLISH)
    }
    @After fun after() {
        try { manager.resetToDefault() } finally { deviceOwner.clear() }
    }

    @Test fun galleryChoiceStartsSetupWithoutChangingExistingCover() {
        deviceOwner.provision()
        val controller = LauncherIconController(context)
        manager.activateCalculator("58317")
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use {
            waitForChangeIcon()
            compose.onNodeWithTag("bottom_nav_cover_mode").performClick()
            for (option in listOf("Default", "Calculator", "Notes", "Calendar", "Gallery")) {
                compose.onNodeWithText(option).performScrollTo().assertIsDisplayed()
            }
            capturePreview("restored-cover-options.png")
            compose.onNodeWithText("Gallery").performScrollTo().performClick()
            compose.onNodeWithText("Gallery mode").assertIsDisplayed()
            assertEquals(CoverMode.CALCULATOR, manager.activeMode())
            assertEquals(LauncherStyle.CALCULATOR, controller.selectedStyle())
            assertTrue(CalculatorAccessCodeManager(context).verify("58317"))
            compose.onNodeWithText("CANCEL").performClick()
            assertEquals(CoverMode.CALCULATOR, manager.activeMode())
        }
    }

    private fun scrollToCalendarItem(matcher: SemanticsMatcher) {
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("calendar_list").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("calendar_list").performScrollToNode(matcher)
    }

    private fun waitForCalendarTag(tag: String, present: Boolean = true) {
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() == present
        }
    }

    @Test fun russianDarkCalendarActionsRemainAccessible() {
        val theme = ThemeManager.getSelectedTheme(context)
        try {
            ThemeManager.setSelectedTheme(context, ThemeManager.DARK)
            LanguageManager.setSelectedLanguage(context, LanguageManager.RUSSIAN)
            deviceOwner.provision()
            ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use {
                waitForChangeIcon()
                compose.onNodeWithTag("bottom_nav_cover_mode").performClick()
                compose.onNodeWithText("Календарь").performScrollTo().performClick()
                compose.onNodeWithText("ПРОДОЛЖИТЬ").assertIsDisplayed()
                capturePreview("calendar-ru-dark-warning.png")
                compose.onNodeWithText("ПРОДОЛЖИТЬ").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithTag("calendar_access_date_picker").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText("Дата доступа").assertIsDisplayed()
                capturePreview("calendar-ru-dark-setup.png")
                pressSystemBack()
            }
            manager.activateCalendar(date, "access note")
            LocalCalendarNotesRepository(context).saveNote(
                CalendarNote("", date, "Совещание #проект", 0, 0, title = "Встреча", category = "work",
                    isAllDay = false, startTime = "14:00", endTime = "15:00"), create = true,
            )
            ActivityScenario.launch<CalendarCoverActivity>(Intent(context, CalendarCoverActivity::class.java)).use { scenario ->
                scenario.onActivity { ViewModelProvider(it)[CalendarViewModel::class.java].select(date) }
                compose.onNodeWithText("Сегодня").assertIsDisplayed()
                capturePreview("calendar-ru-dark-month.png")
                scrollToCalendarItem(hasTestTag("calendar_more"))
                val more = compose.onNodeWithTag("calendar_more").performScrollTo().assertIsDisplayed()
                val add = compose.onNodeWithTag("calendar_add").assertIsDisplayed()
                assertTrue(more.fetchSemanticsNode().boundsInWindow.bottom <= add.fetchSemanticsNode().boundsInWindow.top)
                capturePreview("calendar-ru-dark-card.png")
                more.performTouchInput { click() }
                compose.onNodeWithText("Копировать текст").assertIsDisplayed()
                capturePreview("calendar-ru-dark-menu.png")
                compose.onNodeWithText("Закрепить сверху").performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodes(hasText("Изменить") and isEnabled()).fetchSemanticsNodes().isNotEmpty() &&
                        LocalCalendarNotesRepository(context).notes().single().isPinned
                }
                compose.onNodeWithText("Изменить").performScrollTo().assertIsEnabled().performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithTag("calendar_note_text").fetchSemanticsNodes().isNotEmpty() }
                capturePreview("calendar-ru-dark-editor.png")
                assertFalse(isMainResumed())
            }
        } finally {
            LanguageManager.setSelectedLanguage(context, LanguageManager.ENGLISH)
            if (theme != null) ThemeManager.setSelectedTheme(context, theme)
            else context.getSharedPreferences("theme_preferences", Context.MODE_PRIVATE).edit().remove("theme").apply()
        }
    }

    @Test fun noteActionsEditAndDeleteWithoutUnlocking() {
        manager.activateCalendar(date, "access note")
        val repo = LocalCalendarNotesRepository(context)
        repo.save(date, "access note")
        ActivityScenario.launch<CalendarCoverActivity>(Intent(context, CalendarCoverActivity::class.java)).use { scenario ->
            scenario.onActivity { ViewModelProvider(it)[CalendarViewModel::class.java].select(date) }
            scrollToCalendarItem(hasText("access note"))
            compose.onNodeWithText("Edit").performScrollTo().performClick()
            waitForCalendarTag("calendar_note_text")
            assertEquals("access note", compose.onNodeWithTag("calendar_note_text")
                .fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
            assertFalse(isMainResumed())
            compose.onNodeWithText("CANCEL").performClick()
            compose.onNodeWithContentDescription("Delete").performScrollTo().performClick()
            compose.onNodeWithText("CANCEL").performClick()
            assertEquals(1, repo.notes().size)
            compose.onNodeWithContentDescription("Delete").performClick()
            compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(5_000) { repo.notes().isEmpty() }
            assertFalse(isMainResumed())
            assertEquals(CoverMode.CALENDAR, manager.activeMode())
        }
    }

    @Test fun createReadEditAndDeleteFromViewerKeepsTitleTagsAndNoteIdentity() {
        manager.activateCalendar(date, "access note")
        val repository = LocalCalendarNotesRepository(context)
        ActivityScenario.launch<CalendarCoverActivity>(Intent(context, CalendarCoverActivity::class.java)).use { scenario ->
            scenario.onActivity { ViewModelProvider(it)[CalendarViewModel::class.java].select(date) }
            waitForCalendarTag("calendar_list")
            compose.onNodeWithTag("calendar_add").performClick()
            waitForCalendarTag("calendar_note_text")
            compose.onNodeWithTag("calendar_note_title").performScrollTo().performTextInput("Planning")
            compose.onNodeWithTag("calendar_note_save").assertIsNotEnabled()
            compose.onNodeWithTag("calendar_note_text").performScrollTo().performTextInput("Meet at noon #work")
            compose.onNodeWithTag("calendar_note_save").performClick()
            waitForCalendarTag("calendar_note_text", present = false)
            val original = repository.notes().single()
            assertEquals("Planning", original.title)
            assertEquals(listOf("#work"), original.tags)
            scrollToCalendarItem(hasText(original.text))
            compose.onNodeWithText(original.text).performScrollTo().performClick()
            waitForCalendarTag("calendar_note_view")
            compose.onNodeWithTag("calendar_note_view").assertTextEquals(original.text)
            compose.onNode(hasText("Planning") and hasAnyAncestor(isDialog())).assertExists()
            compose.onNodeWithTag("calendar_view_edit").performClick()
            waitForCalendarTag("calendar_note_text")
            compose.onNodeWithTag("calendar_note_text").performScrollTo().performTextReplacement("Now at one #team")
            compose.onNodeWithTag("calendar_note_save").performClick()
            waitForCalendarTag("calendar_note_text", present = false)
            val updated = repository.notes().single()
            assertEquals(original.id, updated.id)
            assertEquals(original.createdAt, updated.createdAt)
            assertEquals("Now at one #team", updated.text)
            assertEquals(listOf("#team"), updated.tags)
            assertNull(CalendarDraftStore(context).draft(date, original.id))
            scrollToCalendarItem(hasText(updated.text))
            compose.onNodeWithText(updated.text).performScrollTo().performClick()
            waitForCalendarTag("calendar_view_delete")
            compose.onNodeWithTag("calendar_view_delete").performClick()
            compose.onNode(hasText("Delete") and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(10_000) { repository.notes().isEmpty() }
            waitForCalendarTag("calendar_note_view", present = false)
            assertFalse(isMainResumed())
        }
    }

    @Test fun editingMovedDraftPreservesPinAndCanDiscardWithoutChangingSavedNote() {
        manager.activateCalendar(date, "access note")
        val repository = LocalCalendarNotesRepository(context)
        val drafts = CalendarDraftStore(context)
        val note = repository.save(date, "Original")
        drafts.putRich(date, note.id, "Pending", note.copy(title = "Draft title"))
        val moved = repository.saveNote(note.copy(date = date.plusDays(2), isPinned = true))
        ActivityScenario.launch<CalendarCoverActivity>(Intent(context, CalendarCoverActivity::class.java)).use { scenario ->
            scenario.onActivity { ViewModelProvider(it)[CalendarViewModel::class.java].select(moved.date) }
            scrollToCalendarItem(hasText("Original"))
            compose.onNodeWithText("Edit").performScrollTo().performClick()
            waitForCalendarTag("calendar_note_text")
            compose.onNodeWithText("Draft restored").assertExists()
            assertEquals("Pending", compose.onNodeWithTag("calendar_note_text")
                .fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
            scenario.onActivity {
                val editor = requireNotNull(ViewModelProvider(it)[CalendarViewModel::class.java].uiState.editorNote)
                assertEquals(moved.date, editor.date)
                assertTrue(editor.isPinned)
                assertEquals("Draft title", editor.title)
            }
            val body = compose.onNodeWithTag("calendar_note_text")
            body.performScrollTo().performTextReplacement("Changed again")
            assertEquals("Changed again", body.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
            // The editor is a scrolling modal sheet; an open IME can clip its header on
            // small windows (API 36). Close the keyboard through Espresso, not Back,
            // which could dismiss the sheet when the keyboard is already closed.
            Espresso.closeSoftKeyboard()
            compose.waitForIdle()
            waitForCalendarTag("calendar_note_text")
            val discard = compose.onNodeWithTag("calendar_discard")
            // Scroll only after IME dismissal. Wait for the sheet's layout to settle
            // rather than requiring visibility in the same frame as the scroll.
            discard.performScrollTo()
            compose.waitUntil(10_000) { discard.isDisplayed() }
            // This tests persistence, not touch routing between dialog windows.
            discard.assertIsDisplayed().assertIsEnabled()
                .performSemanticsAction(SemanticsActions.OnClick)
            waitForCalendarTag("calendar_discard_confirm")
            compose.onNodeWithTag("calendar_discard_confirm").assertIsDisplayed().assertIsEnabled()
                .performSemanticsAction(SemanticsActions.OnClick)
            waitForCalendarTag("calendar_note_text", present = false)
            assertEquals(moved, repository.notes().single())
            assertNull(drafts.draft(moved.date, moved.id))
        }
    }

    @Test fun calendarWarningUsesBottomSheetAndDateButtonOpensPicker() {
        deviceOwner.provision()
        ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).use { scenario ->
            waitForChangeIcon()
            compose.onNodeWithTag("bottom_nav_cover_mode").performClick()
            compose.onNodeWithText("Calendar").performScrollTo().performClick()
            compose.onNodeWithText("Calendar mode").assertIsDisplayed()
            compose.onNodeWithTag("cover_mode_bottom_sheet").assertIsDisplayed()
            capturePreview("calendar-warning-bottom-sheet.png")
            val dialog = compose.onNode(isDialog()).fetchSemanticsNode().boundsInWindow
            val sheet = compose.onNodeWithTag("cover_mode_bottom_sheet").fetchSemanticsNode().boundsInWindow
            // Measure content after the sheet translation, including its own navigation padding.
            val action = compose.onNodeWithText("CONTINUE").assertIsDisplayed().fetchSemanticsNode().boundsInWindow
            assertTrue("Sheet is not anchored: dialog=$dialog, content=$sheet",
                abs(sheet.bottom - dialog.bottom) <= 2f)
            assertTrue("Continue must be visible in the lower half: $action",
                action.height > 0 && action.top > dialog.center.y && action.bottom <= sheet.bottom)
            compose.onNodeWithText("CONTINUE").performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithTag("calendar_access_date_picker").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("calendar_access_date_picker").assertIsDisplayed()
            capturePreview("calendar-setup-date-chevron.png")
            compose.onNodeWithTag("calendar_access_date_picker").performClick()
            compose.onNode(isDialog()).assertExists()
            compose.onNode(hasText("CANCEL") and hasAnyAncestor(isDialog())).performClick()
            assertEquals(CoverMode.DEFAULT, manager.activeMode())
        }
    }

    private fun waitForChangeIcon() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("open_navigation_drawer").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("open_navigation_drawer").performClick()
    }

    @Test fun secretEntryUsesNoteBodyRegardlessOfTitleAndCategory() {
        manager.activateCalendar(date, "access note")
        LocalCalendarNotesRepository(context).saveNote(
            CalendarNote("", date, "  access note  ", 0, 0, title = "Meeting", category = "work", styles = listOf(CalendarTextSpan(2, 8, "bold"))), create = true,
        )
        ActivityScenario.launch<CalendarCoverActivity>(Intent(context, CalendarCoverActivity::class.java)).use { scenario ->
            scenario.onActivity { ViewModelProvider(it)[CalendarViewModel::class.java].select(date) }
            scrollToCalendarItem(hasText("access note"))
            assertFalse(isMainResumed())
            compose.onNodeWithText("access note").performScrollTo().performClick()
            compose.waitUntil(5_000) { isMainResumed() }
        }
    }

    @Test fun reminderOpensCalendarOnItsOccurrenceWithoutUnlocking() {
        manager.activateCalendar(date, "access note")
        val occurrence = date.plusDays(3)
        val intent = Intent(context, CalendarCoverActivity::class.java)
            .putExtra(CalendarReminder.EXTRA_DATE, occurrence.toString())
        ActivityScenario.launch<CalendarCoverActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                assertEquals(occurrence, ViewModelProvider(activity)[CalendarViewModel::class.java].uiState.selectedDate)
            }
            assertFalse(isMainResumed())
        }
    }

    @Test fun repeatedSecretNoteRequiresTheSelectedDateToMatch() {
        manager.activateCalendar(date, "access note")
        LocalCalendarNotesRepository(context).saveNote(
            CalendarNote("", date, "access note", 0, 0, repeatRule = "daily"), create = true,
        )
        ActivityScenario.launch<CalendarCoverActivity>(Intent(context, CalendarCoverActivity::class.java)).use { scenario ->
            scenario.onActivity { ViewModelProvider(it)[CalendarViewModel::class.java].select(date.plusDays(1)) }
            scrollToCalendarItem(hasText("access note"))
            compose.onNodeWithText("access note").performScrollTo().performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("calendar_note_view").fetchSemanticsNodes().isNotEmpty() }
            assertFalse(isMainResumed())
        }
    }

    @Test fun saveDoesNotUnlockButNoteTapOpensMainAndHideClearsTask() {
        manager.activateCalendar(date, "открой меня")
        ActivityScenario.launch<CalendarCoverActivity>(Intent(context, CalendarCoverActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).use { scenario ->
            scenario.onActivity { activity ->
                ViewModelProvider(activity)[CalendarViewModel::class.java].select(date)
            }
            scrollToCalendarItem(hasText("No notes for this date."))
            compose.onNodeWithContentDescription("Add note").performClick()
            waitForCalendarTag("calendar_note_text")
            compose.onNodeWithTag("calendar_note_text").performTextInput("открой меня")
            // Saving must stay visible and tappable while the text editor has focus.
            compose.onNodeWithTag("calendar_format_bar").assertIsDisplayed()
            capturePreview("calendar-editor-focused.png")
            compose.onNodeWithTag("calendar_note_save").assertIsDisplayed().assertIsEnabled().performClick()
            try {
                compose.waitUntil(30_000) { compose.onAllNodesWithTag("calendar_note_text").fetchSemanticsNodes().isEmpty() }
            } catch (timeout: androidx.compose.ui.test.ComposeTimeoutException) {
                var detail = "activity unavailable"
                scenario.onActivity { activity ->
                    val state = ViewModelProvider(activity)[CalendarViewModel::class.java].uiState
                    detail = "editorOpen=${state.editorOpen}, busy=${state.busy}, storageError=${state.storageError}, noteError=${state.noteError}"
                }
                throw AssertionError("Calendar note was not saved within 30 seconds: $detail", timeout)
            }
            scrollToCalendarItem(hasText("открой меня"))
            compose.onNodeWithText("открой меня").performScrollTo().assertIsDisplayed()
            assertFalse(isMainResumed())
            capturePreview("calendar-saved-note.png")
            compose.onNodeWithText("открой меня").performClick()
            compose.waitUntil(5_000) { isMainResumed() }
            assertTrue(LocalCalendarNotesRepository(context).notes().any { it.text == "открой меня" })
            compose.onNodeWithText("HIDE").assertIsDisplayed().performClick()
            compose.waitUntil(5_000) { !isMainResumed() }
            scrollToCalendarItem(hasTestTag("calendar_day_${LocalDate.now()}"))
            compose.onNodeWithTag("calendar_day_${LocalDate.now()}").assertExists()
            capturePreview("calendar-after-hide.png")
            pressSystemBack()
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            assertFalse(isMainResumed())
        }
    }

    @Test fun mismatchedDateAndCaseOpenReadOnlyViewer() {
        manager.activateCalendar(date, "открой меня")
        val repo = LocalCalendarNotesRepository(context)
        val wrongDate = repo.save(date.plusDays(1), "открой меня")
        val wrongText = repo.save(date, "Открой меня")
        ActivityScenario.launch<CalendarCoverActivity>(Intent(context, CalendarCoverActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).use { scenario ->
            for (note in listOf(wrongDate, wrongText)) {
                scenario.onActivity { activity ->
                    ViewModelProvider(activity)[CalendarViewModel::class.java].select(note.date)
                }
                scrollToCalendarItem(hasText(note.text))
                compose.onNodeWithText(note.text).performClick()
                compose.waitUntil(5_000) { compose.onAllNodesWithTag("calendar_note_view").fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithTag("calendar_note_text").assertDoesNotExist()
                compose.onNodeWithTag("calendar_note_view").assertIsDisplayed()
                assertFalse(isMainResumed())
                compose.onNodeWithText("CLOSE").performClick()
            }
        }
    }

    @Test fun setupActivatesOnlyAfterFinalConfirmationAndCreatesNoAccessNote() {
        ActivityScenario.launch<CalendarCoverSetupActivity>(Intent(context, CalendarCoverSetupActivity::class.java)).use {
            compose.onNodeWithText("FINISH SETUP").performScrollTo().assertIsNotEnabled()
            compose.onNodeWithTag("calendar_access_text").performScrollTo().performTextInput("ab")
            compose.onNodeWithText("FINISH SETUP").performScrollTo().assertIsNotEnabled()
            assertEquals(CoverMode.DEFAULT, manager.activeMode())
            assertEquals(LauncherStyle.DEFAULT, LauncherIconController(context).selectedStyle())
            assertFalse(CalendarAccessManager(context).hasRule())
            compose.onNodeWithTag("calendar_access_text").performScrollTo().performTextReplacement("my calendar text")
            compose.onNodeWithText("FINISH SETUP").performScrollTo().assertIsEnabled().performClick()
            val failureText = context.getString(R.string.calendar_setup_failed)
            var activationFailureReported = false
            // A cold AndroidKeyStore key generation plus launcher alias transition can
            // exceed 15 seconds on saturated API 35 CI emulators. Wait for the real
            // committed mode or an explicit UI failure; do not assume either outcome.
            // All success, launcher and verifier assertions below remain mandatory.
            try {
                compose.waitUntil(45_000) {
                    if (manager.activeMode() == CoverMode.CALENDAR) {
                        true
                    } else {
                        activationFailureReported = runCatching {
                            compose.onAllNodesWithText(failureText).fetchSemanticsNodes().isNotEmpty()
                        }.getOrDefault(false)
                        activationFailureReported
                    }
                }
            } catch (timeout: androidx.compose.ui.test.ComposeTimeoutException) {
                fail(
                    "Calendar setup never finished within 45 seconds; " +
                        "activeMode=${manager.activeMode()}, " +
                        "launcherStyle=${LauncherIconController(context).selectedStyle()}, " +
                        "hasCalendarRule=${CalendarAccessManager(context).hasRule()}"
                )
            }
            assertFalse("Calendar setup reported an activation failure", activationFailureReported)
            assertEquals(CoverMode.CALENDAR, manager.activeMode())
            assertTrue("Calendar activation did not complete successfully", manager.isCalendarReady())
            assertTrue(CalendarAccessManager(context).verify(LocalDate.now(), "my calendar text"))
            assertTrue(LocalCalendarNotesRepository(context).notes().isEmpty())
        }
    }

    @Test fun cancellationDoesNotChangeExistingModeOrLauncher() {
        manager.activateCalculator("58317")
        ActivityScenario.launch<CalendarCoverSetupActivity>(Intent(context, CalendarCoverSetupActivity::class.java)).use {
            compose.onNodeWithText("CANCEL").performClick()
        }
        assertEquals(CoverMode.CALCULATOR, manager.activeMode())
        assertEquals(LauncherStyle.CALCULATOR, LauncherIconController(context).selectedStyle())
        assertTrue(CalculatorAccessCodeManager(context).verify("58317"))
        assertFalse(CalendarAccessManager(context).hasRule())
    }

    @Test fun modeSwitchClearsOnlyPreviousAccessAndResetClearsNotes() {
        manager.activateCalculator("58317")
        manager.activateCalendar(date, "открой меня")
        assertEquals(CoverMode.CALENDAR, manager.activeMode())
        assertTrue(manager.isCalendarReady())
        assertFalse(CalculatorAccessCodeManager(context).hasCode())
        val repo = LocalCalendarNotesRepository(context)
        repo.save(date, "Заметка")
        manager.activateCalculator("91347")
        assertTrue(manager.isCalculatorReady())
        assertFalse(CalendarAccessManager(context).hasRule())
        assertNull(CalendarAccessManager(context).secretDate())
        assertEquals(1, repo.notes().size)
        manager.resetToDefault()
        assertEquals(CoverMode.DEFAULT, manager.activeMode())
        assertTrue(repo.notes().isEmpty())
        assertEquals(LauncherStyle.DEFAULT, LauncherIconController(context).selectedStyle())
    }

    @Test fun interruptedCalendarActivationRestoresPreviousCalculator() {
        manager.activateCalculator("58317")
        val snapshot = snapshot()
        CoverModeStore(context).beginTransition(CoverMode.CALENDAR, snapshot)
        CalendarAccessManager(context).setAccessRule(date, "открой меня")
        LauncherIconController(context).setStyle(LauncherStyle.CALENDAR)
        CoverModeStore(context).setActiveMode(CoverMode.CALENDAR)
        manager.recoverInterruptedSetup()
        assertTrue(manager.isCalculatorReady())
        assertTrue(CalculatorAccessCodeManager(context).verify("58317"))
        assertFalse(CalendarAccessManager(context).hasRule())
    }

    @Test fun interruptedSameModeSetupRestoresPreviousVerifier() {
        manager.activateCalendar(date, "открой меня")
        CoverModeStore(context).beginTransition(CoverMode.CALENDAR, snapshot())
        CalendarAccessManager(context).setAccessRule(date.plusDays(1), "другой текст")
        manager.recoverInterruptedSetup()
        assertTrue(manager.isCalendarReady())
        assertTrue(CalendarAccessManager(context).verify(date, "открой меня"))
        assertFalse(CalendarAccessManager(context).verify(date.plusDays(1), "другой текст"))
    }

    private fun snapshot(): JSONObject = JSONObject().apply {
        put("mode", manager.activeMode().name)
        put("style", LauncherIconController(context).selectedStyle().name)
        put("hidden", false)
        for ((name, key) in listOf(
            CalculatorAccessCodeManager.PREFERENCES_NAME to "calculator",
            CalendarAccessManager.PREFERENCES_NAME to "calendar",
        )) {
            put(key, JSONObject().apply {
                context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) -> put(key, value) }
            })
        }
    }

    private fun capturePreview(name: String) {
        compose.waitForIdle()
        // Use a shell-owned temporary directory: Gradle removes app data after tests.
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        for (command in listOf("mkdir -p /data/local/tmp/calendar-previews",
            "screencap -p /data/local/tmp/calendar-previews/$name")) {
            ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use {
                it.readBytes()
            }
        }
    }

    private fun isMainResumed(): Boolean {
        var main: MainActivity? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            main = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>().firstOrNull()
        }
        return main != null
    }
}
