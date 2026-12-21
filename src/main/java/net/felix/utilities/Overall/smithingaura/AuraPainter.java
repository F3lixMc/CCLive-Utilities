package net.felix.utilities.Overall.smithingaura;

/**
 * Draws slot decorations and auras out of colored triangles. Independent of the target, so the GUI and the
 * item in the hand share the same effects. Coordinates are y-down, one slot is 16 units wide.
 */
final class AuraPainter {
	private static final float TAU = (float) (Math.PI * 2);
	private static final int WHITE = 0xFFFFFF;
	/** Half of the 18x18 slot. Shimmer is clipped to this square. */
	private static final float SLOT_HALF = 9f;

	/** Receives triangles that are always wound counterclockwise on screen. */
	interface Sink {
		void triangle(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3);
	}

	private final Sink sink;
	private final ItemSmithingState state;
	private final int color;
	private final boolean rainbow;
	private final float time;
	private final int seed;
	private final float x;
	private final float y;
	/** 0..1 factors from the two config sliders. */
	private final float auraIntensity;
	private final float slotIntensity;
	/** While set, triangles are clamped to the slot square. Used by shimmer only. */
	private boolean clipToSlot;

	/** Full intensity. */
	AuraPainter(Sink sink, ItemSmithingState state, int color, boolean rainbow, float time, int seed, float x, float y) {
		this(sink, state, color, rainbow, time, seed, x, y, 1, 1);
	}

	/** {@code x}/{@code y}: center of the effect. {@code time} in seconds. */
	AuraPainter(Sink sink, ItemSmithingState state, int color, boolean rainbow, float time, int seed, float x, float y,
			float auraIntensity, float slotIntensity) {
		this.sink = sink;
		this.state = state;
		this.color = color;
		this.rainbow = rainbow && state == ItemSmithingState.STAR;
		// Offset per item, so neighboring slots do not animate in lockstep.
		this.time = time + random(seed, 99) * 40;
		this.seed = seed;
		this.x = x;
		this.y = y;
		this.auraIntensity = Math.clamp(auraIntensity, 0, 1);
		this.slotIntensity = Math.clamp(slotIntensity, 0, 1);
	}

	// ---- Slot decoration (normal blending) ----

	void slotPlate() {
		float k = slotIntensity;
		int dark = mix(0x08080C, color, 0.22f);
		int bright = mix(0x101018, color, state == ItemSmithingState.TITAN ? 0.45f : 0.6f);
		boolean fromTop = state == ItemSmithingState.FROST || state == ItemSmithingState.LIGHTNING;
		int top = argb(fromTop ? bright : dark, 0.85f * k);
		int bottom = argb(fromTop ? dark : bright, 0.85f * k);
		if (state == ItemSmithingState.STAR) {
			top = argb(0x070317, 0.94f * k);
			bottom = argb(0x240A48, 0.94f * k);
		}
		quad(-8, -8, top, -8, 8, bottom, 8, 8, bottom, 8, -8, top);
		for (int i = 0; i < 4; i++) {
			edge(i, argb(edgeColor(i / 4f), k), argb(edgeColor((i + 1) / 4f), k), 8, 1);
		}
		// Lava, dragon and titan only have their flame/shimmer animation here: no spikes, claws or plates.
		switch (state) {
			case FROST -> {
				// Ice shards growing in from the corners.
				int tip = argb(mix(color, WHITE, 0.75f), 0.95f * k);
				int base = argb(mix(color, WHITE, 0.3f), 0.95f * k);
				for (int i = 0; i < 4; i++) {
					corner(i, 8, 8, base, 2, 8, base, 7, 6, tip);
					corner(i, 8, 8, base, 8, 1, base, 6, 6, tip);
				}
			}
			case DEMON -> {
				// Fangs at the bottom.
				for (int i = 2; i < 4; i++) {
					corner(i, 9, 8, argb(mix(color, WHITE, 0.35f), k),
							9, 6, argb(color, k), 4, 8, argb(mix(color, 0, 0.5f), k));
				}
			}
			case LIGHTNING -> {
				for (int i = 0; i < 4; i++) {
					corner(i, 9, 9, argb(WHITE, k), 4, 9, argb(color, k), 9, 4, argb(color, k));
				}
			}
			case STAR -> {
				for (int i = 0; i < 4; i++) {
					int tint = edgeColor(i / 4f);
					edge(i, argb(tint, 0.55f * k), argb(edgeColor((i + 1) / 4f), 0.55f * k), 9, 1);
					star(cornerX(i) * 8, cornerY(i) * 8, 2.8f + 0.6f * wave(1.1f, i), 0, mix(tint, WHITE, 0.6f), k);
				}
			}
			default -> {
			}
		}
	}

