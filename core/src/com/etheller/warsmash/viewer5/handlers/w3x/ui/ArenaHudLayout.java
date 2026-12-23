package com.etheller.warsmash.viewer5.handlers.w3x.ui;

/**
 * Where everything of the Hero Arena console stands, in screen pixels with y up from the bottom of the game's
 * viewport. Sizes are density-independent pixels of one of two forms: a tablet shows 924 of them across its height, a
 * phone 411, so a button is as large under the thumb on every screen of the form. A screen too narrow for the console
 * at that size shows more of them, as many as the console takes across, and a small tablet fewer, so that an item
 * slot is never narrower than a finger. The round buttons on the right are
 * one block the player can move and resize; {@link #placeBlock} puts them where the player's layout has the block.
 */
final class ArenaHudLayout {
	static final int INVENTORY_SLOTS = 6;
	/** Spells on the inner arc, then the outer arc for a hero with more. */
	static final int INNER_SLOTS = 4;
	static final int OUTER_SLOTS = 3;
	static final int ABILITY_SLOTS = INNER_SLOTS + OUTER_SLOTS;
	/** A building's commands stand in the card's three rows of four squares, where the round buttons usually are. */
	static final int GRID_COLUMNS = 4;
	static final int GRID_ROWS = 3;
	/** Units of a selection of several: up to six squares above the buffs, the last one "+N" for the rest. */
	static final int ROW_SLOTS = 6;
	/** Buttons of minions no skill made (hired units, an item's): a column left of the spells. */
	static final int MINION_SLOTS = 3;
	private static final float[] INNER_ANGLES = { 180, 150, 120, 90 };
	private static final float INNER_MIDDLE = 135;
	/** The direction of Deny from Attack's middle, in degrees: left and a little below. */
	private static final float DENY_ANGLE = 210;
	private static final float[] OUTER_ANGLES = { 165, 135, 105 };
	private static final float TABLET_HEIGHT_DP = 924;
	private static final float PHONE_HEIGHT_DP = 411;
	/** Wider than this a screen is a phone's: tablets are about 16:10, phones 20:9 and wider. */
	private static final float PHONE_ASPECT = 1.9f;
	private static final float TABLET_MIN_HEIGHT_INCHES = 4f;
	private static final float DENSITY_PPI = 160f;
	/**
	 * How far the boxes round the Attribute Bonus button and the first spell may reach into each other, in
	 * density-independent pixels: the button stands lower, so the circles only touch.
	 */
	private static final float ATTRIBUTE_UNDER_SPELL = 8.5f;
	/** The same where the bars have to leave the middle of the screen anyway: the two stand clear of each other. */
	private static final float ATTRIBUTE_CLEAR_OF_SPELL = 2.5f;
	/** The least a tablet's item slot measures on the glass: 48 density-independent pixels, as wide as a finger. */
	private static final float FINGER_INCHES = 48f / DENSITY_PPI;
	/** The furthest a building's grid goes right of its usual place: short of the buttons at the screen's edge. */
	private static final float GRID_OUT = 10;

	/**
	 * What the system property warsmash.arena.barsFrame forces for the frame of the bars ("race" or "gold"), null for
	 * the skin's own: the race frame with the HD data, the gold plate with the Classic.
	 */
	static Boolean barsFrameOverride() {
		final String value = System.getProperty("warsmash.arena.barsFrame");
		return "race".equals(value) ? Boolean.TRUE : "gold".equals(value) ? Boolean.FALSE : null;
	}

	/** Whether the bars stand in the race frame of the portrait; set before {@link #layout}. */
	boolean raceBars;
	/** How much of {@link #frameRing} the frame's art takes at the bottom: the HD frames are thinner than the ring. */
	float frameBottomShare = 1f;

