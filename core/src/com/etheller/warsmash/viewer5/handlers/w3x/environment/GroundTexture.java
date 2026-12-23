package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.io.IOException;

import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.ImageUtils.RgbaImage;
import com.etheller.warsmash.util.SafeParse;

public class GroundTexture {
	/** Where the image lies in the ground arrays, -1 when they are full. */
	public final int slot;
	private String tileId;
	private int tileSize;
	private boolean buildable;
	public boolean extended;

	/** @param maxSize the largest width and height of the tile image, 0 for no limit */
	public GroundTexture(final String path, final Element terrainTileInfo, final DataSource dataSource, final GL30 gl,
			final int maxSize, final GroundBanks banks, final TerrainPictures pictures) throws IOException {
		this.slot = banks.allocateSlot();
		if (terrainTileInfo != null) {
			this.tileId = terrainTileInfo.getId();
			final String buildableFieldValue = terrainTileInfo.getField("buildable");
			this.buildable = buildableFieldValue.isEmpty() ? false : SafeParse.parseInt(buildableFieldValue) == 1;
		}
		else {
			this.buildable = true;
		}
		// 2.0 and later data ship the tiles as .dds only, some only in the HD or DE package or as a "_diffuse" material.
		if (ImageUtils.findPicture(dataSource, path) != null) {
			final RgbaImage image = pictures.get(path, "ground texture: " + this.tileId, true, maxSize);
			if (this.slot >= 0) {
				loadImage(gl, image, banks);
			}
		}
	}

	/** A tile of one colour, for what the game's data has no picture of. */
	GroundTexture(final RgbaImage image, final GL30 gl, final GroundBanks banks) {
		this.slot = banks.allocateSlot();
		if (this.slot >= 0) {
			loadImage(gl, image, banks);
		}
	}

	public boolean isBuildable() {
		return this.buildable;
	}

	private void loadImage(final GL30 gl, final RgbaImage image, final GroundBanks banks) {
		final int width = image.getWidth();
		final int height = image.getHeight();

		this.tileSize = (int) (height * 0.25);
		this.extended = (width > height);
		banks.upload(gl, this.slot, image, this.tileSize, this.extended);
	}
}
