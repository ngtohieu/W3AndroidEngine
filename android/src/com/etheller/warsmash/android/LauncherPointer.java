package com.etheller.warsmash.android;

import android.graphics.Bitmap;
import android.view.PointerIcon;
import android.view.View;

import com.etheller.warsmash.launcher.MenuScene;
import com.etheller.warsmash.launcher.PointerPicture;

/** The game's hand in place of the system's arrow while a mouse is over the launcher, by the menu picture shown. */
final class LauncherPointer {
	private final View over;
	private final int size;
	private MenuScene shown;
	private boolean reforged;

	LauncherPointer(final View over, final int screenHeight) {
		this.over = over;
		this.size = PointerPicture.size(screenHeight);
	}

	void show(final MenuScene scene, final SkinCache.Art art) {
		if ((scene == this.shown) && (art.reforged() == this.reforged)) {
			return;
		}
		this.reforged = art.reforged();
		this.shown = scene;
		PointerIcon icon = null;
		for (final String section : scene.cursorSkins()) {
			if (icon == null) {
				icon = icon(art.bitmap(PointerPicture.file(section)));
			}
		}
		// Null gives the system's arrow back.
		this.over.setPointerIcon(icon);
	}

	private PointerIcon icon(final Bitmap sheet) {
		if (sheet == null) {
			return null;
		}
		final int width = PointerPicture.cellWidth(sheet.getWidth(), sheet.getHeight());
		if (width == 0) {
			return null;
		}
		final Bitmap hand = Bitmap.createBitmap(sheet, 0, 0, width, PointerPicture.cellHeight(sheet.getHeight()));
		return PointerIcon.create(Bitmap.createScaledBitmap(hand, this.size, this.size, true),
				PointerPicture.tip(this.size), 0);
	}
}