	// ---- Aura behind the item (additive blending) ----

	void auraBack(float strength) {
		float aura = strength * auraIntensity;
		float slot = strength * slotIntensity;
		float pulse = 0.5f + 0.5f * wave(0.5f, 0);
		if (state == ItemSmithingState.STAR) {
			starBack(strength, pulse);
			return;
		}
		glow(0, 0, 9, color, (0.22f + 0.1f * pulse) * aura);
		switch (state) {
			case LAVA -> glow(0, 5, 7, 0xFF7A18, 0.4f * aura);
			case DRAGON -> rays(6, 8, 0.25f, 0.28f * slot);
			case DEMON -> {
				for (int i = 0; i < 6; i++) {
					float angle = -time * 1.3f + i * TAU / 6;
					float radius = 4 + 1.5f * wave(0.4f, i);
					glow(cos(angle) * radius, sin(angle) * radius, 5, i % 2 == 0 ? color : 0x5A00FF, 0.36f * aura);
				}
			}
			case LIGHTNING -> {
				float flash = Math.max(0, wave(1.7f, 1) * wave(2.9f, 2));
				glow(0, 0, 9, WHITE, 0.45f * flash * aura);
			}
			case TITAN -> rays(4, 8, 0.35f, 0.3f * slot);
			case FROST -> rays(6, 8, 0.12f, 0.25f * slot);
			default -> {
			}
		}
	}

	private void starBack(float strength, float pulse) {
		float aura = strength * auraIntensity;
		float slot = strength * slotIntensity;
		glow(0, 0, 11, edgeColor(0), (0.3f + 0.12f * pulse) * aura);
		rays(9, 10.5f, 0.55f, 0.6f * slot);
		rays(7, 8, -0.8f, 0.4f * slot);
		float phase = fract(time * 0.65f);
		ring(2 + 8 * phase, 1.2f, edgeColor(phase), (1 - phase) * 0.8f * slot);
	}

	// ---- Particles in front of the item (additive blending) ----

	void auraFront(float strength) {
		float s = strength * slotIntensity;
		switch (state) {
			case FROST -> {
				for (int i = 0; i < 6; i++) {
					float phase = fract(time * 0.28f + random(seed, i));
					float px = -10 + 20 * random(seed, i + 10) + 1.5f * wave(0.5f, i);
					star(px, -11 + 22 * phase, 1.9f, time * 0.6f + i, mix(color, WHITE, 0.7f), fade(phase) * 0.9f * s);
				}
			}
			case LAVA -> embers(7, 0xFFB040, s);
			case DRAGON -> {
				embers(9, mix(color, 0xFFE060, 0.4f), s);
				orbit(2, 10.5f, 1.6f, 2.6f, s);
			}
			case DEMON -> {
				for (int i = 0; i < 7; i++) {
					float phase = fract(time * 0.45f + random(seed, i));
					float angle = TAU * random(seed, i + 20) + phase * 2.5f;
					float radius = 12 * (1 - phase);
					glow(cos(angle) * radius, sin(angle) * radius, 1.6f, mix(color, WHITE, 0.3f), fade(phase) * s);
				}
			}
			case LIGHTNING -> {
				int frame = (int) (time * 7);
				for (int i = 0; i < 3; i++) {
					// Every bolt is lit about half of the time and jumps to a new place per frame.
					if (random(seed + frame, i) < 0.5f) {
						bolt(frame * 7 + i, s);
					}
				}
			}
			case STAR -> {
				orbit(4, 9, 1.5f, 2.6f, s);
				orbit(3, 10.5f, -1.1f, 2, s * 0.9f);
				for (int i = 0; i < 8; i++) {
					float phase = fract(time * 0.55f + random(seed, i + 30));
					float angle = TAU * random(seed, i + 40);
					float radius = 4 + 7 * phase;
					line(cos(angle) * radius, sin(angle) * radius, cos(angle) * (radius - 2), sin(angle) * (radius - 2),
							0.7f, mix(edgeColor(phase), WHITE, 0.4f), fade(phase) * s, 0);
				}
				float flare = Math.max(0, wave(0.35f, 3));
				star(0, 0, 6 + 4 * flare, 0.2f * wave(0.2f, 0), WHITE, 0.4f * flare * s);
			}
		}
		auraShimmer(strength);
	}

