package net.felix.utilities.DragOverlay.editor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.felix.utilities.DragOverlay.dock.model.OverlayDockLink;
import net.felix.utilities.DragOverlay.dock.model.OverlayDockSide;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverlayUndoStackTest {
	@Test
	void undoAndRedoKeepOrder() {
		OverlayUndoStack stack = new OverlayUndoStack();
		OverlayUndoStack.Snapshot a = snapshot(1);
		OverlayUndoStack.Snapshot b = snapshot(2);
		OverlayUndoStack.Snapshot c = snapshot(3);

		assertTrue(stack.push(a, b));
		assertTrue(stack.push(b, c));
		assertEquals(2, stack.undoSize());

		assertEquals(b, stack.undo(c));
		assertEquals(a, stack.undo(b));
		assertNull(stack.undo(a));
		assertEquals(2, stack.redoSize());

		assertEquals(b, stack.redo(a));
		assertEquals(c, stack.redo(b));
		assertNull(stack.redo(c));
		assertEquals(2, stack.undoSize());
		assertTrue(stack.redoSize() == 0);
	}

	@Test
	void stackKeepsAtMostFiftyEntries() {
		OverlayUndoStack stack = new OverlayUndoStack();
		for (int i = 0; i < 60; i++) {
			assertTrue(stack.push(snapshot(i), snapshot(i + 1)));
		}

		assertEquals(OverlayUndoStack.MAX_ENTRIES, stack.undoSize());
		assertEquals(snapshot(59), stack.undo(snapshot(60)));
		for (int i = 0; i < OverlayUndoStack.MAX_ENTRIES - 1; i++) {
			assertTrue(stack.undo(snapshot(0)) != null);
		}
		assertNull(stack.undo(snapshot(0)));
	}

	@Test
	void noOpEntryIsDropped() {
		OverlayUndoStack stack = new OverlayUndoStack();
		OverlayUndoStack.Snapshot a = snapshot(1);

		assertFalse(stack.push(a, a));
		assertFalse(stack.push(null, a));
		assertEquals(0, stack.undoSize());
		assertEquals(0, stack.redoSize());
	}

	@Test
	void snapshotCopiesLinksAndRestoresThem() {
		List<OverlayDockLink> links = new ArrayList<>();
		OverlayDockLink link = new OverlayDockLink("clipboard", "mining", OverlayDockSide.BOTTOM, 4, false);
		links.add(link);

		Map<String, OverlayUndoStack.OverlayState> states = new LinkedHashMap<>();
		states.put("clipboard", new OverlayUndoStack.OverlayState(10, 20, 1.5f));
		OverlayUndoStack.Snapshot before = new OverlayUndoStack.Snapshot(states, links);
		link.alignOffset = 99;

		OverlayUndoStack stack = new OverlayUndoStack();
		assertTrue(stack.push(before, snapshot(9)));
		OverlayUndoStack.Snapshot restored = stack.undo(snapshot(9));

		assertEquals(4, restored.links().get(0).alignOffset);
		assertEquals(new OverlayUndoStack.OverlayState(10, 20, 1.5f), restored.overlays().get("clipboard"));
	}

	@Test
	void clearRemovesBothDirections() {
		OverlayUndoStack stack = new OverlayUndoStack();
		stack.push(snapshot(1), snapshot(2));
		stack.undo(snapshot(2));

		stack.clear();
		assertEquals(0, stack.undoSize());
		assertEquals(0, stack.redoSize());
	}

	private static OverlayUndoStack.Snapshot snapshot(int value) {
		Map<String, OverlayUndoStack.OverlayState> states = new LinkedHashMap<>();
		states.put("clipboard", new OverlayUndoStack.OverlayState(value, value + 1, 1f));
		return new OverlayUndoStack.Snapshot(states, List.of());
	}
}
