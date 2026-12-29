package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;

public class TextureFrame extends AbstractRenderableFrame {
	private static String heroAttributeIcon(final String skinField) {
		switch (skinField) {
		case "HeroStrengthIcon":
			return "InfoPanelIconHeroIconSTR";
		case "HeroAgilityIcon":
			return "InfoPanelIconHeroIconAGI";
		case "HeroIntelligenceIcon":
			return "InfoPanelIconHeroIconINT";
		default:
			return null;
		}
	}

	public static final Vector4Definition DEFAULT_TEX_COORDS = new Vector4Definition(0, 1, 0, 1);
	private TextureRegion texture;
	/** Whether {@link #texture} was made here, so it can be set again instead of replaced. */
	private boolean ownsRegion;
	private final boolean decorateFileNames;
	private final Vector4Definition texCoord;
	private Color color;
	/** How much of the picture is taken away, 0 for none. */
	private float faded;

	public TextureFrame(final String name, final UIFrame parent, final boolean decorateFileNames,
			final Vector4Definition texCoord) {
		super(name, parent);
		this.decorateFileNames = decorateFileNames;
		this.texCoord = texCoord;
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		if (this.texture == null) {
			return;
		}
		if (this.faded > 0) {
			final Color shown = this.color == null ? Color.WHITE : this.color;
			batch.setColor(shown.r, shown.g, shown.b, shown.a * (1 - this.faded));
		}
		else if (this.color != null) {
			batch.setColor(this.color);
		}
		batch.draw(this.texture, this.renderBounds.x, this.renderBounds.y, this.renderBounds.width,
				this.renderBounds.height);
		if ((this.color != null) || (this.faded > 0)) {
			batch.setColor(1f, 1f, 1f, 1f);
		}
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
	}

	void setFaded(final float faded) {
		this.faded = faded;
	}

	public void setColor(final Color color) {
		this.color = color;
	}

	public void setColor(final float r, final float g, final float b, final float a) {
		if (this.color == null) {
			this.color = new Color();
		}
		this.color.r = r;
		this.color.g = g;
		this.color.b = b;
		this.color.a = a;

	}

	public void setTexture(String file, final GameUI gameUI) {
		// A template texture without a File is left blank for the script to fill in.
		if (file == null) {
			return;
		}
		SimThreadGuard.assertGl();
		final String attributeIcon = heroAttributeIcon(file);
		if (this.decorateFileNames) {
			file = gameUI.trySkinField(file);
		}
		Texture texture = gameUI.loadTexture(file, attributeIcon == null);
		if ((texture == null) && (attributeIcon != null)) {
			// The data of the older game versions names an attribute icon file it does not contain; the icons of the
			// hero's information panel are there under the panel's own keys.
			texture = gameUI.loadTexture(gameUI.trySkinField(attributeIcon));
		}
		if (texture != null) {
			setTexture(texture);
		}
	}

	public boolean hasTexture() {
		return this.texture != null;
	}

	public void setTexCoord(final float x, final float y, final float z, final float w) {
		this.texCoord.set(x, y, z, w);
		if (this.texture != null) {
			this.texture.setRegion(this.texCoord.getX(), this.texCoord.getZ(), this.texCoord.getY(),
					this.texCoord.getW());
		}
	}

	public void setTexture(final Texture texture) {
		SimThreadGuard.assertGl();
		if (texture == null) {
			this.texture = null;
			this.ownsRegion = false;
			return;
		}
		if (this.ownsRegion && (this.texture.getTexture() == texture)) {
			// Status bars set their texture every frame; the region they have is set the way a new one would be.
			if (this.texCoord != null) {
				this.texture.setRegion(this.texCoord.getX(), this.texCoord.getZ(), this.texCoord.getY(),
						this.texCoord.getW());
			}
			else {
				this.texture.setRegion(texture);
			}
			return;
		}
		final TextureRegion texRegion;
		if (this.texCoord != null) {
			texRegion = new TextureRegion(texture, this.texCoord.getX(), this.texCoord.getZ(), this.texCoord.getY(),
					this.texCoord.getW());
		}
		else {
			texRegion = new TextureRegion(texture);
		}
		this.texture = texRegion;
		this.ownsRegion = true;
	}

	public void setTexture(final TextureRegion texture) {
		SimThreadGuard.assertGl();
		this.texture = texture;
		this.ownsRegion = false;
	}
}
