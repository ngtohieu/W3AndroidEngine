package com.etheller.warsmash.viewer5.handlers.w3x;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.warsmash.parsers.fdf.frames.ColorCodedText;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;

public class TextTag implements CHandle {
	public static final int NO_RECEIVING_PLAYER = -1;

	private final Vector3 position;
	private final Vector2 velocity;
	private String text;
	// A saved game keeps the colour as numbers: render types such as Color are left out of it.
	@SavedDefault("1")
	private float red;
	@SavedDefault("1")
	private float green;
	@SavedDefault("1")
	private float blue;
	@SavedDefault("1")
	private float alpha;
	@SavedTransient
	private Color color;
	private float lifetimeDuration;
	private float fadeStart;
	private float fontHeight;
	private int handleId;
	private final Vector2 screenCoordTravelOffset;
	private float lifetime = 0;
	@SavedTransient
	private boolean over;
	/** Age in game time, which the simulation counts so a script tag's id comes back at the same step everywhere. */
	private float gameAge = 0;
	private boolean suspended;
	private boolean visible;
	private boolean permanent;
	private boolean centered;
	private boolean centeredOnPoint;
	private int receivingPlayer = NO_RECEIVING_PLAYER;
	@SavedTransient
	private ColorCodedText layout;
	/** The height given last while the render side has yet to tell it, for the copies that do not draw. */
	@SavedTransient
	private DrawnHeight drawnHeight;

	public TextTag(final Vector3 position, final Vector2 velocity, final String text, final Color color,
			final float lifetimeDuration, final float fadeStart, final float fontHeight, final int handleId) {
		this.position = position;
		this.velocity = velocity;
		this.text = text;
		this.red = color.r;
		this.green = color.g;
		this.blue = color.b;
		this.alpha = color.a;
		this.lifetimeDuration = lifetimeDuration;
		this.fadeStart = fadeStart;
		this.fontHeight = fontHeight;
		this.handleId = handleId;
		this.screenCoordTravelOffset = new Vector2(0, 0);
		this.visible = true;
		this.position.z += 10f;
	}

	/** A copy of the tag's state, for a stand-in that takes its place. */
	protected TextTag(final TextTag other) {
		other.settleHeight();
		this.position = new Vector3(other.position);
		this.velocity = new Vector2(other.velocity);
		this.text = other.text;
		this.red = other.red;
		this.green = other.green;
		this.blue = other.blue;
		this.alpha = other.alpha;
		this.lifetimeDuration = other.lifetimeDuration;
		this.fadeStart = other.fadeStart;
		this.fontHeight = other.fontHeight;
		this.handleId = other.handleId;
		this.screenCoordTravelOffset = new Vector2(other.screenCoordTravelOffset);
		this.lifetime = other.lifetime;
		this.gameAge = other.gameAge;
		this.suspended = other.suspended;
		this.visible = other.visible;
		this.permanent = other.permanent;
		this.centered = other.centered;
		this.centeredOnPoint = other.centeredOnPoint;
		this.receivingPlayer = other.receivingPlayer;
	}

	/**
	 * Gives another tag this one's state through its setters, so a tag that passes its changes on (to the render side)
	 * passes all of it.
	 */
	public void copyStateTo(final TextTag target) {
		settleHeight();
		target.setText(this.text);
		// the setter adds the lift the constructor gave
		target.setPosition(this.position.x, this.position.y, this.position.z - 10f);
		target.setVelocity(this.velocity.x, this.velocity.y);
		target.setColor(Math.round(this.red * 255f), Math.round(this.green * 255f), Math.round(this.blue * 255f),
				this.alpha * 255f);
		target.setFontHeight(this.fontHeight);
		target.setFadeStart(this.fadeStart);
		target.setLifetimeDuration(this.lifetimeDuration);
		// the age the simulation counted; a stand-in for the render side's tag does not run its frames
		target.setLifetime(this.gameAge);
		target.setPermanent(this.permanent);
		target.setSuspended(this.suspended);
		target.setVisible(this.visible);
		target.setCentered(this.centered);
		target.setCenteredOnPoint(this.centeredOnPoint);
		target.setReceivingPlayer(this.receivingPlayer);
		target.setHandleId(this.handleId);
		target.gameAge = this.gameAge;
	}

	/** The tag the render side draws for this one: itself, unless it is a stand-in. Null when none is drawn. */
	public TextTag drawn() {
		return this;
	}

	public boolean update(final float deltaTime) {
		if (this.suspended) {
			return false;
		}
		this.screenCoordTravelOffset.add(this.velocity.x * deltaTime, this.velocity.y * deltaTime);
		this.lifetime += deltaTime;
		if (this.permanent) {
			return false;
		}
		this.over = this.lifetime > this.lifetimeDuration;
		return this.over;
	}

	/** Whether an update told its time is over, after which it is drawn no more. */
	public boolean isOver() {
		return this.over;
	}