	/** Sparkles (and Titan's sheen). Clipped to the slot, unlike embers that may rise above it. */
	void auraShimmer(float strength) {
		float s = strength * slotIntensity;
		switch (state) {
			case FROST -> glimmer(3, 0.45f, s);
			case TITAN -> {
				// Sheen sweeping diagonally across the item.
				float phase = fract(time * 0.4f);
				if (phase < 0.5f) {
					sheen(-7 + 28 * phase, 0.5f * fade(phase * 2) * s);
				}
				glimmer(4, 0.6f, s);
			}
			case LIGHTNING -> glimmer(3, 1.1f, s);
			case STAR -> glimmer(9, 0.8f, s);
			default -> {
			}
		}
	}

	int contourColor(float direction) {
		return rainbow ? hue(direction + time * 0.35f) : state == ItemSmithingState.TITAN ? mix(color, WHITE, 0.25f) : color;
	}

	/** Strength of the outline, breathing. Lightning trembles instead, without jumps. */
	float contourPulse() {
		return state == ItemSmithingState.LIGHTNING ? 1 + 0.1f * wave(2.3f, 1) * wave(3.7f, 2) : 1 + 0.15f * wave(0.5f, 0);
	}

	/** Soft spot for models without an outline (shield, trident). */
	void surfaceGlow(float radius, int index, float strength) {
		glow(0, 0, radius, contourColor(index / 12f),
				strength * auraIntensity * (0.75f + 0.25f * wave(0.7f, index)));
	}

	/** Particle that starts at a point on the outline of the item in the hand. */
	void contourParticle(int index, float strength) {
		float phase = fract(time * (0.35f + 0.3f * random(seed, index + 5)) + random(seed, index));
		float alpha = fade(phase) * strength * auraIntensity;
		int bright = mix(contourColor(index / 12f), WHITE, 0.5f);
		switch (state) {
			case FROST -> star(1.5f * wave(0.4f, index), 5 * phase, 1.3f, time + index, bright, alpha);
			case LAVA, DRAGON -> glow(1.2f * wave(0.6f, index), -6 * phase, 1.2f, bright, alpha);
			case DEMON -> glow(2 * wave(0.5f, index), 2 * wave(0.4f, index + 3) - 2 * phase, 1.6f, color, alpha);
			case TITAN -> star(0, 0, 1.8f * fade(phase), 0, bright, alpha);
			case LIGHTNING -> {
				// Bolts span several points, see lightningBolt.
			}
			case STAR -> star(wave(0.3f, index), wave(0.25f, index + 2), 2.4f * fade(phase), phase * 1.5f, bright, alpha);
		}
	}

	/** Forked bolt from the origin to a point: white core, colored halo, thinner towards the end. */
	void lightningBolt(float toX, float toY, int variant, float alpha) {
		boltPath(0, 0, toX, toY, variant, 1, alpha, 2);
	}

