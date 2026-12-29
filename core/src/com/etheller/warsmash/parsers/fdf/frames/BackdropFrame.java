package com.etheller.warsmash.parsers.fdf.frames;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.etheller.warsmash.parsers.fdf.datamodel.BackdropCornerFlags;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.util.SessionResources;

public class BackdropFrame extends AbstractUIFrame {
	private static final int MAX_PIECES = 1024;

	private final boolean decorateFileNames;
	private final boolean tileBackground;
	private Texture background;
	private final EnumSet<BackdropCornerFlags> cornerFlags;
	private final float cornerSize;
	private float backgroundSize;
	private final Vector4Definition backgroundInsets;
	private final Texture edgeFile;
	private final float edgeFileWidth;
	private final float edgeUVWidth;
	private final float edgeFileHeight;
	private final float edgeUVHeight;
	private final boolean mirrored;
	private boolean opaqueBacking;
	private Texture solidBacking;
	private BooleanSupplier standsAlone;

	public BackdropFrame(final String name, final UIFrame parent, final boolean decorateFileNames,
			final boolean tileBackground, final Texture background, final EnumSet<BackdropCornerFlags> cornerFlags,
			final float cornerSize, final float backgroundSize, final Vector4Definition backgroundInsets,
			final Texture edgeFile, final boolean mirrored) {
		super(name, parent);
		this.decorateFileNames = decorateFileNames;
		this.tileBackground = tileBackground && (backgroundSize > 0);
		this.background = background;
		this.cornerFlags = cornerFlags;
		this.cornerSize = cornerSize;
		this.backgroundSize = backgroundSize;
		this.backgroundInsets = backgroundInsets;
		this.edgeFile = edgeFile;
		this.edgeFileWidth = edgeFile == null ? 0.0f : edgeFile.getWidth();
		this.edgeFileHeight = edgeFile == null ? 0.0f : edgeFile.getHeight();
		this.edgeUVWidth = 1f / 8f;
		this.edgeUVHeight = 1f;
		this.mirrored = mirrored;
		this.backgroundSize -= (backgroundInsets.getX() + backgroundInsets.getY() + backgroundInsets.getZ()
				+ backgroundInsets.getW()) / 2f;
	}

	/** The background texture is translucent; a black fill under it keeps what is behind the frame from showing. */
	public void setOpaqueBacking(final boolean opaqueBacking) {
		this.opaqueBacking = opaqueBacking;
	}

	/** While this holds, only what the backdrop holds is drawn, whether or not its parents are shown. */
	public void setStandsAlone(final BooleanSupplier standsAlone) {
		this.standsAlone = standsAlone;
	}

