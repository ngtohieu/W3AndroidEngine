package com.etheller.warsmash.viewer5.handlers.w3x.save;

import com.etheller.warsmash.viewer5.handlers.w3x.DrawnHeight;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/**
 * Takes the place of a text tag in a saved game: the tag's own state, without the render side's tag or the stand-in that
 * passes changes to it. Once loaded, the simulation keeps this object, and {@link #show} makes the tag the render side
 * draws, which every later change is passed on to.
 */
public final class SavedTextTag extends TextTag {
	@SavedTransient
	private TextTag live;

	SavedTextTag(final TextTag tag) {
		super(tag);
	}

	/** After loading: the simulation's render controller makes the drawn tag again, with this tag's state. */
	void show(final CSimulation simulation) {
		if (this.live != null) {
			return;
		}
		attach(simulation.getSimulationRenderController().createTextTag());
	}

	void attach(final TextTag made) {
		if (made != null) {
			copyStateTo(made);
			this.live = made;
		}
	}

	@Override
	public TextTag drawn() {
		return this.live;
	}

	@Override
	public void setText(final String text) {
		super.setText(text);
		if (this.live != null) {
			this.live.setText(text);
		}
	}

	@Override
	public void setPosition(final float x, final float y, final DrawnHeight height) {
		if (this.live == null) {
			super.setPosition(x, y, height);
			return;
		}
		keepPosition(x, y, height);
		this.live.setPosition(x, y, height);
	}

	@Override
	public void setFadeStart(final float fadeStart) {
		super.setFadeStart(fadeStart);
		if (this.live != null) {
			this.live.setFadeStart(fadeStart);
		}
	}

	@Override
	public void setFontHeight(final float fontHeight) {
		super.setFontHeight(fontHeight);
		if (this.live != null) {
			this.live.setFontHeight(fontHeight);
		}
	}

	@Override
	public void setLifetime(final float lifetime) {
		super.setLifetime(lifetime);
		if (this.live != null) {
			this.live.setLifetime(lifetime);
		}
	}

	@Override
	public void setLifetimeDuration(final float lifetimeDuration) {
		super.setLifetimeDuration(lifetimeDuration);
		if (this.live != null) {
			this.live.setLifetimeDuration(lifetimeDuration);
		}
	}

	@Override
	public void setSuspended(final boolean suspended) {
		super.setSuspended(suspended);
		if (this.live != null) {
			this.live.setSuspended(suspended);
		}
	}

	@Override
	public void setHandleId(final int handleId) {
		super.setHandleId(handleId);
		if (this.live != null) {
			this.live.setHandleId(handleId);
		}
	}

	@Override
	public void setPosition(final float x, final float y, final float z) {
		super.setPosition(x, y, z);
		if (this.live != null) {
			this.live.setPosition(x, y, z);
		}
	}

	@Override
	public void setColor(final int r, final int g, final int b, final float alpha) {
		super.setColor(r, g, b, alpha);
		if (this.live != null) {
			this.live.setColor(r, g, b, alpha);
		}
	}

	@Override
	public void setVelocity(final float vx, final float vy) {
		super.setVelocity(vx, vy);
		if (this.live != null) {
			this.live.setVelocity(vx, vy);
		}
	}

	@Override
	public void setVisible(final boolean visible) {
		super.setVisible(visible);
		if (this.live != null) {
			this.live.setVisible(visible);
		}
	}

	@Override
	public void setPermanent(final boolean permanent) {
		super.setPermanent(permanent);
		if (this.live != null) {
			this.live.setPermanent(permanent);
		}
	}

	@Override
	public void setCentered(final boolean centered) {
		super.setCentered(centered);
		if (this.live != null) {
			this.live.setCentered(centered);
		}
	}

	@Override
	public void setCenteredOnPoint(final boolean centeredOnPoint) {
		super.setCenteredOnPoint(centeredOnPoint);
		if (this.live != null) {
			this.live.setCenteredOnPoint(centeredOnPoint);
		}
	}

	@Override
	public void setReceivingPlayer(final int receivingPlayer) {
		super.setReceivingPlayer(receivingPlayer);
		if (this.live != null) {
			this.live.setReceivingPlayer(receivingPlayer);
		}
	}
}