	private void boltPath(float fromX, float fromY, float toX, float toY, int variant, float width, float alpha, int forks) {
		int segments = forks > 0 ? 7 : 4;
		float dx = toX - fromX;
		float dy = toY - fromY;
		float lastX = fromX;
		float lastY = fromY;
		for (int i = 1; i <= segments; i++) {
			float along = i / (float) segments;
			// Sharp zigzag: alternating sides with random depth, the end points stay fixed.
			float side = i == segments ? 0 : (i % 2 == 0 ? 1 : -1) * (0.04f + 0.11f * random(variant, i));
			float nextX = fromX + dx * along - dy * side;
			float nextY = fromY + dy * along + dx * side;
			float thickness = width * (1 - 0.6f * along);
			line(lastX, lastY, nextX, nextY, 1.5f * thickness, color, 0.4f * alpha, 0.4f * alpha);
			line(lastX, lastY, nextX, nextY, 0.45f * thickness, mix(color, WHITE, 0.85f), alpha, alpha);
			if (forks > 0 && (i == 2 || i == 4)) {
				float turn = (random(variant, i + 20) < 0.5f ? -1 : 1) * (0.5f + 0.4f * random(variant, i + 30));
				float length = 0.45f * (1 - 0.5f * along);
				boltPath(nextX, nextY, nextX + (dx * cos(turn) - dy * sin(turn)) * length,
						nextY + (dx * sin(turn) + dy * cos(turn)) * length, variant + i * 13, thickness * 0.6f, alpha * 0.8f, 0);
			}
			lastX = nextX;
			lastY = nextY;
		}
	}

	// ---- Building blocks ----

	private void embers(int count, int tint, float strength) {
		for (int i = 0; i < count; i++) {
			float phase = fract(time * (0.4f + 0.25f * random(seed, i + 5)) + random(seed, i));
			float px = -8 + 16 * random(seed, i + 10) + 2.5f * wave(0.7f, i) * phase;
			glow(px, 8 - 20 * phase, 1.7f, tint, fade(phase) * strength);
		}
	}

	private void orbit(int count, float radius, float speed, float size, float strength) {
		float direction = Math.signum(speed);
		for (int i = 0; i < count; i++) {
			float angle = time * speed + i * TAU / count;
			int tint = mix(edgeColor(i / (float) count), WHITE, 0.45f);
			star(cos(angle) * radius, sin(angle) * radius, size, angle, tint, strength);
			for (int s = 0; s < 4; s++) {
				float a1 = angle - direction * s * 0.16f;
				float a2 = angle - direction * (s + 1) * 0.16f;
				line(cos(a1) * radius, sin(a1) * radius, cos(a2) * radius, sin(a2) * radius, 0.7f, tint,
						0.6f * (1 - s / 4f) * strength, 0.6f * (1 - (s + 1) / 4f) * strength);
			}
		}
	}

	private void glimmer(int count, float speed, float strength) {
		clipToSlot(() -> {
			for (int i = 0; i < count; i++) {
				float cycle = time * speed + random(seed, i + 60);
				int round = (int) Math.floor(cycle);
				float phase = cycle - round;
				float px = -10 + 20 * random(seed + round * 31, i + 70);
				float py = -10 + 20 * random(seed + round * 31, i + 80);
				star(px, py, 3.2f * fade(phase), 0, mix(edgeColor(i / (float) count), WHITE, 0.6f),
						fade(phase) * strength);
			}
		});
	}

	private void sheen(float center, float alpha) {
		clipToSlot(() -> {
			int light = argb(WHITE, alpha);
			int clear = argb(WHITE, 0);
			quad(center - 5, 8, clear, center - 3, 8, light, center + 5, -8, light, center + 3, -8, clear);
			quad(center - 3, 8, light, center - 1, 8, clear, center + 7, -8, clear, center + 5, -8, light);
		});
	}

	/** Runs drawing with every triangle clamped to the 18x18 slot, so shimmer cannot spill over. */
	private void clipToSlot(Runnable body) {
		boolean previous = clipToSlot;
		clipToSlot = true;
		try {
			body.run();
		} finally {
			clipToSlot = previous;
		}
	}

	private void bolt(int variant, float strength) {
		float angle = TAU * random(seed + variant, 1);
		float sweep = 0.9f + 0.9f * random(seed + variant, 2);
		float lastX = cos(angle) * 10;
		float lastY = sin(angle) * 10;
		for (int i = 1; i <= 5; i++) {
			float a = angle + sweep * i / 5;
			float radius = 7.5f + 4f * random(seed + variant, i + 3);
			float nextX = cos(a) * radius;
			float nextY = sin(a) * radius;
			line(lastX, lastY, nextX, nextY, 2.2f, color, 0.45f * strength, 0.45f * strength);
			line(lastX, lastY, nextX, nextY, 0.7f, mix(color, WHITE, 0.8f), strength, strength);
			lastX = nextX;
			lastY = nextY;
		}
	}