	boolean tablet;
	float dp;
	float width;
	/** What each side of the screen loses to cut-outs and corners. */
	float side;
	float height;
	final float[] minimap = new float[4];
	final float[] portrait = new float[4];
	final float[] xp = new float[4];
	final float[] hp = new float[4];
	final float[] mana = new float[4];
	/** How far the gold frame round the three bars reaches out of them. */
	float barPad;
	/** How far the race frames reach out of what they frame. */
	float frameRing;
	final float[][] inventory = new float[INVENTORY_SLOTS][4];
	final float[][] grid = new float[GRID_COLUMNS * GRID_ROWS][4];
	/** How far a building's grid lacks room between the bars and its usual right edge, in pixels. */
	private float gridLacks;
	final float[][] row = new float[ROW_SLOTS][4];
	/** Buff icons: the size, the gap, the bottom and the middle x of the row. */
	float buffSize;
	float buffGap;
	float buffBottom;
	float buffMiddle;
	/** The Attribute Bonus button right of the bars: middle x, middle y, radius. */
	final float[] attribute = new float[3];
	/** The block of round buttons as it usually stands: x, y, width, height. */
	final float[] blockUsual = new float[4];
	/** The block where the player's layout has it. */
	final float[] block = new float[4];
	/** Attack: middle x, middle y, radius; then each spell slot. */
	final float[] attack = new float[3];
	/** Deny, the small button beside Attack: middle x, middle y, radius. */
	final float[] deny = new float[3];
	final float[][] abilities = new float[ABILITY_SLOTS][3];
	/** The minion buttons beside the inner arc, and further out for a hero whose outer arc is shown. */
	final float[][] minions = new float[MINION_SLOTS][3];
	final float[][] minionsFar = new float[MINION_SLOTS][3];
	/** How large the block is drawn against its usual size. */
	float blockScale = 1;
	private final float[] usualAttack = new float[3];
	private final float[] usualDeny = new float[3];
	private final float[][] usualAbilities = new float[ABILITY_SLOTS][3];
	private final float[][] usualMinions = new float[MINION_SLOTS][3];
	private final float[][] usualMinionsFar = new float[MINION_SLOTS][3];

	/**
	 * Whether a screen of this many pixels is laid out as a tablet (else as a phone). Some phones tell a pixel density
	 * far below their real one, so a screen of a phone's shape is a tablet's only when the system's own scale agrees that
	 * it is that tall, as on a wide monitor.
	 *
	 * @param ppi the pixels per inch the screen tells
	 * @param density the system's pixels per density-independent pixel
	 */
	static boolean isTablet(final float widthPx, final float heightPx, final float ppi, final float density) {
		final boolean phoneShape = (widthPx / Math.max(1f, heightPx)) >= PHONE_ASPECT;
		final float finest = phoneShape ? Math.max(ppi, density * DENSITY_PPI) : ppi;
		return (heightPx / Math.max(1f, finest)) >= TABLET_MIN_HEIGHT_INCHES;
	}

	/** @param framed whether the frames of the races are there, as with the HD data */
	void setFrames(final boolean framed) {
		final Boolean forced = barsFrameOverride();
		this.raceBars = forced != null ? forced : framed;
		this.frameBottomShare = framed ? 0.85f : 1f;
	}

	/** Lays out everything but the player's moves of the block, which stands where it usually does. */
	void layout(final float widthPx, final float heightPx, final float ppi, final float density) {
		layout(widthPx, heightPx, ppi, density, 1f);
	}

	/**
	 * @param skillGap how far the four spell buttons spread along their arc against the usual: they keep their distance
	 *            from Attack and the middle of the arc, only the angle between neighbours grows
	 */
	void layout(final float widthPx, final float heightPx, final float ppi, final float density,
			final float skillGap) {
		layout(widthPx, heightPx, ppi, density, skillGap, 0);
	}

