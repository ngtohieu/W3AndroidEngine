package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.LauncherKeys.KEY_EDITION;

import java.io.File;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.launcher.MenuScene;
import com.etheller.warsmash.launcher.BuildOrigin;
import com.etheller.warsmash.launcher.CampaignResult;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.SkinArt;

/**
 * The main menu (Home), and the frame every page shares: the backdrop, the rail, the logo, the profile and on the
 * tablet the footer.
 */
final class HomePage extends LauncherViews {
	/** The size of the icon under the profile's name, in parts of the chip's height. */
	private static final float NAME_ICON = 0.4f;
	HomePage(final LauncherActivity activity) {
		super(activity);
	}

	/** The main menu scene of the chosen edition, as the engine's menu shows it, over the free area. */
	private BackdropView editionScene(final MenuScene scene) {
		final boolean roc = scene == MenuScene.REIGN_OF_CHAOS;
		final String recorded = scene == MenuScene.FORSAKEN ? SkinArt.FORSAKEN_SCENE : roc ? "mainmenu" : "mainmenu_tft";
		// The Forsaken Kingdom scene is a recording only; without movement its first frame stands in.
		if (scene == MenuScene.FORSAKEN) {
			return this.activity.recordedBackdrop(recorded, sceneStill());
		}
		return this.activity.sceneBackdrop(recorded, sceneStill(), LauncherActivity.LAYER_PAGE,
				roc ? "GlueSpriteLayerBackground_V0" : "GlueSpriteLayerBackground_V1", "GlueSpriteLayerBackground",
				null, roc ? 0 : 1);
	}

	/** The main menu picture now behind the pages; the Forsaken Kingdom one only in that skin. */
	private MenuScene menuScene() {
		final boolean roc = LauncherKeys.EDITION_ROC
				.equals(this.activity.preferences.getString(KEY_EDITION, LauncherKeys.EDITION_TFT));
		return MenuScene.shown(roc, this.activity.art.offersForsaken()
				&& this.activity.preferences.getBoolean(LauncherKeys.KEY_FORSAKEN_SCENE, true));
	}

	/** The logo's (and the phone's edition icon's) change to the next main menu picture. */
	private void nextMenuScene(final boolean onHome) {
		final MenuScene next = menuScene().next(this.activity.art.offersForsaken());
		final boolean forsaken = this.activity.art.offersForsaken();
		final String target = next == MenuScene.FORSAKEN ? SkinArt.FORSAKEN_SCENE
				: next == MenuScene.REIGN_OF_CHAOS ? "mainmenu" : "mainmenu_tft";
		this.activity.changeScene(next, new String[] { logoOf(next),
				"webms/" + this.activity.art.sceneName(target) + ".jpg" }, () -> {
			// Only the skin that offers the Forsaken Kingdom picture says whether it is up.
			if (forsaken) {
				this.activity.preferences.edit()
						.putBoolean(LauncherKeys.KEY_FORSAKEN_SCENE, next == MenuScene.FORSAKEN).apply();
			}
			// The Forsaken Kingdom picture stands over whichever edition is chosen.
			if (next != MenuScene.FORSAKEN) {
				chooseEdition(next == MenuScene.REIGN_OF_CHAOS ? LauncherKeys.EDITION_ROC : LauncherKeys.EDITION_TFT);
			}
			if (onHome) {
				showHome();
			}
		});
	}

	private static String logoOf(final MenuScene scene) {
		return scene == MenuScene.FORSAKEN ? SkinArt.LOGO_FK
				: scene == MenuScene.REIGN_OF_CHAOS ? SkinArt.LOGO_ROC : SkinArt.LOGO_TFT;
	}

	/**
	 * Everything the launcher pages share: the backdrop, the rail with the shown page's entry pressed, the logo, the
	 * profile and on the tablet Quit and the footer. Home passes no selected entry and gets its scene undimmed.
	 */
	FrameLayout shell(final int selected) {
		return shell(selected, true);
	}