	private void rays(int count, float length, float speed, float alpha) {
		for (int i = 0; i < count; i++) {
			float angle = time * speed + i * TAU / count;
			float width = 0.16f + 0.06f * wave(0.6f, i);
			float reach = length * (0.8f + 0.2f * wave(0.8f, i + 2));
			int tint = edgeColor(i / (float) count);
			int clear = argb(tint, 0);
			tri(0, 0, argb(mix(tint, WHITE, 0.3f), alpha), cos(angle - width) * reach, sin(angle - width) * reach, clear,
					cos(angle + width) * reach, sin(angle + width) * reach, clear);
		}
	}

	private void ring(float radius, float width, int tint, float alpha) {
		int segments = 24;
		for (int i = 0; i < segments; i++) {
			float a1 = TAU * i / segments;
			float a2 = TAU * (i + 1) / segments;
			ringPart(a1, a2, radius, radius - width, argb(tint, alpha));
			ringPart(a1, a2, radius, radius + width, argb(tint, alpha));
		}
	}

	private void ringPart(float a1, float a2, float radius, float fadeRadius, int lit) {
		int clear = lit & 0xFFFFFF;
		quad(cos(a1) * radius, sin(a1) * radius, lit, cos(a2) * radius, sin(a2) * radius, lit,
				cos(a2) * fadeRadius, sin(a2) * fadeRadius, clear, cos(a1) * fadeRadius, sin(a1) * fadeRadius, clear);
	}

	private void glow(float px, float py, float radius, int tint, float alpha) {
		int segments = radius > 4 ? 16 : 6;
		// A middle ring at 35 % alpha bends the linear falloff into a soft one.
		int center = argb(tint, alpha);
		int middle = argb(tint, alpha * 0.35f);
		int rim = argb(tint, 0);
		for (int i = 0; i < segments; i++) {
			float cos1 = cos(TAU * i / segments) * radius;
			float sin1 = sin(TAU * i / segments) * radius;
			float cos2 = cos(TAU * (i + 1) / segments) * radius;
			float sin2 = sin(TAU * (i + 1) / segments) * radius;
			tri(px, py, center, px + cos1 / 2, py + sin1 / 2, middle, px + cos2 / 2, py + sin2 / 2, middle);
			quad(px + cos1 / 2, py + sin1 / 2, middle, px + cos1, py + sin1, rim,
					px + cos2, py + sin2, rim, px + cos2 / 2, py + sin2 / 2, middle);
		}
	}

	private void star(float px, float py, float size, float rotation, int tint, float alpha) {
		int center = argb(mix(tint, WHITE, 0.5f), alpha);
		int tip = argb(tint, alpha * 0.25f);
		float side = TAU / 8;
		float inner = size * 0.24f;
		for (int i = 0; i < 4; i++) {
			float angle = rotation + i * TAU / 4;
			float tipX = px + cos(angle) * size;
			float tipY = py + sin(angle) * size;
			tri(px, py, center, px + cos(angle - side) * inner, py + sin(angle - side) * inner, center, tipX, tipY, tip);
			tri(px, py, center, px + cos(angle + side) * inner, py + sin(angle + side) * inner, center, tipX, tipY, tip);
		}
	}

	private void line(float x1, float y1, float x2, float y2, float width, int tint, float alpha1, float alpha2) {
		float dx = x2 - x1;
		float dy = y2 - y1;
		float length = (float) Math.sqrt(dx * dx + dy * dy);
		if (length < 0.001f) {
			return;
		}
		float nx = -dy / length * width / 2;
		float ny = dx / length * width / 2;
		int c1 = argb(tint, alpha1);
		int c2 = argb(tint, alpha2);
		quad(x1 + nx, y1 + ny, c1, x1 - nx, y1 - ny, c1, x2 - nx, y2 - ny, c2, x2 + nx, y2 + ny, c2);
	}