	/** @param side how far everything stays from the sides of the screen, clear of its cut-outs and corners */
	void layout(final float widthPx, final float heightPx, final float ppi, final float density,
			final float skillGap, final float side) {
		this.side = side;
		this.width = widthPx;
		this.height = heightPx;
		this.tablet = isTablet(widthPx, heightPx, ppi, density);
		final boolean t = this.tablet;
		// Laid out once in density-independent pixels to know how many of them the console takes across.
		this.dp = 1;
		this.frameRing = frameRing(t);
		final float usualDp = heightPx / (t ? TABLET_HEIGHT_DP : PHONE_HEIGHT_DP);
		final float wantedDp = t ? Math.max(usualDp, (FINGER_INCHES * ppi) / slot(true)) : usualDp;
		final float takes = leastLeft(t) + rowWidth(t) + barsReach() + d(3) + blockReach(t);
		this.dp = Math.min(wantedDp, (widthPx - (2 * side)) / takes);
		// The minimap is no finger's target: it keeps its share of the screen where the rest is larger than usual.
		final float minimapSize = minimapSize(t) * Math.min(1f, usualDp / this.dp);
		// Its race frame stands round it, as round the portrait, and comes as low as the portrait's.
		this.frameRing = frameRing(t);
		final float edge = (this.frameRing * this.frameBottomShare) + d(2);
		set(this.minimap, side + this.frameRing + d(2), edge, minimapSize, minimapSize);

		final float slot = d(slot(t));
		final float slotGap = d(t ? 6 : 4);
		final float rowWidth = rowWidth(t);
		final float attributeRadius = d(t ? 26 : 24);
		final float attributeGap = (this.raceBars ? this.frameRing : 0) + d(t ? 10 : 8);
		final float minionRadius = d(t ? 26 : 24);
		final float minionGap = d(6);
		// The bars stand in the middle of the screen, or further left on one too narrow for the Attribute Bonus button
		// and the column of minions between them and the spells; with no room there either, those two stand higher.
		final float attributeTakes = attributeGap + (2 * attributeRadius);
		final float minionsTake = minionGap + (2 * minionRadius) + d(4);
		final float rowRoom = widthPx - side - blockReach(t) - rowWidth;
		final float middleLeft = (widthPx - rowWidth) / 2;
		final boolean roomInMiddle = middleLeft <= (rowRoom
				- Math.max(attributeTakes - d(ATTRIBUTE_UNDER_SPELL), minionsTake));
		final float roomyLeft = rowRoom - Math.max(attributeTakes - d(ATTRIBUTE_CLEAR_OF_SPELL), minionsTake);
		final float leastLeft = side + leastLeft(t);
		final boolean roomBesideBars = roomInMiddle || (roomyLeft >= leastLeft);
		final float left = roomInMiddle ? middleLeft : Math.min(middleLeft, Math.max(leastLeft, roomyLeft));
		// The race's frame round the portrait, and round the bars when they are framed alike, reaches this far out of
		// what it frames; the console stands this far over the screen's edge.
		final float bottom = (this.frameRing * this.frameBottomShare) + d(2);
		final float manaHeight = d(t ? 16 : 12);
		final float hpHeight = d(t ? 20 : 15);
		final float xpHeight = d(t ? 8 : 6);
		// The three bars stand edge to edge, with only the gold line between Health and Mana.
		final float barGap = d(1.5f);
		this.barPad = d(2);
		// The race frame round the bars lies wholly outside them, so the bars keep their height; the frame's top takes
		// room under the inventory, and its bottom stands as low as the portrait's.
		final float raceBars = this.raceBars ? (this.frameRing * this.frameBottomShare) + d(1) : 0;
		final float manaBottom = bottom;
		set(this.mana, left, manaBottom, rowWidth, manaHeight);
		set(this.hp, left, manaBottom + manaHeight + barGap, rowWidth, hpHeight);
		set(this.xp, left, this.hp[1] + hpHeight, rowWidth, xpHeight);
		final float inventoryBottom = this.xp[1] + xpHeight + (this.raceBars ? raceBars : this.barPad) + d(t ? 6 : 4);
		for (int i = 0; i < INVENTORY_SLOTS; i++) {
			set(this.inventory[i], left + (i * (slot + slotGap)), inventoryBottom, slot, slot);
		}
		final float inventoryTop = inventoryBottom + slot;
		this.buffSize = d(t ? 28 : 22);
		this.buffGap = d(t ? 4 : 3);
		this.buffBottom = inventoryTop + d(t ? 6 : 4);
		this.buffMiddle = left + (rowWidth / 2);
		final float rowSlot = d(48);
		final float rowGap = d(4);
		final float rowBottom = this.buffBottom + this.buffSize + d(4);
		for (int i = 0; i < ROW_SLOTS; i++) {
			set(this.row[i], left + (i * (rowSlot + rowGap)), rowBottom, rowSlot, rowSlot);
		}

		// The portrait stands left of the bars: its bottom is level with the mana bar's, its top with the inventory's,
		// and it keeps the width it had when it stopped at the health bar. Its frame and the bars' frame or plate
		// stand clear of each other.
		final float portraitHeight = inventoryTop - manaBottom;
		final float portraitWidth = portraitWidth(t);
		set(this.portrait, left - portraitGap() - portraitWidth, manaBottom, portraitWidth, portraitHeight);

		if (roomBesideBars) {
			this.attribute[0] = left + rowWidth + attributeGap + attributeRadius;
			this.attribute[1] = Math.max(manaBottom + attributeRadius, (this.mana[1] + this.hp[1] + hpHeight) / 2);
		}
		else {
			this.attribute[0] = this.portrait[0] + (portraitWidth / 2);
			this.attribute[1] = inventoryTop + this.frameRing + d(4) + attributeRadius;
		}
		this.attribute[2] = attributeRadius;

		final float attackRadius = attackRadius(t);
		final float spellRadius = spellRadius(t);
		final float outerRadius = d(t ? 26 : 24);
		final float arc = arc(t);
		final float outerArc = d(t ? 232 : 182);
		final float cx = (widthPx - side - blockReach(t)) + arc + spellRadius;
		final float cy = d(t ? 40 : 24) + attackRadius;
		set3(this.usualAttack, cx, cy, attackRadius);
		// Deny stands below and left of Attack, off the arc of the spells: the first one, level with Attack's middle,
		// drops below it when the spells are spread wide.
		final float denyRadius = d(t ? 24 : 20);
		final double denyAngle = Math.toRadians(DENY_ANGLE);
		final float denyDistance = attackRadius + d(9) + denyRadius;
		set3(this.usualDeny, cx + (float) (Math.cos(denyAngle) * denyDistance),
				cy + (float) (Math.sin(denyAngle) * denyDistance), denyRadius);
		final float spread = fittingGap(skillGap, cx, cy, arc, spellRadius, widthPx - side, heightPx, d(6));
		for (int i = 0; i < INNER_SLOTS; i++) {
			final double angle = Math.toRadians(INNER_MIDDLE + ((INNER_ANGLES[i] - INNER_MIDDLE) * spread));
			set3(this.usualAbilities[i], cx + (float) (Math.cos(angle) * arc), cy + (float) (Math.sin(angle) * arc),
					spellRadius);
		}
		final float outerTilt = outerTilt(cx, cy, outerArc, outerRadius, left + rowWidth + d(2), inventoryTop + d(2));
		for (int i = 0; i < OUTER_SLOTS; i++) {
			final double angle = Math.toRadians(OUTER_ANGLES[i] - ((outerTilt * (OUTER_SLOTS - 1 - i)) / (OUTER_SLOTS - 1)));
			set3(this.usualAbilities[INNER_SLOTS + i], cx + (float) (Math.cos(angle) * outerArc),
					cy + (float) (Math.sin(angle) * outerArc), outerRadius);
		}
		// The minion buttons stand in a column left of the inner arc, above the Attribute Bonus button, and left of the
		// outer arc and above the buffs when that is shown.
		final float minionPitch = (2 * minionRadius) + minionGap;
		final float nearX = cx - arc - spellRadius - minionGap - minionRadius;
		final float overBuffs = this.buffBottom + this.buffSize + minionGap + minionRadius;
		final float nearY = roomBesideBars
				? Math.max(cy, this.attribute[1] + attributeRadius + minionGap + minionRadius)
				: overBuffs;
		final float farX = cx - outerArc - outerRadius - minionGap - minionRadius;
		final float farY = Math.max(nearY, overBuffs);
		for (int i = 0; i < MINION_SLOTS; i++) {
			set3(this.usualMinions[i], nearX, nearY + (i * minionPitch), minionRadius);
			set3(this.usualMinionsFar[i], farX, farY + (i * minionPitch), minionRadius);
		}
		// The block's box holds the inner arc; the outer one, shown only for a hero with more spells, may reach past it.
		final float blockLeft = cx - arc - spellRadius;
		final float blockBottom = Math.min(cy - attackRadius, this.usualDeny[1] - denyRadius);
		final float blockRight = cx + attackRadius;
		final float blockTop = cy + arc + spellRadius;
		set(this.blockUsual, blockLeft, blockBottom, blockRight - blockLeft, blockTop - blockBottom);
		final float gridWidth = (GRID_COLUMNS * d(gridCell(t))) + ((GRID_COLUMNS - 1) * d(4));
		this.gridLacks = Math.max(0, (left + rowWidth + barsReach() + d(1)) - (blockRight - gridWidth));
		placeBlock(this.blockUsual);
	}