	/**
	 * @param editionScene false for a page that puts its own scene behind it (the campaign pages), which the shell
	 *                     must not cover, since a live scene is drawn behind the window; the others show the animated
	 *                     main menu scene of the chosen edition, Home as it is and the rest dimmed
	 */
	FrameLayout shell(final int selected, final boolean editionScene) {
		this.activity.art = this.activity.newArt();
		final LauncherBoard b = this.activity.board;
		final boolean home = selected < 0;
		final MenuScene scene = menuScene();
		this.activity.pointer.show(scene, this.activity.art);
		final boolean roc = "roc".equals(this.activity.preferences.getString(KEY_EDITION, "tft"));
		final FrameLayout view = new FrameLayout(this.activity);
		if (editionScene) {
			view.addView(editionScene(scene), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			if (!home) {
				final View scrim = new View(this.activity);
				scrim.setBackgroundColor(Color.argb(0x73, 0, 0, 0));
				view.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
						ViewGroup.LayoutParams.MATCH_PARENT));
			}
		}

		final View rail = new View(this.activity);
		final Bitmap stone = this.activity.art.bitmap(SkinArt.RAIL_BACKGROUND);
		if (stone != null) {
			rail.setBackground(new LauncherKit.CoverDrawable(stone, 0.5f, Color.argb(0x33, 0, 0, 0)));
		}
		else {
			// Solid: a scene's picture covers the free area only, and its left edge would show through the rail.
			rail.setBackgroundColor(Color.BLACK);
		}
		place(view, rail, 0, 0, b.railW - 6, b.height);
		final View railEdge = new View(this.activity);
		railEdge.setBackgroundColor(this.activity.art.forsaken() ? Color.rgb(0x2C, 0x3A, 0x2A)
				: this.activity.art.reforged() ? Color.rgb(0x6A, 0x65, 0x5C) : Color.rgb(0x2C, 0x24, 0x16));
		place(view, railEdge, b.railW - 6, 0, 6, b.height);

		final ImageView logo = new ImageView(this.activity);
		logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
		logo.setImageBitmap(this.activity.art.bitmap(logoOf(scene)));
		// On Home the logo switches the edition; elsewhere it leads back to Home.
		logo.setContentDescription(getString(home ? R.string.launcher_logo_edition : R.string.launcher_logo_home));
		onTap(logo, false, v -> {
			if (home) {
				nextMenuScene(true);
			}
			else {
				showHome();
			}
		});
		if (b.tablet) {
			// Only Home darkens the top of the rail under the logo; the other pages show the rail's stone.
			final View shade = new View(this.activity);
			shade.setVisibility(home ? View.VISIBLE : View.GONE);
			shade.setBackground(gradient(true, new int[] { Color.BLACK, Color.BLACK, Color.TRANSPARENT },
					new float[] { 0, 0.82f, 1 }));
			place(view, shade, 0, 0, b.railW - 6, b.logoY + b.logoH + 30);
		}
		// The logo heads the button column; the phone's rail has none.
		if (b.logoH > 0) {
			place(view, logo, b.logoX, b.logoY, b.logoW, b.logoH);
		}