	/** Side 0 = top, then clockwise. {@code inset} is the distance of the inner border from the center. */
	private void edge(int side, int from, int to, float inset, float width) {
		float outer = inset + width;
		switch (side) {
			case 0 -> quad(-outer, -outer, from, -outer, -inset, from, outer, -inset, to, outer, -outer, to);
			case 1 -> quad(inset, -inset, from, inset, inset, to, outer, inset, to, outer, -inset, from);
			case 2 -> quad(outer, inset, from, -outer, inset, to, -outer, outer, to, outer, outer, from);
			default -> quad(-outer, inset, from, -inset, inset, from, -inset, -inset, to, -outer, -inset, to);
		}
	}

	/** Triangle given for the lower right corner, mirrored into corner 0 (upper left) to 3 (lower left), clockwise. */
	private void corner(int corner, float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
		float sx = cornerX(corner);
		float sy = cornerY(corner);
		tri(x1 * sx, y1 * sy, c1, x2 * sx, y2 * sy, c2, x3 * sx, y3 * sy, c3);
	}

	private static float cornerX(int corner) {
		return corner == 0 || corner == 3 ? -1 : 1;
	}

	private static float cornerY(int corner) {
		return corner < 2 ? -1 : 1;
	}

	private void quad(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3,
			float x4, float y4, int c4) {
		tri(x1, y1, c1, x2, y2, c2, x3, y3, c3);
		tri(x1, y1, c1, x3, y3, c3, x4, y4, c4);
	}

	private void tri(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
		if (((c1 | c2 | c3) >>> 24) == 0) {
			return;
		}
		if (clipToSlot) {
			clipAndEmit(x1, y1, c1, x2, y2, c2, x3, y3, c3);
			return;
		}
		emit(x1, y1, c1, x2, y2, c2, x3, y3, c3);
	}

	/** Clips a shimmer triangle to the slot and fans the resulting polygon out as triangles. */
	private void clipAndEmit(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
		// Keep the input winding consistent, so the clipped polygon can be fanned from its first vertex.
		float cross = (x2 - x1) * (y3 - y1) - (y2 - y1) * (x3 - x1);
		if (cross > 0) {
			float swapX = x2;
			float swapY = y2;
			int swapColor = c2;
			x2 = x3;
			y2 = y3;
			c2 = c3;
			x3 = swapX;
			y3 = swapY;
			c3 = swapColor;
		}
		float[] xs = new float[MAX_CLIP_VERTICES];
		float[] ys = new float[MAX_CLIP_VERTICES];
		int[] colors = new int[MAX_CLIP_VERTICES];
		int count = clipTriangle(xs, ys, colors, SLOT_HALF, x1, y1, c1, x2, y2, c2, x3, y3, c3);
		for (int i = 1; i + 1 < count; i++) {
			emit(xs[0], ys[0], colors[0], xs[i], ys[i], colors[i], xs[i + 1], ys[i + 1], colors[i + 1]);
		}
	}

	/** Emits a triangle with the winding the GUI pipeline expects. */
	private void emit(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
		float cross = (x2 - x1) * (y3 - y1) - (y2 - y1) * (x3 - x1);
		if (cross > 0) {
			sink.triangle(x + x1, y + y1, c1, x + x3, y + y3, c3, x + x2, y + y2, c2);
		} else {
			sink.triangle(x + x1, y + y1, c1, x + x2, y + y2, c2, x + x3, y + y3, c3);
		}
	}

	/** A triangle clipped by a square gains at most one vertex per side. */
	private static final int MAX_CLIP_VERTICES = 7;

	/**
	 * Sutherland-Hodgman clip of one triangle against {@code [-half, half]^2}. Writes the resulting
	 * polygon (0 to 7 vertices) clockwise into the arrays and interpolates colors along cut edges.
	 * The arrays must hold at least {@link #MAX_CLIP_VERTICES} entries.
	 */
	static int clipTriangle(float[] outX, float[] outY, int[] outColor, float half,
			float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
		outX[0] = x1;
		outY[0] = y1;
		outColor[0] = c1;
		outX[1] = x2;
		outY[1] = y2;
		outColor[1] = c2;
		outX[2] = x3;
		outY[2] = y3;
		outColor[2] = c3;
		float[] tx = new float[MAX_CLIP_VERTICES];
		float[] ty = new float[MAX_CLIP_VERTICES];
		int[] tc = new int[MAX_CLIP_VERTICES];
		int count = 3;
		count = clipEdge(outX, outY, outColor, count, true, -half, true, tx, ty, tc);
		count = clipEdge(tx, ty, tc, count, true, half, false, outX, outY, outColor);
		count = clipEdge(outX, outY, outColor, count, false, -half, true, tx, ty, tc);
		return clipEdge(tx, ty, tc, count, false, half, false, outX, outY, outColor);
	}