	/** A square of a building's grid, in density-independent pixels. */
	private static float gridCell(final boolean t) {
		return t ? 56 : 48;
	}

	/** An item slot, in density-independent pixels. */
	private static float slot(final boolean t) {
		return t ? 56 : 48;
	}

	/**
	 * How many degrees the lowest button of the outer arc goes up the arc to stand clear of the item slots, 0 where
	 * they do not reach it; the others follow by their share and the highest one stays.
	 */
	private static float outerTilt(final float cx, final float cy, final float arc, final float radius,
			final float itemsRight, final float itemsTop) {
		final double lowest = Math.toRadians(OUTER_ANGLES[0]);
		final double x = cx + (Math.cos(lowest) * arc);
		final double y = cy + (Math.sin(lowest) * arc);
		if (((x - radius) >= itemsRight) || ((y - radius) >= itemsTop)) {
			return 0;
		}
		final double clear = 180 - Math.toDegrees(Math.asin(Math.min(1, ((itemsTop + radius) - cy) / arc)));
		return (float) Math.max(0, OUTER_ANGLES[0] - clear);
	}

	private float rowWidth(final boolean t) {
		return (INVENTORY_SLOTS * d(slot(t))) + ((INVENTORY_SLOTS - 1) * d(t ? 6 : 4));
	}

