package net.felix.utilities.DragOverlay.editor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.felix.utilities.DragOverlay.dock.model.OverlayDockLink;

/**
 * Reine Rechnung für Gruppen im F6-Editor: Zusammenhang, Hüllrechteck,
 * Begrenzung und Führungslinien. Keine Minecraft-Abhängigkeit.
 */
public final class OverlayGroupGeometry {
	public static final int GUIDE_DISTANCE = 5;

	/** Closest target within {@link #GUIDE_DISTANCE} of the size, or -1. */
	public static int snapSize(int size, Collection<Integer> targets) {
		int best = -1;
		for (int target : targets) {
			int distance = Math.abs(target - size);
			if (target > 0 && distance <= GUIDE_DISTANCE && (best < 0 || distance < Math.abs(best - size))) {
				best = target;
			}
		}
		return best;
	}

	public record Member(String id, int x, int y, int w, int h, boolean drawn) {
		public Member {
			w = Math.max(1, w);
			h = Math.max(1, h);
		}
	}

	public record Bounds(int x, int y, int w, int h) {
		public int right() {
			return x + w;
		}

		public int bottom() {
			return y + h;
		}

		public int centerX() {
			return x + w / 2;
		}

		public int centerY() {
			return y + h / 2;
		}

		public Bounds withPos(int nextX, int nextY) {
			return new Bounds(nextX, nextY, w, h);
		}
	}

	public record Delta(int dx, int dy) {
		public static final Delta NONE = new Delta(0, 0);
	}

	public record Guide(boolean vertical, int position, int start, int end) {
	}

	public record Snap(int dx, int dy, Guide vertical, Guide horizontal) {
		public static final Snap NONE = new Snap(0, 0, null, null);

		public boolean hasVertical() {
			return vertical != null;
		}

		public boolean hasHorizontal() {
			return horizontal != null;
		}

		public boolean moved() {
			return dx != 0 || dy != 0;
		}
	}

	private OverlayGroupGeometry() {
	}

	/** Alle IDs, die über gespeicherte Kanten mit {@code rootId} verbunden sind. */
	public static Set<String> component(String rootId, Collection<OverlayDockLink> links) {
		Set<String> ids = new HashSet<>();
		if (rootId == null || rootId.isBlank()) {
			return ids;
		}
		ids.add(rootId);
		if (links == null || links.isEmpty()) {
			return ids;
		}
		Deque<String> pending = new ArrayDeque<>();
		pending.add(rootId);
		while (!pending.isEmpty()) {
			String current = pending.removeFirst();
			for (OverlayDockLink link : links) {
				if (link == null || !link.isStructural()) {
					continue;
				}
				String next = null;
				if (current.equals(link.attachedId) && !ids.contains(link.anchorId)) {
					next = link.anchorId;
				} else if (current.equals(link.anchorId) && !ids.contains(link.attachedId)) {
					next = link.attachedId;
				}
				if (next != null) {
					ids.add(next);
					pending.addLast(next);
				}
			}
		}
		return ids;
	}

	/** Drawn members of the group around {@code rootId}; {@code members} may include unrelated or hidden entries. */
	public static List<Member> group(String rootId, Collection<Member> members, Collection<OverlayDockLink> links) {
		Set<String> ids = component(rootId, links);
		List<Member> group = new ArrayList<>();
		if (members == null) {
			return group;
		}
		for (Member member : members) {
			if (member != null && member.drawn() && ids.contains(member.id())) {
				group.add(member);
			}
		}
		return group;
	}

	/**
	 * Follows {@code attachedId -> anchorId} links within {@code drawnIds} to find the group root.
	 */
	public static String groupRootId(String startId, Set<String> drawnIds, Collection<OverlayDockLink> links) {
		if (startId == null || startId.isBlank() || drawnIds == null || !drawnIds.contains(startId)) {
			return startId;
		}
		if (links == null || links.isEmpty()) {
			return startId;
		}
		Set<String> visited = new HashSet<>();
		String current = startId;
		while (visited.add(current)) {
			String next = null;
			for (OverlayDockLink link : links) {
				if (link != null && link.isStructural() && current.equals(link.attachedId)
						&& drawnIds.contains(link.anchorId)) {
					next = link.anchorId;
					break;
				}
			}
			if (next == null) {
				break;
			}
			current = next;
		}
		return current;
	}

	/** Hüllrechteck aller gezeichneten Mitglieder. Ausgeblendete zählen nicht. */
	public static Bounds union(Collection<Member> members) {
		if (members == null || members.isEmpty()) {
			return null;
		}
		int minX = Integer.MAX_VALUE;
		int minY = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE;
		int maxY = Integer.MIN_VALUE;
		boolean any = false;
		for (Member member : members) {
			if (member == null || !member.drawn()) {
				continue;
			}
			any = true;
			minX = Math.min(minX, member.x());
			minY = Math.min(minY, member.y());
			maxX = Math.max(maxX, member.x() + member.w());
			maxY = Math.max(maxY, member.y() + member.h());
		}
		if (!any) {
			return null;
		}
		return new Bounds(minX, minY, maxX - minX, maxY - minY);
	}