	/** Clips one polygon edge pair against a single axis-aligned plane. */
	private static int clipEdge(float[] srcX, float[] srcY, int[] srcColor, int count, boolean xAxis, float limit,
			boolean keepGreater, float[] outX, float[] outY, int[] outColor) {
		int written = 0;
		for (int i = 0; i < count; i++) {
			int previous = (i + count - 1) % count;
			float prevX = srcX[previous];
			float prevY = srcY[previous];
			int prevColor = srcColor[previous];
			float curX = srcX[i];
			float curY = srcY[i];
			int curColor = srcColor[i];
			float prevValue = xAxis ? prevX : prevY;
			float curValue = xAxis ? curX : curY;
			boolean prevInside = keepGreater ? prevValue >= limit : prevValue <= limit;
			boolean curInside = keepGreater ? curValue >= limit : curValue <= limit;
			if (prevInside != curInside) {
				float t = (limit - prevValue) / (curValue - prevValue);
				outX[written] = prevX + (curX - prevX) * t;
				outY[written] = prevY + (curY - prevY) * t;
				outColor[written] = lerpColor(prevColor, curColor, t);
				written++;
			}
			if (curInside) {
				outX[written] = curX;
				outY[written] = curY;
				outColor[written] = curColor;
				written++;
			}
		}
		return written;
	}

	/** Linear ARGB interpolation, including alpha. */
	static int lerpColor(int from, int to, float t) {
		int a = lerpChannel(from >>> 24, to >>> 24, t);
		int r = lerpChannel(from >> 16 & 255, to >> 16 & 255, t);
		int g = lerpChannel(from >> 8 & 255, to >> 8 & 255, t);
		int b = lerpChannel(from & 255, to & 255, t);
		return a << 24 | r << 16 | g << 8 | b;
	}

	private static int lerpChannel(int from, int to, float t) {
		return Math.clamp(Math.round(from + (to - from) * t), 0, 255);
	}

	private int edgeColor(float position) {
		return rainbow ? hue(position + time * 0.35f) : color;
	}

	private float wave(float frequency, int index) {
		return sin(time * frequency * TAU + index * 1.7f);
	}

	/** 0 at both ends of the phase, 1 in the middle. */
	private static float fade(float phase) {
		return sin(phase * TAU / 2);
	}

	private static float sin(float value) {
		return (float) Math.sin(value);
	}

	private static float cos(float value) {
		return (float) Math.cos(value);
	}

	private static float fract(float value) {
		return value - (float) Math.floor(value);
	}

	/** Deterministic value in [0, 1). */
	static float random(int seed, int index) {
		int h = seed * 374761393 + index * 668265263;
		h = (h ^ (h >>> 13)) * 1274126177;
		h ^= h >>> 16;
		return (h & 0xFFFF) / 65536f;
	}

	private static int argb(int rgb, float alpha) {
		return Math.round(Math.clamp(alpha, 0f, 1f) * 255) << 24 | rgb & 0xFFFFFF;
	}

	private static int mix(int from, int to, float amount) {
		int r = Math.round((from >> 16 & 255) * (1 - amount) + (to >> 16 & 255) * amount);
		int g = Math.round((from >> 8 & 255) * (1 - amount) + (to >> 8 & 255) * amount);
		int b = Math.round((from & 255) * (1 - amount) + (to & 255) * amount);
		return r << 16 | g << 8 | b;
	}

	private static int hue(float position) {
		float h = fract(position) * 6;
		float r = Math.clamp(Math.abs(h - 3) - 1, 0f, 1f);
		float g = Math.clamp(2 - Math.abs(h - 2), 0f, 1f);
		float b = Math.clamp(2 - Math.abs(h - 4), 0f, 1f);
		return Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
	}
}
