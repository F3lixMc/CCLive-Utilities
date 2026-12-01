package net.felix.utilities.DragOverlay.editor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.felix.utilities.DragOverlay.dock.model.OverlayDockLink;

/**
 * Rückgängig-Stapel für den F6-Editor. Ein Eintrag ist der Zustand vor einer
 * fertigen Geste. Reine Daten, keine Minecraft-Abhängigkeit.
 */
public final class OverlayUndoStack {
	public static final int MAX_ENTRIES = 50;

	public record OverlayState(int undockedX, int undockedY, float scale) {
	}

	public record Snapshot(Map<String, OverlayState> overlays, List<OverlayDockLink> links) {
		public Snapshot {
			Map<String, OverlayState> states = new LinkedHashMap<>();
			if (overlays != null) {
				states.putAll(overlays);
			}
			overlays = states;
			List<OverlayDockLink> copy = new ArrayList<>();
			if (links != null) {
				for (OverlayDockLink link : links) {
					copy.add(copyLink(link));
				}
			}
			links = List.copyOf(copy);
		}

		public static Snapshot empty() {
			return new Snapshot(Map.of(), List.of());
		}
	}

	private final Deque<Snapshot> undo = new ArrayDeque<>();
	private final Deque<Snapshot> redo = new ArrayDeque<>();

	/**
	 * Legt den Vorher-Zustand ab, wenn sich etwas geändert hat.
	 *
	 * @return true, wenn ein Eintrag entstanden ist
	 */
	public boolean push(Snapshot before, Snapshot after) {
		if (before == null || before.equals(after)) {
			return false;
		}
		undo.push(before);
		trim(undo);
		redo.clear();
		return true;
	}

	/** @return der wiederherzustellende Zustand oder null */
	public Snapshot undo(Snapshot current) {
		if (undo.isEmpty()) {
			return null;
		}
		Snapshot before = undo.pop();
		if (current != null) {
			redo.push(current);
			trim(redo);
		}
		return before;
	}

	/** @return der wiederherzustellende Zustand oder null */
	public Snapshot redo(Snapshot current) {
		if (redo.isEmpty()) {
			return null;
		}
		Snapshot after = redo.pop();
		if (current != null) {
			undo.push(current);
			trim(undo);
		}
		return after;
	}

	public void clear() {
		undo.clear();
		redo.clear();
	}

	public int undoSize() {
		return undo.size();
	}

	public int redoSize() {
		return redo.size();
	}

	private static void trim(Deque<Snapshot> stack) {
		while (stack.size() > MAX_ENTRIES) {
			stack.removeLast();
		}
	}

	private static OverlayDockLink copyLink(OverlayDockLink link) {
		if (link == null) {
			return null;
		}
		return new OverlayDockLink(link.attachedId, link.anchorId, link.side, link.alignOffset, link.alignFromRight);
	}
}