	/** Verschiebung so kappen, dass jede Kante der Startfläche im Bildschirm bleibt. */
	public static Delta clampDelta(Bounds start, Delta requested, int screenW, int screenH) {
		if (start == null || requested == null) {
			return Delta.NONE;
		}
		int dx = clampAxis(requested.dx(), -start.x(), screenW - start.right());
		int dy = clampAxis(requested.dy(), -start.y(), screenH - start.bottom());
		return new Delta(dx, dy);
	}

	private static int clampAxis(int value, int min, int max) {
		if (min > max) {
			return min;
		}
		return Math.max(min, Math.min(max, value));
	}

	/**
	 * Nächstgelegene Führung innerhalb von {@link #GUIDE_DISTANCE} Pixeln.
	 * Geprüft werden linke/mittlere/rechte bzw. obere/mittlere/untere Kante
	 * gegen Bildschirmkanten, Bildschirmmitte und andere gezeichnete Overlays.
	 */
	public static Snap snap(Bounds moving, Collection<Bounds> others, int screenW, int screenH) {
		if (moving == null) {
			return Snap.NONE;
		}
		Candidate vertical = bestVertical(moving, others, screenW, screenH);
		Candidate horizontal = bestHorizontal(moving, others, screenW, screenH);
		Guide v = vertical == null ? null : vertical.guide;
		Guide h = horizontal == null ? null : horizontal.guide;
		return new Snap(vertical == null ? 0 : vertical.delta, horizontal == null ? 0 : horizontal.delta, v, h);
	}

	/**
	 * Drops a guide if screen clamping moved {@code finalBounds} away from the snapped coordinate.
	 */
	public static Snap filterClampedGuides(Snap snap, Bounds moving, Bounds finalBounds) {
		if (snap == null || moving == null || finalBounds == null) {
			return Snap.NONE;
		}
		Guide vertical = finalBounds.x() == moving.x() + snap.dx() ? snap.vertical() : null;
		Guide horizontal = finalBounds.y() == moving.y() + snap.dy() ? snap.horizontal() : null;
		int dx = vertical != null ? snap.dx() : 0;
		int dy = horizontal != null ? snap.dy() : 0;
		return new Snap(dx, dy, vertical, horizontal);
	}

	private record Candidate(int delta, int distance, Guide guide) {
	}

	private static Candidate bestVertical(Bounds moving, Collection<Bounds> others, int screenW, int screenH) {
		Candidate best = null;
		best = considerVertical(best, moving, 0, 0, screenH);
		best = considerVertical(best, moving, screenW / 2, 0, screenH);
		best = considerVertical(best, moving, screenW, 0, screenH);
		if (others != null) {
			for (Bounds other : others) {
				if (other == null) {
					continue;
				}
				best = considerVertical(best, moving, other.x(), other.y(), other.bottom());
				best = considerVertical(best, moving, other.centerX(), other.y(), other.bottom());
				best = considerVertical(best, moving, other.right(), other.y(), other.bottom());
			}
		}
		return best;
	}

	private static Candidate considerVertical(Candidate best, Bounds moving, int target, int targetStart, int targetEnd) {
		int[] sources = {moving.x(), moving.centerX(), moving.right()};
		for (int source : sources) {
			int delta = target - source;
			int distance = Math.abs(delta);
			if (distance > GUIDE_DISTANCE) {
				continue;
			}
			if (best != null && distance >= best.distance) {
				continue;
			}
			int start = Math.min(moving.y(), targetStart);
			int end = Math.max(moving.bottom(), targetEnd);
			Guide guide = new Guide(true, target, start, end);
			best = new Candidate(delta, distance, guide);
		}
		return best;
	}

	private static Candidate bestHorizontal(Bounds moving, Collection<Bounds> others, int screenW, int screenH) {
		Candidate best = null;
		best = considerHorizontal(best, moving, 0, 0, screenW);
		best = considerHorizontal(best, moving, screenH / 2, 0, screenW);
		best = considerHorizontal(best, moving, screenH, 0, screenW);
		if (others != null) {
			for (Bounds other : others) {
				if (other == null) {
					continue;
				}
				best = considerHorizontal(best, moving, other.y(), other.x(), other.right());
				best = considerHorizontal(best, moving, other.centerY(), other.x(), other.right());
				best = considerHorizontal(best, moving, other.bottom(), other.x(), other.right());
			}
		}
		return best;
	}

	private static Candidate considerHorizontal(Candidate best, Bounds moving, int target, int targetStart, int targetEnd) {
		int[] sources = {moving.y(), moving.centerY(), moving.bottom()};
		for (int source : sources) {
			int delta = target - source;
			int distance = Math.abs(delta);
			if (distance > GUIDE_DISTANCE) {
				continue;
			}
			if (best != null && distance >= best.distance) {
				continue;
			}
			int start = Math.min(moving.x(), targetStart);
			int end = Math.max(moving.right(), targetEnd);
			Guide guide = new Guide(false, target, start, end);
			best = new Candidate(delta, distance, guide);
		}
		return best;
	}
}