		for (int i = 0; i < LauncherActivity.RAIL.length; i++) {
			final int entry = i;
			// The pressed entry of the shown page closes it again: the same button opens and closes a section.
			final boolean shownEntry = i == selected;
			addHolder(view, glue(LauncherActivity.RAIL[i]),
					b.holderY + (i * b.holderPitch), shownEntry, v -> {
						if (CampaignResult.railCloses(shownEntry, this.activity.campaignResult)) {
							showHome();
						}
						else {
							this.activity.openEntry(entry);
						}
					},
					entry == LauncherActivity.RAIL_LAN);
		}
		if (b.quitY >= 0) {
			addHolder(view, glue("KEY_QUIT"), b.quitY, false, v -> this.activity.dialogs.showExit());
			addFooter(view);
		}
		// On the phone a section takes the profile's room; the tablet keeps the profile on every page.
		if (home || (!b.compactTop && (selected != LauncherActivity.RAIL_NONE))) {
			addProfile(view);
		}
		if (home) {
			addBuildBadge(view);
			if (!b.tablet) {
				addEditionIcons(view, roc);
			}
		}
		return view;
	}

	private void chooseEdition(final String edition) {
		this.activity.preferences.edit().putString(KEY_EDITION, edition).apply();
		// The campaigns follow the edition in game data that list them per edition.
		this.activity.catalog.setEdition(edition);
		this.activity.campaigns = null;
		this.activity.profilePage.editionChanged();
	}

	/**
	 * The phone's edition switch, as the original main menu has it: one picture in the bottom-right corner of the
	 * edition a tap switches to: Arthas while Reign of Chaos is shown, the orc while The Frozen Throne is.
	 */
	private void addEditionIcons(final FrameLayout parent, final boolean roc) {
		final LauncherBoard b = this.activity.board;
		final float size = 96;
		final int shown = roc ? 1 : 0;
		final MenuScene next = menuScene().next(this.activity.art.offersForsaken());
		// The game has no edition picture of Forsaken Kingdom; its logo stands for it.
		final Bitmap up = next == MenuScene.FORSAKEN ? this.activity.art.bitmap(SkinArt.LOGO_FK)
				: this.activity.art.bitmap(SkinArt.editionIcon(next == MenuScene.REIGN_OF_CHAOS ? 0 : 1, 0));
		addVersionLine(parent);
		if (up == null) {
			addEditionButton(parent, roc);
			return;
		}
		final ImageView icon = new ImageView(this.activity);
		icon.setScaleType(next == MenuScene.FORSAKEN ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.FIT_XY);
		final android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
		final Bitmap down = next == MenuScene.FORSAKEN ? null
				: this.activity.art.bitmap(SkinArt.editionIcon(next == MenuScene.REIGN_OF_CHAOS ? 0 : 1, 1));
		if (down != null) {
			states.addState(new int[] { android.R.attr.state_pressed },
					new android.graphics.drawable.BitmapDrawable(this.activity.getResources(), down));
		}
		states.addState(new int[0], new android.graphics.drawable.BitmapDrawable(this.activity.getResources(), up));
		icon.setImageDrawable(states);
		icon.setContentDescription(this.activity.getString(sceneName(next)));
		onTap(icon, false, v -> nextMenuScene(true));
		place(parent, icon, b.width - 16 - size, b.height - 44 - size, size, size);
	}

	/** The edition switch of game data without the edition pictures (before 1.28): the launcher's own button. */
	private void addEditionButton(final FrameLayout parent, final boolean roc) {
		final LauncherBoard b = this.activity.board;
		final String target = getString(sceneName(menuScene().next(this.activity.art.offersForsaken())));
		final float w = 300;
		final float h = 64;
		final LauncherKit.GlueButton button = new LauncherKit.GlueButton(this.activity, this.activity.art, px(h),
				h * 0.4f * this.activity.scale);
		button.setText(LauncherKit.glueText(target));
		button.setContentDescription(target);
		onTap(button, true, v -> nextMenuScene(true));
		place(parent, button, b.width - 16 - w, b.height - 44 - h - 8, w, h);
	}

	private static int sceneName(final MenuScene scene) {
		return scene == MenuScene.FORSAKEN ? R.string.launcher_forsaken
				: scene == MenuScene.REIGN_OF_CHAOS ? R.string.profile_reign : R.string.profile_frozen;
	}

	/** The same version line the tablet footer shows, right-aligned in the bottom-right corner. */
	private void addVersionLine(final FrameLayout parent) {
		final LauncherBoard b = this.activity.board;
		// The backdrops run from bright snow to dark stone: a soft shade along the bottom and nearly white letters.
		final View shade = new View(this.activity);
		shade.setBackground(gradient(true, new int[] { Color.TRANSPARENT, Color.argb(0xB0, 0, 0, 0) }, null));
		place(parent, shade, b.railW, b.height - 96, b.width - b.railW, 96);
		final TextView version = text(buildLine() + dataVersion(), 20, Color.rgb(0xF2, 0xF2, 0xF2));
		version.setSingleLine(true);
		version.setEllipsize(android.text.TextUtils.TruncateAt.START);
		version.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
		// No panel behind the line and every look has its own backdrop: a dark halo keeps it readable on dark and bright.
		version.setShadowLayer(px(6), 0, 0, Color.BLACK);
		place(parent, fitWidth(version, 0.6f), b.width - 16 - 560, b.height - 40, 560, 34);
	}

	/** Without a recorded first frame: dark until the live scene shows, the generic screen when none will. */
	Drawable sceneStill() {
		return this.activity.animated() && (this.activity.renderer != null) ? new ColorDrawable(Color.BLACK)
				: pageBackground();
	}

	/** Behind the other pages: the generic loading screen (Reforged: its menu scene) under a scrim. */
	private Drawable pageBackground() {
		final Bitmap generic = this.activity.art.pageBackground();
		if (generic != null) {
			return new LauncherKit.CoverDrawable(generic, 0.5f, Color.argb(0x73, 0, 0, 0));
		}
		return new ColorDrawable(Color.rgb(0x07, 0x0A, 0x18));
	}

	/**
	 * A menu entry as the original main menu draws it: the holder frame with the blue button in its middle. The
	 * Reforged menu has no holders; its blue button fills most of the place.
	 */
	/** Forsaken Kingdom frames its menu buttons in iron; the button sits inside the frame. */
	private void addForsakenFrame(final FrameLayout holder) {
		final View iron = new View(this.activity);
		iron.setBackground(new LauncherKit.FrameDrawable(this.activity.art.bitmap(SkinArt.HOLDER),
				px(this.activity.board.holderH * 0.2f)));
		holder.addView(iron, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
	}

	private void addHolder(final FrameLayout parent, final String label, final float y, final boolean selected,
			final View.OnClickListener listener) {
		addHolder(parent, label, y, selected, listener, false);
	}

	private void addHolder(final FrameLayout parent, final String label, final float y, final boolean selected,
			final View.OnClickListener listener, final boolean lan) {
		final LauncherBoard b = this.activity.board;
		final FrameLayout holder = new FrameLayout(this.activity);
		final Bitmap frame = this.activity.art.bitmap(SkinArt.HOLDER);
		final boolean held = (frame != null) && !this.activity.art.reforged();
		if ((frame != null) && this.activity.art.forsaken()) {
			addForsakenFrame(holder);
		}
		if (held) {
			final ImageView image = new ImageView(this.activity);
			image.setScaleType(ImageView.ScaleType.FIT_XY);
			image.setImageBitmap(frame);
			holder.addView(image, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
		}
		final float buttonH = b.holderH * (held ? 0.594f : 0.72f);
		final float textSize = b.holderH * 0.594f * 0.52f;
		final LauncherKit.GlueButton button = new LauncherKit.GlueButton(this.activity, this.activity.art, px(buttonH),
				textSize * this.activity.scale);
		button.setText(LauncherKit.glueText(label));
		fitLabel(button, buttonH, textSize);
		button.setDuplicateParentStateEnabled(true);
		if (held) {
			place(holder, button, b.holderW * 0.0455f, b.holderH * 0.188f, b.holderW * 0.909f, buttonH);
		}
		else {
			place(holder, button, b.holderW * 0.04f, b.holderH * 0.14f, b.holderW * 0.92f, buttonH);
		}
		holder.setSelected(selected);
		if (listener != null) {
			holder.setClickable(true);
			onTap(holder, true, listener);
		}
		else {
			holder.setEnabled(false);
			button.setEnabled(false);
		}
		holder.setContentDescription(LauncherKit.glueText(label).toString());
		place(parent, holder, b.holderX, y, b.holderW, b.holderH);
		if (lan) {
			// The lobby changed while another page was shown: the entry lights as the in-game Quests button does.
			// ... and with the star its flash is made of (glowstar, from the game data when it is prepared).
			final FrameLayout glow = new FrameLayout(this.activity);
			final View tint = new View(this.activity);
			tint.setBackgroundColor(Color.argb(0x3C, 0xFF, 0xE0, 0x80));
			glow.addView(tint, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			final Bitmap starArt = glowStar();
			final float gw = held ? b.holderW * 0.909f : b.holderW * 0.92f;
			for (int i = 0; i < 2; i++) {
				final ImageView star = new ImageView(this.activity);
				star.setScaleType(ImageView.ScaleType.FIT_XY);
				star.setImageBitmap(starArt);
				star.setAlpha(i == 0 ? 0.9f : 0.7f);
				final float size = buttonH * (i == 0 ? 1.3f : 0.9f);
				place(glow, star, (gw * (i == 0 ? 0.08f : 0.88f)) - (size / 2), (buttonH - size) / 2, size, size);
			}
			glow.setVisibility(View.INVISIBLE);
			glow.setClickable(false);
			if (held) {
				place(holder, glow, b.holderW * 0.0455f, b.holderH * 0.188f, b.holderW * 0.909f, buttonH);
			}
			else {
				place(holder, glow, b.holderW * 0.04f, b.holderH * 0.14f, b.holderW * 0.92f, buttonH);
			}
			final View dot = new View(this.activity);
			final android.graphics.drawable.GradientDrawable round = new android.graphics.drawable.GradientDrawable();
			round.setShape(android.graphics.drawable.GradientDrawable.OVAL);
			round.setColor(Color.rgb(0xFC, 0xD3, 0x12));
			dot.setBackground(round);
			dot.setVisibility(View.INVISIBLE);
			dot.setClickable(false);
			place(holder, dot, b.holderW * 0.93f, b.holderH * 0.1f, 18, 18);
			this.lanGlow = glow;
			this.lanDot = dot;
		}
	}

	/** The Quests button's star from the prepared art, else one drawn alike: a soft light with four points. */
	private Bitmap glowStar() {
		final Bitmap art = this.activity.art.bitmap(SkinArt.GLOWSTAR);
		if (art != null) {
			return art;
		}
		final int size = 64;
		final Bitmap star = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
		final android.graphics.Canvas canvas = new android.graphics.Canvas(star);
		final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
		paint.setShader(new android.graphics.RadialGradient(size / 2f, size / 2f, size / 2f,
				new int[] { Color.argb(0xE0, 0xFF, 0xF0, 0xC0), Color.argb(0x50, 0xFF, 0xE0, 0x80),
					Color.argb(0, 0xFF, 0xE0, 0x80) }, new float[] { 0, 0.35f, 1 }, android.graphics.Shader.TileMode.CLAMP));
		canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
		paint.setShader(null);
		paint.setColor(Color.argb(0xC0, 0xFF, 0xF8, 0xE0));
		final android.graphics.Path points = new android.graphics.Path();
		points.moveTo(size / 2f, 0);
		points.lineTo((size / 2f) + 4, (size / 2f) - 4);
		points.lineTo(size, size / 2f);
		points.lineTo((size / 2f) + 4, (size / 2f) + 4);
		points.lineTo(size / 2f, size);
		points.lineTo((size / 2f) - 4, (size / 2f) + 4);
		points.lineTo(0, size / 2f);
		points.lineTo((size / 2f) - 4, (size / 2f) - 4);
		points.close();
		canvas.drawPath(points, paint);
		return star;
	}

	private View lanGlow;
	private View lanDot;

	/** The LAN entry of the shown rail: lit while it flashes, with a still dot for chat. */
	void setLanAttention(final boolean lit, final boolean chat) {
		if (this.lanGlow != null) {
			this.lanGlow.setVisibility(lit ? View.VISIBLE : View.INVISIBLE);
		}
		if (this.lanDot != null) {
			this.lanDot.setVisibility(chat ? View.VISIBLE : View.INVISIBLE);
		}
	}

	/** The level read last and the profile it is of, shown until it is read again. */
	private String levelOf;
	private int levelShown;

	void showHome() {
		final FrameLayout view = shell(-1);
		this.activity.setPage(view, LauncherActivity.PAGE_HOME);
		if (!this.activity.profiles.any()) {
			this.activity.profilePage.showFirstProfile();
		}
	}

	private void addProfile(final FrameLayout parent) {
		final LauncherBoard b = this.activity.board;
		final LinearLayout chip = new LinearLayout(this.activity);
		chip.setOrientation(LinearLayout.HORIZONTAL);
		chip.setGravity(Gravity.CENTER_VERTICAL);
		final ImageView portrait = new ImageView(this.activity);
		portrait.setScaleType(ImageView.ScaleType.FIT_XY);
		final String profile = this.activity.profiles.current();
		portrait.setImageBitmap(this.activity.profilePage.portraitBitmap(this.activity.profiles.portrait(profile)));
		final TextView name = text(this.activity.profiles.any() ? profile : glueLabel("PLAYER"), b.name,
				this.activity.art.text());
		final float right = b.chipRight();
		// The icon the profile chose stands after its name.
		final com.etheller.warsmash.launcher.PlayerIcons.Icon chosen = this.activity.profiles.any()
				? com.etheller.warsmash.launcher.PlayerIcons.byKey(this.activity.profiles.icon(profile)) : null;
		final android.graphics.Bitmap iconArt = this.activity.profilePage.iconArt(chosen);
		// Without a chosen icon the chip shows the one the profile's wins give (the tier of its last reading).
		// The tile is built at the size it is laid out at: its picture has a fixed size inside the frame.
		final View icon = !this.activity.profiles.any() ? null
				: iconArt != null ? this.activity.profilePage.iconTile(iconArt, b.chipH * NAME_ICON, false, false)
						: this.activity.profilePage.levelIcon(Math.max(1, this.activity.profiles.iconTier(profile)),
								b.chipH * NAME_ICON);
		// New achievements ring the portrait, as the game rings a button with something new in it.
		final boolean fresh = this.activity.profiles.any() && (this.activity.profiles.unseen(profile) > 0);
		final View portraitView;
		if (fresh) {
			final FrameLayout ringed = new FrameLayout(this.activity);
			ringed.addView(portrait, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.MATCH_PARENT));
			ringed.addView(new ProfileViews.AutocastRing(this.activity), new FrameLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
			portraitView = ringed;
		}
		else {
			portraitView = portrait;
		}
		onTap(chip, false, v -> this.activity.profilePage.showProfile());
		chip.setContentDescription(profile);
		if (!b.compactTop) {
			chip.addView(portraitView, new LinearLayout.LayoutParams(px(b.chipH), px(b.chipH)));
			final LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
			nameParams.leftMargin = px(28);
			chip.addView(nameBlock(name, icon, profile, Gravity.START), nameParams);
			place(parent, chip, b.chipX, b.chipY, Math.min(1400, right - b.chipX), b.chipH);
			return;
		}
		// On the phone the portrait stands at the right edge and the name before it.
		name.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
		chip.addView(nameBlock(name, icon, profile, Gravity.END),
				new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
		final LinearLayout.LayoutParams portraitParams = new LinearLayout.LayoutParams(px(b.chipH), px(b.chipH));
		portraitParams.leftMargin = px(18);
		chip.addView(portraitView, portraitParams);
		place(parent, chip, b.chipX, b.chipY, right - b.chipX, b.chipH);
	}

	/** The name with the profile's level and icon under it. */
	private LinearLayout nameBlock(final TextView name, final View icon, final String profile, final int gravity) {
		final LauncherBoard b = this.activity.board;
		final LinearLayout block = new LinearLayout(this.activity);
		block.setOrientation(LinearLayout.VERTICAL);
		block.setGravity(gravity);
		block.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.WRAP_CONTENT, 0));
		if (this.activity.profiles.any()) {
			final TextView level = text("", b.name * 0.58f, this.activity.art.gold());
			showLevel(level, profile.equals(this.levelOf) ? this.levelShown : 0);
			final java.io.File file = new java.io.File(this.activity.profiles.folder(profile),
					com.etheller.warsmash.launcher.ProfileProgress.FILE);
			// The level of the profile's saved progress; none before its first game.
			LauncherDisk.WORK.run(() -> com.etheller.warsmash.launcher.ProfileProgress.savedLevel(file), found -> {
				this.levelOf = profile;
				this.levelShown = found == null ? 0 : found;
				showLevel(level, this.levelShown);
			});
			final LinearLayout line = new LinearLayout(this.activity);
			line.setOrientation(LinearLayout.HORIZONTAL);
			line.setGravity(Gravity.CENTER_VERTICAL | gravity);
			// The icon stands on the portrait's side of the level: before it on the tablet, after it on the phone.
			final boolean iconFirst = gravity == Gravity.START;
			if (!iconFirst) {
				line.addView(level);
			}
			if (icon != null) {
				final LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(px(b.chipH * NAME_ICON),
						px(b.chipH * NAME_ICON));
				if (iconFirst) {
					iconParams.rightMargin = px(14);
				}
				else {
					iconParams.leftMargin = px(14);
				}
				line.addView(icon, iconParams);
			}
			if (iconFirst) {
				line.addView(level);
			}
			// As wide as the level and the icon need: a short name must not narrow them.
			block.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		return block;
	}

	private void showLevel(final TextView view, final int level) {
		view.setText(glueLabel("LEVEL") + " " + level);
		view.setVisibility(level > 0 ? View.VISIBLE : View.GONE);
	}

	/** The tablet footer: which game art the data holds and the versions. */
	private void addFooter(final FrameLayout parent) {
		final LinearLayout row = new LinearLayout(this.activity);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setBackgroundColor(Color.argb(0x8C, 0, 0, 0));
		row.setPadding(px(20), 0, px(12), 0);
		row.addView(indicator(getString(R.string.launcher_classic), true));
		final View gap = new View(this.activity);
		row.addView(gap, new LinearLayout.LayoutParams(px(18), 1));
		row.addView(indicator(getString(R.string.launcher_reforged), SkinCache.hasReforged(this.activity)));
		onTap(row, false, v -> this.activity.optionsPage.showOptions(OptionsPage.TAB_DEV));
		place(parent, row, 24, 1600, 592, 88);

		final TextView version = text(buildLine() + dataVersion(), 24, LauncherKit.CAPTION);
		version.setPadding(px(20), 0, 0, 0);
		version.setShadowLayer(0, 0, 0, 0);
		place(parent, fitWidth(version, 0.6f), 24, showsBuildBadge() ? 1766 : 1730, 592, 48);
	}

	private View indicator(final String label, final boolean present) {
		final LinearLayout item = new LinearLayout(this.activity);
		item.setGravity(Gravity.CENTER_VERTICAL);
		final GradientDrawable dot = new GradientDrawable();
		dot.setShape(GradientDrawable.OVAL);
		dot.setColor(present ? LauncherKit.OK : LauncherKit.OFF);
		final View mark = new View(this.activity);
		mark.setBackground(dot);
		final LinearLayout.LayoutParams markParams = new LinearLayout.LayoutParams(px(20), px(20));
		markParams.rightMargin = px(10);
		item.addView(mark, markParams);
		item.addView(text(label, 28, Color.rgb(0xE6, 0xE0, 0xD2)));
		// The dot's colour alone says nothing to a screen reader; the word does.
		item.setContentDescription(
				label + ": " + getString(present ? R.string.options_found : R.string.options_missing));
		return item;
	}

	/** Such as "v0.3.12 (abc1234)", with a marker when the build is not an official one. */
	String buildLine() {
		final String origin = WarsmashApplication.originLabel(this.activity);
		if (!origin.isEmpty()) {
			return BuildInfo.current().displayVersion() + " - " + BuildOrigin.text(origin);
		}
		return BuildInfo.current().displayVersion()
				+ (BuildInfo.current().isOfficial() ? "" : " - " + getString(R.string.build_unofficial));
	}

	private boolean showsBuildBadge() {
		final String origin = WarsmashApplication.originLabel(this.activity);
		return !origin.isEmpty() && !BuildOrigin.DEBUG.equals(origin);
	}

	/**
	 * A small label on Home for a build that is not signed with the project's key; the About page says it too. A debug
	 * build is named in the version line already, so the label would only say it twice.
	 */
	private static final float BADGE_W = 380;

	private void addBuildBadge(final FrameLayout parent) {
		if (!showsBuildBadge()) {
			return;
		}
		final String origin = WarsmashApplication.originLabel(this.activity);
		final LauncherBoard b = this.activity.board;
		final String notice = BuildOrigin.notice(origin);
		final TextView badge = text(notice, b.tablet ? 24 : 18, LauncherKit.GOLD);
		badge.setSingleLine(false);
		badge.setMaxLines(2);
		onTap(badge, false, v -> {
			try {
				this.activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(ProjectLink.url())));
			}
			catch (final RuntimeException e) {
				// No browser on the device; the address stays readable on Home.
			}
		});
		if (b.tablet) {
			place(parent, badge, 48, 1694, 560, 68);
		}
		else {
			// Under the profile, which stands at the right edge; the address needs a width of its own.
			badge.setGravity(Gravity.END);
			final float left = b.chipRight() - BADGE_W;
			place(parent, badge, left, b.chipY + b.chipH + 6, b.chipRight() - left, 52);
		}
	}

	String versionName() {
		try {
			return this.activity.getPackageManager().getPackageInfo(this.activity.getPackageName(), 0).versionName;
		}
		catch (final PackageManager.NameNotFoundException e) {
			return "";
		}
	}

	boolean installedGame() {
		return "CASC".equalsIgnoreCase(this.activity.ini.get("DataSources").getField("Type00"));
	}

	String dataFolder() {
		return this.activity.ini.get("DataSources").getField("Path00").replace("\"", "");
	}

	/**
	 * The version and build of the game the data comes from: an installed game's build info; for a folder, the build
	 * info or the data packer's note it was made with, else that the data does not say.
	 */
	String dataVersion() {
		final File folder = new File(dataFolder());
		String version = "";
		if (installedGame()) {
			version = DataFolderCheck.installedVersion(folder);
		}
		else {
			version = DataFolderCheck.folderGameVersion(folder);
		}
		return " (" + (version.isEmpty() ? getString(R.string.launcher_data_version_unknown) : version) + ")";
	}
}