	/** As wide as the health bar, the gap over it and an item slot are high together. */
	private float portraitWidth(final boolean t) {
		return d(t ? 20 + 6 + 56 : 15 + 4 + 48);
	}

	/** How far the frame or the plate round the bars reaches out of them. */
	private float barsReach() {
		return this.raceBars ? this.frameRing + d(2) : d(2);
	}

	private float portraitGap() {
		return this.frameRing + barsReach() + d(3);
	}

	private float attackRadius(final boolean t) {
		return d(t ? 44 : 38);
	}

	private float spellRadius(final boolean t) {
		return d(t ? 34 : 28);
	}

	private float arc(final boolean t) {
		return d(t ? 150 : 118);
	}

	/** How far the block of round buttons reaches in from the right edge of the screen. */
	private float blockReach(final boolean t) {
		return d(t ? 64 : 44) + attackRadius(t) + arc(t) + spellRadius(t);
	}

	/** The furthest left the bars can stand with the portrait between them and the minimap. */
	private float leastLeft(final boolean t) {
		final float minimapRight = this.frameRing + d(2) + minimapSize(t) + this.frameRing;
		return minimapRight + d(3) + this.frameRing + portraitWidth(t) + portraitGap();
	}

	/** The same share of the screen's height as the usual console's minimap, on phones as on tablets. */
	private float minimapSize(final boolean t) {
		return d(t ? 200 : 89);
	}

	private float frameRing(final boolean t) {
		return d(t ? 16 : 11);
	}

	/**
	 * The widest spread of the four spell buttons not above the wanted one that keeps every one of them, margin
	 * included, on the screen: on a short screen the lowest button would otherwise leave it at the widest spread.
	 */
	private static float fittingGap(final float wanted, final float cx, final float cy, final float arc,
			final float radius, final float widthPx, final float heightPx, final float margin) {
		float gap = wanted;
		while (gap > 1f) {
			boolean fits = true;
			for (int i = 0; i < INNER_SLOTS; i++) {
				final double angle = Math.toRadians(INNER_MIDDLE + ((INNER_ANGLES[i] - INNER_MIDDLE) * gap));
				final float x = cx + (float) (Math.cos(angle) * arc);
				final float y = cy + (float) (Math.sin(angle) * arc);
				fits &= ((x - radius) >= margin) && ((x + radius) <= (widthPx - margin)) && ((y - radius) >= margin)
						&& ((y + radius) <= (heightPx - margin));
			}
			if (fits) {
				break;
			}
			gap -= 0.01f;
		}
		return Math.max(Math.min(wanted, 1f), gap);
	}