	@Override
	protected boolean standsAlone() {
		return (this.standsAlone != null) && this.standsAlone.getAsBoolean();
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		if (standsAlone()) {
			super.internalRender(batch, baseFont, glyphLayout);
			return;
		}
		if (this.opaqueBacking) {
			if (this.solidBacking == null) {
				final Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
				pixmap.setColor(0f, 0f, 0f, 1f);
				pixmap.fill();
				this.solidBacking = SessionResources.track(new Texture(pixmap));
				pixmap.dispose();
			}
			batch.draw(this.solidBacking, this.renderBounds.x + this.backgroundInsets.getX(),
					this.renderBounds.y + this.backgroundInsets.getY(),
					this.renderBounds.width - this.backgroundInsets.getX() - this.backgroundInsets.getZ(),
					this.renderBounds.height - this.backgroundInsets.getY() - this.backgroundInsets.getW());
		}
		if (this.background != null) {
			final float backgroundX = this.renderBounds.x + this.backgroundInsets.getX();
			final float backgroundY = this.renderBounds.y + this.backgroundInsets.getY();
			final float backgroundWidth = this.renderBounds.width - this.backgroundInsets.getX()
					- this.backgroundInsets.getZ();
			final float backgroundHeight = this.renderBounds.height - this.backgroundInsets.getY()
					- this.backgroundInsets.getW();
			if (this.tileBackground && tiles(backgroundWidth, this.backgroundSize)
					&& tiles(backgroundHeight, this.backgroundSize)) {
				final float backgroundVerticalRepeatCount = (backgroundHeight / this.backgroundSize);
				final float backgroundHorizontalRepeatCount = backgroundWidth / this.backgroundSize;
				final float backgroundHeightRemainder = backgroundHeight % this.backgroundSize;
				final float backgroundHeightRemainderRatio = backgroundHeightRemainder / this.backgroundSize;
				final float backgroundWidthRemainder = backgroundWidth % this.backgroundSize;
				final float backgroundWidthRemainderRatio = backgroundWidthRemainder / this.backgroundSize;
				final int backgroundVerticalFloorRepeatCount = (int) Math.floor(backgroundVerticalRepeatCount);
				final int backgroundHorizontalFloorRepeatCount = (int) Math.floor(backgroundHorizontalRepeatCount);
				for (int j = 0; j < backgroundVerticalFloorRepeatCount; j++) {
					for (int i = 0; i < backgroundHorizontalFloorRepeatCount; i++) {
						batch.draw(this.background, backgroundX + (i * this.backgroundSize),
								backgroundY + (j * this.backgroundSize), this.backgroundSize, this.backgroundSize);
					}
					batch.draw(this.background,
							backgroundX + ((backgroundHorizontalFloorRepeatCount) * this.backgroundSize),
							backgroundY + (j * this.backgroundSize), backgroundWidthRemainder, this.backgroundSize, 0,
							1.0f, backgroundWidthRemainderRatio, 0);
				}
				for (int i = 0; i < backgroundHorizontalFloorRepeatCount; i++) {
					batch.draw(this.background, backgroundX + (i * this.backgroundSize),
							backgroundY + (backgroundVerticalFloorRepeatCount * this.backgroundSize),
							this.backgroundSize, backgroundHeightRemainder, 0, 1.0f, 1.0f,
							1.0f - backgroundHeightRemainderRatio);
				}
				batch.draw(this.background,
						backgroundX + ((backgroundHorizontalFloorRepeatCount) * this.backgroundSize),
						backgroundY + (backgroundVerticalFloorRepeatCount * this.backgroundSize),
						backgroundWidthRemainder, backgroundHeightRemainder, 0, 1.0f, backgroundWidthRemainderRatio,
						1.0f - backgroundHeightRemainderRatio);
			}
			else {
				if (this.mirrored) {
					batch.draw(this.background, backgroundX, backgroundY, backgroundWidth, backgroundHeight, 0, 0,
							this.background.getWidth(), this.background.getHeight(), true, false);
				}
				else {
					batch.draw(this.background, backgroundX, backgroundY, backgroundWidth, backgroundHeight);
				}
			}
		}
		// A map may declare a border of no size; counting how often such a piece fits along a side never ends.
		if ((this.edgeFile != null)
				&& tiles(Math.max(this.renderBounds.width, this.renderBounds.height), this.cornerSize)) {
			float widthNeedingEdge = this.renderBounds.width;
			float heightNeedingEdge = this.renderBounds.height;
			float xNeedingEdge = this.renderBounds.x;
			float yNeedingEdge = this.renderBounds.y;
			if (this.cornerFlags.contains(BackdropCornerFlags.BL)) {
				batch.draw(this.edgeFile, this.renderBounds.x, this.renderBounds.y, this.cornerSize, this.cornerSize,
						this.edgeUVWidth * 6, this.edgeUVHeight, this.edgeUVWidth * 7, 0);
			}
			if (this.cornerFlags.contains(BackdropCornerFlags.BR)) {
				batch.draw(this.edgeFile, (this.renderBounds.x + this.renderBounds.width) - this.cornerSize,
						this.renderBounds.y, this.cornerSize, this.cornerSize, this.edgeUVWidth * 7, this.edgeUVHeight,
						this.edgeUVWidth * 8, 0);
			}
			if (this.cornerFlags.contains(BackdropCornerFlags.UL)) {
				batch.draw(this.edgeFile, this.renderBounds.x,
						this.renderBounds.y + (this.renderBounds.height - this.cornerSize), this.cornerSize,
						this.cornerSize, this.edgeUVWidth * 4, this.edgeUVHeight, this.edgeUVWidth * 5, 0);
			}
			if (this.cornerFlags.contains(BackdropCornerFlags.UR)) {
				batch.draw(this.edgeFile, (this.renderBounds.x + this.renderBounds.width) - this.cornerSize,
						this.renderBounds.y + (this.renderBounds.height - this.cornerSize), this.cornerSize,
						this.cornerSize, this.edgeUVWidth * 5, this.edgeUVHeight, this.edgeUVWidth * 6, 0);
			}
			if (this.cornerFlags.contains(BackdropCornerFlags.BL)
					|| this.cornerFlags.contains(BackdropCornerFlags.BR)) {
				yNeedingEdge += this.cornerSize;
				heightNeedingEdge -= this.cornerSize;
			}
			if (this.cornerFlags.contains(BackdropCornerFlags.UL)
					|| this.cornerFlags.contains(BackdropCornerFlags.BL)) {
				xNeedingEdge += this.cornerSize;
				widthNeedingEdge -= this.cornerSize;
			}
			if (this.cornerFlags.contains(BackdropCornerFlags.UR)
					|| this.cornerFlags.contains(BackdropCornerFlags.BR)) {
				widthNeedingEdge -= this.cornerSize;
			}
			if (this.cornerFlags.contains(BackdropCornerFlags.UR)
					|| this.cornerFlags.contains(BackdropCornerFlags.UL)) {
				heightNeedingEdge -= this.cornerSize;
			}
			if (heightNeedingEdge < 0) {
				heightNeedingEdge = 0;
			}
			if (widthNeedingEdge < 0) {
				widthNeedingEdge = 0;
			}
			final float borderVerticalRepeatCount = (heightNeedingEdge / this.cornerSize);
			final float heightRemainder = (heightNeedingEdge % this.cornerSize) / this.cornerSize;
			final int heightRemainderByHeight = (int) (heightRemainder * this.edgeFileHeight);
			final float heightRemainderByCornerSize = heightRemainder * this.cornerSize;
			final int borderVerticalRepeatCountFloored = (int) Math.floor(borderVerticalRepeatCount);
			if (this.cornerFlags.contains(BackdropCornerFlags.L)) {
				for (int i = 0; i < borderVerticalRepeatCountFloored; i++) {
					batch.draw(this.edgeFile, this.renderBounds.x, yNeedingEdge + (this.cornerSize * i),
							this.cornerSize, this.cornerSize, this.edgeUVWidth * 0, this.edgeUVHeight,
							this.edgeUVWidth * 1, 0);
				}
				if (borderVerticalRepeatCount > borderVerticalRepeatCountFloored) {
					batch.draw(this.edgeFile, this.renderBounds.x,
							yNeedingEdge + (this.cornerSize * borderVerticalRepeatCountFloored), this.cornerSize,
							heightRemainderByCornerSize, this.edgeUVWidth * 0, heightRemainderByHeight,
							this.edgeUVWidth * 1, 0);
				}
			}
			if (this.cornerFlags.contains(BackdropCornerFlags.R)) {
				for (int i = 0; i < borderVerticalRepeatCountFloored; i++) {
					batch.draw(this.edgeFile, (this.renderBounds.x + this.renderBounds.width) - this.cornerSize,
							yNeedingEdge + (this.cornerSize * i), this.cornerSize, this.cornerSize,
							this.edgeUVWidth * 1, this.edgeUVHeight, this.edgeUVWidth * 2, 0);
				}
				if (borderVerticalRepeatCount > borderVerticalRepeatCountFloored) {
					batch.draw(this.edgeFile, (this.renderBounds.x + this.renderBounds.width) - this.cornerSize,
							yNeedingEdge + (this.cornerSize * borderVerticalRepeatCountFloored), this.cornerSize,
							heightRemainderByCornerSize, this.edgeUVWidth * 1, heightRemainderByHeight,
							this.edgeUVWidth * 2, 0);
				}
			}

			final float borderHorizontalRepeatCount = widthNeedingEdge / this.cornerSize;
			final float widthRemainder = (widthNeedingEdge % this.cornerSize) / this.cornerSize;
			final int widthRemainderByHeight = (int) (widthRemainder * this.edgeFileHeight);
			final float widthRemainderByCornerSize = widthRemainder * this.cornerSize;
			final int borderHorizontalRepeatCountFloored = (int) Math.floor(borderHorizontalRepeatCount);
			final float halfPi = 270;
			if (this.cornerFlags.contains(BackdropCornerFlags.B)) {
				for (int i = 0; i < borderHorizontalRepeatCountFloored; i++) {
					batch.draw(this.edgeFile, xNeedingEdge + (this.cornerSize * i), this.renderBounds.y,
							this.cornerSize / 2, this.cornerSize / 2, this.cornerSize, this.cornerSize, 1.0f, 1.0f,
							halfPi, (int) ((this.edgeFileWidth * 3f) / 8f), 0, (int) (this.edgeFileWidth / 8),
							(int) this.edgeFileHeight, false, false);
				}
				if (borderHorizontalRepeatCount > borderHorizontalRepeatCountFloored) {
					batch.draw(this.edgeFile,
							(xNeedingEdge + (this.cornerSize * borderHorizontalRepeatCountFloored))
									- ((this.cornerSize - widthRemainderByCornerSize) / 2),
							this.renderBounds.y + ((this.cornerSize - widthRemainderByCornerSize) / 2),
							this.cornerSize / 2, widthRemainderByCornerSize / 2, this.cornerSize,
							widthRemainderByCornerSize, 1.0f, 1.0f, halfPi, (int) ((this.edgeFileWidth * 3f) / 8f), 0,
							(int) (this.edgeFileWidth / 8), widthRemainderByHeight, false, false);
				}
			}
			if (this.cornerFlags.contains(BackdropCornerFlags.T)) {
				for (int i = 0; i < borderHorizontalRepeatCountFloored; i++) {
					batch.draw(this.edgeFile, xNeedingEdge + (this.cornerSize * i),
							this.renderBounds.y + (this.renderBounds.height - this.cornerSize), this.cornerSize / 2,
							this.cornerSize / 2, this.cornerSize, this.cornerSize, 1.0f, 1.0f, halfPi,
							(int) ((this.edgeFileWidth * 2f) / 8f), 0, (int) (this.edgeFileWidth / 8),
							(int) this.edgeFileHeight, false, false);
				}
				if (borderHorizontalRepeatCount > borderHorizontalRepeatCountFloored) {
					batch.draw(this.edgeFile,
							(xNeedingEdge + (this.cornerSize * borderHorizontalRepeatCountFloored))
									- ((this.cornerSize - widthRemainderByCornerSize) / 2),
							this.renderBounds.y
									+ (this.renderBounds.height - ((this.cornerSize + widthRemainderByCornerSize) / 2)),
							this.cornerSize / 2, widthRemainderByCornerSize / 2, this.cornerSize,
							widthRemainderByCornerSize, 1.0f, 1.0f, halfPi, (int) ((this.edgeFileWidth * 2f) / 8f), 0,
							(int) (this.edgeFileWidth / 8), widthRemainderByHeight, false, false);
				}
			}
		}
		super.internalRender(batch, baseFont, glyphLayout);
	}

	/** Whether pieces of this size can be laid side by side along the length. */
	private static boolean tiles(final float length, final float size) {
		return (size > 0) && ((length / size) <= MAX_PIECES);
	}

	public float getCornerSize() {
		return this.cornerSize;
	}

	public boolean hasCornerFlag(final BackdropCornerFlags flag) {
		return this.cornerFlags.contains(flag);
	}

	/** Places the frame without the frame points, for a frame drawn at a rectangle that changes. */
	public void setBounds(final float x, final float y, final float width, final float height) {
		this.renderBounds.set(x, y, width, height);
	}

	public Texture getBackground() {
		return this.background;
	}

	public void setBackground(final Texture background) {
		this.background = background;
	}
}
