package com.focus.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class R27ActivityCardEditFlowTest {
    @Test fun normalToEditEntryToEditingWithSheetCloseStillEditingThenDone() {
        var s = ActCardEditState()
        s = reduceActCardEdit(s, ActCardEditOp.MoreTapped)
        assertEquals(ActCardEditState(entryOpen = true, editing = false, sheetOpen = false), s)
        s = reduceActCardEdit(s, ActCardEditOp.EntryTapped)
        assertTrue(s.editing); assertTrue(s.sheetOpen); assertFalse(s.entryOpen)
        s = reduceActCardEdit(s, ActCardEditOp.SheetClosed)
        assertTrue(s.editing); assertFalse(s.sheetOpen)
        s = reduceActCardEdit(s, ActCardEditOp.PlusTapped)
        assertTrue(s.sheetOpen)
        s = reduceActCardEdit(s, ActCardEditOp.Done)
        assertEquals(ActCardEditState(), s)
    }

    @Test fun entryDismissedRestoresNormalWithoutEditing() {
        val s = reduceActCardEdit(reduceActCardEdit(ActCardEditState(), ActCardEditOp.MoreTapped), ActCardEditOp.EntryDismissed)
        assertEquals(ActCardEditState(), s)
    }

    @Test fun cancelDoesNotLeaveSheetOrEditing() {
        val s = reduceActCardEdit(reduceActCardEdit(ActCardEditState(), ActCardEditOp.MoreTapped), ActCardEditOp.CancelAll)
        assertEquals(ActCardEditState(), s)
    }

    @Test fun plusIgnoredInNormal() {
        val s = reduceActCardEdit(ActCardEditState(), ActCardEditOp.PlusTapped)
        assertFalse(s.editing); assertFalse(s.sheetOpen)
    }

    @Test fun addingCardAppendsAtEndAndNeverDuplicates() {
        val base = ACT_DEFAULT_CARD_KEYS
        val once = addActCardKey(base, "week")
        assertEquals("week", once.last())
        assertEquals(once, addActCardKey(once, "week"))
        val again = addActCardKey(once, "slots")
        assertEquals(listOf("week", "slots"), again.takeLast(2))
        // 关闭 Sheet 不新增：不改动 order
        val closed = reduceActCardEdit(
            reduceActCardEdit(reduceActCardEdit(ActCardEditState(), ActCardEditOp.MoreTapped), ActCardEditOp.EntryTapped),
            ActCardEditOp.SheetClosed,
        )
        assertTrue(closed.editing)
        assertEquals(again, addActCardKey(again, "nonexistent"))
    }

    @Test fun removeCardKeyRemovesAndPersistsViaSettings() {
        val store = MemoryStore()
        val settings = SettingsRepository(store)
        settings.setActOrder(settings.actOrder + "focusTime")
        settings.setActOrder(removeActCardKey(settings.actOrder, "focusTime"))
        assertFalse("focusTime" in SettingsRepository(store).actOrder)
        settings.setActCompareFocusTime(false)
        assertFalse(SettingsRepository(store).actCompareFocusTime)
    }
}