	public Vector3 getPosition() {
		return this.position;
	}

	public float getRemainingLife() {
		return this.lifetimeDuration - this.lifetime;
	}

	public Color getColor() {
		if (this.color == null) {
			this.color = new Color(this.red, this.green, this.blue, this.alpha);
		}
		return this.color;
	}

	/**
	 * The alpha the tag is drawn with. A permanent tag is opaque whatever the alpha of its color; one that is fading
	 * takes the share of its fade still to go instead of that alpha.
	 */
	public float getDrawAlpha() {
		if (this.permanent) {
			return 1f;
		}
		final float fadingSeconds = this.lifetimeDuration - this.fadeStart;
		if ((fadingSeconds > 0) && (this.lifetime > this.fadeStart)) {
			return Math.max(0f, Math.min(1f, getRemainingLife() / fadingSeconds));
		}
		return this.alpha;
	}

	public String getText() {
		return this.text;
	}

	public void setText(final String text) {
		this.text = text;
	}

	public Vector2 getScreenCoordTravelOffset() {
		return this.screenCoordTravelOffset;
	}

	public float getFadeStart() {
		return this.fadeStart;
	}

	public void setFadeStart(final float fadeStart) {
		this.fadeStart = fadeStart;
	}

	public float getFontHeight() {
		return this.fontHeight;
	}

	public void setFontHeight(final float fontHeight) {
		this.fontHeight = fontHeight;
	}

	public void setLifetime(final float lifetime) {
		this.lifetime = lifetime;
		this.gameAge = lifetime;
	}

	/** @return true once a tag that is not permanent has outlived its lifespan */
	public boolean advanceGameAge(final float seconds) {
		if (this.permanent || this.suspended) {
			return false;
		}
		this.gameAge += seconds;
		return this.gameAge > this.lifetimeDuration;
	}

	public float getLifetimeDuration() {
		return this.lifetimeDuration;
	}

	public void setLifetimeDuration(final float lifetimeDuration) {
		this.lifetimeDuration = lifetimeDuration;
	}

	public boolean isSuspended() {
		return this.suspended;
	}

	public void setSuspended(final boolean suspended) {
		this.suspended = suspended;
	}

	@Override
	public int getHandleId() {
		return this.handleId;
	}

	public void setHandleId(final int handleId) {
		this.handleId = handleId;
	}

	public void setPosition(final float x, final float y, final float z) {
		this.position.set(x, y, z);
		this.position.z += 10f;
		this.drawnHeight = null;
	}

	/** As {@link #setPosition(float, float, float)} with a height the render side tells. */
	public void setPosition(final float x, final float y, final DrawnHeight height) {
		setPosition(x, y, height.get());
	}

	/** For a copy that does not draw: takes the place, and the height once a save asks for it. */
	protected final void keepPosition(final float x, final float y, final DrawnHeight height) {
		this.position.set(x, y, 0);
		this.drawnHeight = height;
	}

	/** Render thread, before the state is saved or copied: a height still to be told is put into the position. */
	public final void settleHeight() {
		if (this.drawnHeight != null) {
			this.position.z = this.drawnHeight.get() + 10f;
			this.drawnHeight = null;
		}
	}

	public void setColor(final int r, final int g, final int b, final float alpha) {
		this.red = r / 255.0f;
		this.green = g / 255.0f;
		this.blue = b / 255.0f;
		this.alpha = alpha / 255f;
		if (this.color != null) {
			this.color.set(this.red, this.green, this.blue, this.alpha);
		}
	}

	public void setVelocity(final float vx, final float vy) {
		this.velocity.set(vx, vy);
	}

	public boolean isVisible() {
		return this.visible;
	}

	public void setVisible(final boolean visible) {
		this.visible = visible;
	}

	public boolean isPermanent() {
		return this.permanent;
	}

	public void setPermanent(final boolean permanent) {
		this.permanent = permanent;
	}

	public void setCentered(final boolean centered) {
		this.centered = centered;
	}

	public boolean isCentered() {
		return this.centered;
	}

	/** The text the game makes for a unit is centered across the point, but its bottom line stays on the point. */
	public void setCenteredOnPoint(final boolean centeredOnPoint) {
		this.centeredOnPoint = centeredOnPoint;
	}

	public boolean isCenteredOnPoint() {
		return this.centeredOnPoint;
	}

	/** The player the text is for; every other player is not shown it. NO_RECEIVING_PLAYER shows it to all. */
	public void setReceivingPlayer(final int receivingPlayer) {
		this.receivingPlayer = receivingPlayer;
	}

	public boolean isShownTo(final int playerIndex) {
		return (this.receivingPlayer == NO_RECEIVING_PLAYER) || (this.receivingPlayer == playerIndex);
	}

	/** The text laid out for drawing, kept by the renderer between frames. */
	public ColorCodedText getLayout() {
		if (this.layout == null) {
			this.layout = new ColorCodedText();
		}
		return this.layout;
	}
}