	/**
	 * Moves the block of round buttons, which keeps its shape: everything in it is scaled and shifted from its usual box
	 * to this one.
	 *
	 * @param placed x, y, width and height in pixels
	 */
	void placeBlock(final float[] placed) {
		placeBlock(placed, Float.POSITIVE_INFINITY);
	}

	/** @param edgeButtons the left of the buttons at the screen's edge, which a building's grid goes out no further than */
	void placeBlock(final float[] placed, final float edgeButtons) {
		System.arraycopy(placed, 0, this.block, 0, 4);
		final float scale = placed[2] / this.blockUsual[2];
		this.blockScale = scale;
		move(this.usualAttack, this.attack, placed, scale);
		move(this.usualDeny, this.deny, placed, scale);
		float cell = d(gridCell(this.tablet)) * scale;
		// Beside the bars of a narrow screen the grid goes a little out to the right and closer together; a block the
		// player has moved is where it was put.
		final boolean usual = (Math.abs(placed[0] - this.blockUsual[0]) < 1)
				&& (Math.abs(placed[2] - this.blockUsual[2]) < 1);
		final float lacks = usual ? this.gridLacks : 0;
		final float out = Math.max(0, Math.min(Math.min(lacks, d(GRID_OUT)), edgeButtons - (placed[0] + placed[2])));
		float gap = (d(4) * scale) - ((lacks - out) / (GRID_COLUMNS - 1));
		if (gap < 0) {
			// no room for the whole squares even side by side
			cell += (gap * (GRID_COLUMNS - 1)) / GRID_COLUMNS;
			gap = 0;
		}
		final float gridLeft = (placed[0] + placed[2] + out) - (GRID_COLUMNS * cell) - ((GRID_COLUMNS - 1) * gap);
		for (int r = 0; r < GRID_ROWS; r++) {
			for (int c = 0; c < GRID_COLUMNS; c++) {
				set(this.grid[(r * GRID_COLUMNS) + c], gridLeft + (c * (cell + gap)),
						placed[1] + ((GRID_ROWS - 1 - r) * (cell + gap)), cell, cell);
			}
		}
		for (int i = 0; i < ABILITY_SLOTS; i++) {
			move(this.usualAbilities[i], this.abilities[i], placed, scale);
		}
		for (int i = 0; i < MINION_SLOTS; i++) {
			move(this.usualMinions[i], this.minions[i], placed, scale);
			move(this.usualMinionsFar[i], this.minionsFar[i], placed, scale);
		}
	}

	private void move(final float[] from, final float[] to, final float[] placed, final float scale) {
		to[0] = placed[0] + ((from[0] - this.blockUsual[0]) * scale);
		to[1] = placed[1] + ((from[1] - this.blockUsual[1]) * scale);
		to[2] = from[2] * scale;
	}

	/** The highest point of the block over the stretch of x, or NaN where the block is not under it. */
	float blockTopOver(final float fromX, final float toX) {
		if ((toX < this.block[0]) || (fromX > (this.block[0] + this.block[2]))) {
			return Float.NaN;
		}
		return this.block[1] + this.block[3];
	}

	private float d(final float dps) {
		return dps * this.dp;
	}

	static boolean inside(final float[] rect, final float x, final float y) {
		return (x >= rect[0]) && (x <= (rect[0] + rect[2])) && (y >= rect[1]) && (y <= (rect[1] + rect[3]));
	}

	/** Whether the point is on the round button, or within the slack a thumb needs round a small one. */
	static boolean insideCircle(final float[] circle, final float x, final float y, final float slack) {
		final float dx = x - circle[0];
		final float dy = y - circle[1];
		final float r = circle[2] + slack;
		return ((dx * dx) + (dy * dy)) <= (r * r);
	}

	private static void set(final float[] out, final float x, final float y, final float w, final float h) {
		out[0] = x;
		out[1] = y;
		out[2] = w;
		out[3] = h;
	}

	private static void set3(final float[] out, final float x, final float y, final float r) {
		out[0] = x;
		out[1] = y;
		out[2] = r;
	}
}
