package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.HashMap;
import java.util.Map;

import com.badlogic.gdx.graphics.Texture;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;

/**
 * The textures of the icons the panels show, by the path the frame names them with; each is read on first use and
 * kept. Render thread only.
 */
final class PanelIcons {
	private final Map<String, IconTexture> textures = new HashMap<>();
	private final Map<String, String> disabledPaths = new HashMap<>();
	private String disabledPrefix;

	Texture get(final GameUI gameUI, final String path) {
		if (path == null) {
			return null;
		}
		IconTexture texture = this.textures.get(path);
		if (texture == null) {
			texture = new IconTexture(gameUI, path);
			this.textures.put(path, texture);
		}
		return texture.get();
	}

	/** @return whether the picture is being decoded for it */
	boolean readAhead(final GameUI gameUI, final String path, final boolean enabled) {
		final String shown = enabled ? path : disabled(gameUI, path);
		return !shown.isEmpty() && !this.textures.containsKey(shown) && gameUI.readTextureAhead(shown);
	}

	boolean isDecoded(final GameUI gameUI, final String path, final boolean enabled) {
		return !gameUI.isTextureDecoding(enabled ? path : disabled(gameUI, path));
	}

	private String disabled(final GameUI gameUI, final String path) {
		if (this.disabledPrefix == null) {
			this.disabledPrefix = gameUI.getSkinField("CommandButtonDisabledArtPath");
		}
		String disabled = this.disabledPaths.get(path);
		if (disabled == null) {
			disabled = AbilityDataUI.disable(path, this.disabledPrefix);
			this.disabledPaths.put(path, disabled);
		}
		return disabled;
	}

	Texture getDisabled(final GameUI gameUI, final String path) {
		if (path == null) {
			return null;
		}
		return get(gameUI, disabled(gameUI, path));
	}
}
