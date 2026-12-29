package com.etheller.warsmash.launcher;

/**
 * Where a recorded menu or campaign scene stands behind a launcher page, in board units. The picture covers the free
 * area right of the rail (a part of it may lie behind the rail) and is moved, enlarged when it has to be, so that its
 * subject stands where the page wants it: each picture has its own subject, measured from its frames.
 */
public final class ScenePlacement {
	/** The picture's place: its left and top edge and its size; the part outside the view is cut. */
	public final float x, y, w, h;

	private ScenePlacement(final float x, final float y, final float w, final float h) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
	}

	/** Where a campaign page wants the subject of its scene: the middle of the second third of the free area. */
	public static final float CAMPAIGN_TARGET = 0.5f;
	/** How far, in parts of the board's height, a campaign's subject keeps left of the list beside it. */
	private static final float LIST_CLEARANCE = 0.1f;
	/** How far, in parts of the board's height, a subject with a left end keeps right of the rail. */
	private static final float RAIL_CLEARANCE = 0.04f;

	/**
	 * Places a scene's picture on a launcher board: the free area is right of the rail, and a campaign's subject
	 * stands clear of the campaign list where a narrow board puts the list over the middle of the area.
	 */
	public static ScenePlacement onBoard(final String recorded, final LauncherBoard board, final float pictureAspect) {
		final boolean campaign = subject(recorded)[2] == CAMPAIGN_TARGET;
		return place(recorded, board.railW, board.width, board.height, pictureAspect,
				campaign ? board.contentX + board.campaignListX() : board.width,
				// A computer's screen shows the scene as the game draws it: enlarged only as far as it must to cover.
				board.window ? 1 : subject(recorded)[3]);
	}

	/**
	 * The subject of a scene's picture: {x of its middle, y of its top (parts of the picture), where it is wanted across
	 * the free area, the largest enlargement, x of its left end or 0}.
	 */
	static float[] subject(final String recorded) {
		switch (recorded) {
		case "mainmenu":
			// The banner on its post, whole beside the rail: the chain on its crossbar is its left end.
			return new float[] { 0.195f, 0.22f, 1 / 6f, 1, 0.05f };
		case "mainmenu_sd":
			return new float[] { 0.155f, 0.25f, 1 / 6f, 1, 0.04f };
		case "mainmenu_fk":
			// The torn banner before the castle, whole beside the rail.
			return new float[] { 0.13f, 0.17f, 1 / 6f, 1, 0.02f };
		case "mainmenu_tft":
			// The ice spire of Icecrown.
			return new float[] { 0.37f, 0.1f, 0.5f, 1, 0 };
		case "mainmenu_tft_sd":
			return new float[] { 0.39f, 0.1f, 0.5f, 1, 0 };
		case "roc_prologue":
			return campaign(0.30f, 0.60f);
		case "roc_human":
			return campaign(0.355f, 0.18f);
		case "roc_undead":
			return campaign(0.30f, 0.08f);
		case "roc_orc":
			return campaign(0.33f, 0.04f);
		case "roc_nightelf":
			return campaign(0.31f, 0.06f);
		case "fk_human":
			return campaign(0.30f, 0.26f);
		case "fk_undead":
			return campaign(0.26f, 0.22f);
		case "tft_nightelf":
			return campaign(0.25f, 0.05f);
		case "tft_human":
			return campaign(0.24f, 0.08f);
		case "tft_undead":
			return campaign(0.23f, 0.02f);
		case "tft_orc":
			return campaign(0.28f, 0.10f);
		case "roc_prologue_sd":
			return campaign(0.31f, 0.13f);
		case "roc_human_sd":
			return campaign(0.33f, 0.45f);
		case "roc_undead_sd":
			return campaign(0.33f, 0.22f);
		case "roc_orc_sd":
			return campaign(0.32f, 0.15f);
		case "roc_nightelf_sd":
			return campaign(0.31f, 0.05f);
		case "tft_nightelf_sd":
			return campaign(0.35f, 0.12f);
		case "tft_human_sd":
			return campaign(0.255f, 0.26f);
		case "tft_undead_sd":
			return campaign(0.24f, 0.24f);
		case "tft_orc_sd":
			return campaign(0.15f, 0.27f);
		default:
			return new float[] { 0.5f, 0.3f, 0.5f, 1, 0 };
		}
	}

	private static float[] campaign(final float x, final float top) {
		return new float[] { x, top, CAMPAIGN_TARGET, 1.5f, 0 };
	}

	/**
	 * Places a scene's picture.
	 *
	 * @param recorded      the recording's name ("mainmenu", "roc_human_sd")
	 * @param freeX         the left edge of the free area; the area reaches to the right edge of the board
	 * @param width         the board's width
	 * @param height        the board's height
	 * @param pictureAspect the picture's width over its height as it is shown
	 */
	public static ScenePlacement place(final String recorded, final float freeX, final float width,
			final float height, final float pictureAspect) {
		return place(recorded, freeX, width, height, pictureAspect, width);
	}

	/** @param clearRight where something stands over the free area that the subject keeps left of */
	public static ScenePlacement place(final String recorded, final float freeX, final float width,
			final float height, final float pictureAspect, final float clearRight) {
		return place(recorded, freeX, width, height, pictureAspect, clearRight, subject(recorded)[3]);
	}

	private static ScenePlacement place(final String recorded, final float freeX, final float width,
			final float height, final float pictureAspect, final float clearRight, final float enlargement) {
		final float[] subject = subject(recorded);
		final float freeW = Math.max(1, width - freeX);
		final float anchor = subject[0];
		float target = freeX + (subject[2] * freeW);
		if (clearRight < width) {
			target = Math.max(freeX + (freeW / 6), Math.min(target, clearRight - (LIST_CLEARANCE * height)));
		}
		final float cover = Math.max(freeW, height * pictureAspect);
		// Enlarged only as far as the subject needs to reach its place with the picture still covering the area.
		float needed = cover;
		if (anchor > 0) {
			needed = Math.max(needed, (target - freeX) / anchor);
		}
		if (anchor < 1) {
			needed = Math.max(needed, ((freeX + freeW) - target) / (1 - anchor));
		}
		final float w = Math.min(needed, cover * enlargement);
		if (subject[4] > 0) {
			target = Math.max(target, freeX + (RAIL_CLEARANCE * height) + ((anchor - subject[4]) * w));
		}
		final float h = w / pictureAspect;
		final float x = Math.max((freeX + freeW) - w, Math.min(freeX, target - (anchor * w)));
		// An enlarged picture keeps the top of its subject where it stood, so a head high in the picture stays whole.
		final float y = subject[1] * (height - h);
		return new ScenePlacement(x, y, w, h);
	}

	/** Where the subject stands across the board once placed, for checks. */
	public float subjectX(final String recorded) {
		final float[] subject = subject(recorded);
		return this.x + (subject[0] * this.w);
	}

	/** Where a subject's left end stands across the board once placed, for checks. */
	public float leftEndX(final String recorded) {
		return this.x + (subject(recorded)[4] * this.w);
	}

	/**
	 * The part of the picture inside a view, as texture coordinates {u, v, u2, v2} of the picture, and the view's part
	 * it is drawn on {x, y, w, h}; null when nothing of it is in the view.
	 */
	public float[][] visible(final float viewX, final float viewY, final float viewW, final float viewH) {
		final float left = Math.max(viewX, this.x);
		final float top = Math.max(viewY, this.y);
		final float right = Math.min(viewX + viewW, this.x + this.w);
		final float bottom = Math.min(viewY + viewH, this.y + this.h);
		if ((right <= left) || (bottom <= top)) {
			return null;
		}
		final float u = (left - this.x) / this.w;
		final float u2 = (right - this.x) / this.w;
		return new float[][] { { u, (top - this.y) / this.h, u2, (bottom - this.y) / this.h },
			{ left, top, right - left, bottom - top } };
	}
}
