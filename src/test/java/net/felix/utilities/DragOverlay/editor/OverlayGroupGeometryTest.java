package net.felix.utilities.DragOverlay.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.felix.utilities.DragOverlay.dock.model.OverlayDockLink;
import net.felix.utilities.DragOverlay.dock.model.OverlayDockSide;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverlayGroupGeometryTest {
	private static final int SCREEN_W = 100;
	private static final int SCREEN_H = 100;

	@Test
	void componentFollowsChainAndFork() {
		List<OverlayDockLink> links = List.of(
				link("a", "b"),
				link("b", "c"),
				link("b", "d"),
				link("c", "e"));

		Set<String> group = OverlayGroupGeometry.component("a", links);
		assertEquals(Set.of("a", "b", "c", "d", "e"), group);
		assertEquals(Set.of("x"), OverlayGroupGeometry.component("x", links));
		assertTrue(OverlayGroupGeometry.component(" ", links).isEmpty());
	}

	@Test
	void unionIgnoresHiddenMember() {
		List<OverlayGroupGeometry.Member> members = List.of(
				member("root", 10, 10, 20, 20, true),
				member("hidden", 100, 100, 50, 50, false),
				member("child", 40, 10, 20, 20, true));

		OverlayGroupGeometry.Bounds bounds = OverlayGroupGeometry.union(members);
		assertNotNull(bounds);
		assertEquals(10, bounds.x());
		assertEquals(10, bounds.y());
		assertEquals(50, bounds.w());
		assertEquals(20, bounds.h());
		assertNull(OverlayGroupGeometry.union(List.of(member("hidden", 0, 0, 10, 10, false))));
	}

	@Test
	void groupDeltaIsClampedAtEveryEdge() {
		OverlayGroupGeometry.Bounds start = new OverlayGroupGeometry.Bounds(10, 20, 40, 30);

		OverlayGroupGeometry.Delta tooFarLeft = OverlayGroupGeometry.clampDelta(
				start, new OverlayGroupGeometry.Delta(-50, -50), SCREEN_W, SCREEN_H);
		assertEquals(-10, tooFarLeft.dx());
		assertEquals(-20, tooFarLeft.dy());

		OverlayGroupGeometry.Delta tooFarRight = OverlayGroupGeometry.clampDelta(
				start, new OverlayGroupGeometry.Delta(200, 200), SCREEN_W, SCREEN_H);
		assertEquals(50, tooFarRight.dx());
		assertEquals(50, tooFarRight.dy());

		OverlayGroupGeometry.Delta inside = OverlayGroupGeometry.clampDelta(
				start, new OverlayGroupGeometry.Delta(3, -4), SCREEN_W, SCREEN_H);
		assertEquals(3, inside.dx());
		assertEquals(-4, inside.dy());
	}

	@Test
	void nearestGuideReportsPositionAndLine() {
		OverlayGroupGeometry.Bounds moving = new OverlayGroupGeometry.Bounds(64, 10, 10, 10);
		OverlayGroupGeometry.Bounds other = new OverlayGroupGeometry.Bounds(72, 20, 20, 10);

		OverlayGroupGeometry.Snap snap = OverlayGroupGeometry.snap(
				moving, List.of(other), SCREEN_W, SCREEN_H);

		assertEquals(-2, snap.dx());
		assertEquals(0, snap.dy());
		assertTrue(snap.hasVertical());
		assertEquals(72, snap.vertical().position());
		assertEquals(10, snap.vertical().start());
		assertEquals(30, snap.vertical().end());
		assertTrue(snap.hasHorizontal());
		assertEquals(20, snap.horizontal().position());
		assertFalse(snap.vertical().equals(snap.horizontal()));
	}

	@Test
	void rawPositionOutsideFivePixelsFindsNoGuide() {
		OverlayGroupGeometry.Bounds moving = new OverlayGroupGeometry.Bounds(30, 30, 10, 10);
		OverlayGroupGeometry.Snap snap = OverlayGroupGeometry.snap(
				moving, List.of(), SCREEN_W, SCREEN_H);

		assertEquals(0, snap.dx());
		assertEquals(0, snap.dy());
		assertNull(snap.vertical());
		assertNull(snap.horizontal());
		assertFalse(snap.moved());
	}

	@Test
	void groupFiltersToDrawnMembersInComponent() {
		List<OverlayDockLink> links = List.of(link("b", "a"), link("c", "b"));
		List<OverlayGroupGeometry.Member> all = List.of(
				member("a", 0, 0, 20, 20, true),
				member("b", 0, 20, 20, 20, false),
				member("c", 0, 40, 20, 20, true),
				member("other", 60, 0, 20, 20, true));

		List<OverlayGroupGeometry.Member> drawnGroup = OverlayGroupGeometry.group("c", all, links);
		assertEquals(2, drawnGroup.size());
		assertEquals("a", drawnGroup.get(0).id());
		assertEquals("c", drawnGroup.get(1).id());
	}

	@Test
	void groupRootIdFollowsLinksToHighestDrawnAnchor() {
		List<OverlayDockLink> links = List.of(link("b", "a"), link("c", "b"), link("d", "c"));

		assertEquals("a", OverlayGroupGeometry.groupRootId("d", Set.of("a", "b", "c", "d"), links));
		assertEquals("a", OverlayGroupGeometry.groupRootId("a", Set.of("a", "b", "c", "d"), links));
		assertEquals("b", OverlayGroupGeometry.groupRootId("d", Set.of("b", "c", "d"), links));
	}

	@Test
	void exactAlignmentReportsGuidesEvenWhenDeltaIsZero() {
		OverlayGroupGeometry.Bounds moving = new OverlayGroupGeometry.Bounds(20, 10, 10, 10);
		OverlayGroupGeometry.Bounds other = new OverlayGroupGeometry.Bounds(20, 30, 20, 10);

		OverlayGroupGeometry.Snap snap = OverlayGroupGeometry.snap(
				moving, List.of(other), SCREEN_W, SCREEN_H);

		assertFalse(snap.moved());
		assertTrue(snap.hasVertical());
		assertEquals(20, snap.vertical().position());
		assertFalse(snap.hasHorizontal());

		OverlayGroupGeometry.Snap kept = OverlayGroupGeometry.filterClampedGuides(snap, moving, moving);
		assertTrue(kept.hasVertical());
		assertEquals(20, kept.vertical().position());
	}

	@Test
	void filterClampedGuidesDropsAxisBlockedByScreenClamping() {
		OverlayGroupGeometry.Bounds moving = new OverlayGroupGeometry.Bounds(92, 21, 10, 10);
		OverlayGroupGeometry.Bounds other = new OverlayGroupGeometry.Bounds(93, 20, 10, 10);

		OverlayGroupGeometry.Snap snap = OverlayGroupGeometry.snap(
				moving, List.of(other), SCREEN_W, SCREEN_H);
		assertTrue(snap.hasVertical());
		assertEquals(1, snap.dx());
		assertTrue(snap.hasHorizontal());
		assertEquals(-1, snap.dy());

		// Screen clamping blocks X at 90 (90 + 10 == SCREEN_W), while Y moves to 20.
		OverlayGroupGeometry.Bounds clamped = new OverlayGroupGeometry.Bounds(90, 20, 10, 10);
		OverlayGroupGeometry.Snap filtered = OverlayGroupGeometry.filterClampedGuides(snap, moving, clamped);

		assertFalse(filtered.hasVertical());
		assertNull(filtered.vertical());
		assertEquals(0, filtered.dx());
		assertTrue(filtered.hasHorizontal());
		assertEquals(-1, filtered.dy());
		assertEquals(20, filtered.horizontal().position());
	}

	@Test
	void snapSizePicksTheClosestNearTarget() {
		assertEquals(100, OverlayGroupGeometry.snapSize(97, List.of(93, 100)));
		assertEquals(100, OverlayGroupGeometry.snapSize(105, List.of(100)));
		assertEquals(-1, OverlayGroupGeometry.snapSize(106, List.of(100)));
		assertEquals(-1, OverlayGroupGeometry.snapSize(3, List.of(0)));
	}

	private static OverlayGroupGeometry.Member member(String id, int x, int y, int w, int h, boolean drawn) {
		return new OverlayGroupGeometry.Member(id, x, y, w, h, drawn);
	}

	private static OverlayDockLink link(String attached, String anchor) {
		return new OverlayDockLink(attached, anchor, OverlayDockSide.BOTTOM, 0, false);
	}
}
