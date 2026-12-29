package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import java.util.Set;

import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

public class CFogModifierJassSingle extends AllocatedHandle implements CFogModifierJass, SavedAddedFields {
	private final int playerIndex;
	private final CFogModifier modifier;
	/** The step it was made in, and the players who get its state once, a bit each. */
	@SavedDefault("0")
	private int madeTick;
	@SavedDefault("0")
	private int shownTo;

	public CFogModifierJassSingle(int playerIndex, CFogModifier modifier) {
		this.playerIndex = playerIndex;
		this.modifier = modifier;
	}

	/** A save from before modifiers knew whether a script made them: this one stands for one a script did. */
	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		this.modifier.setScripted();
	}

	@Override
	public void setEnabled(boolean flag) {
		this.modifier.setEnabled(flag);
	}

	@Override
	public void show(final CSimulation game) {
		this.madeTick = game.getGameTurnTick();
		final CPlayer owner = game.getPlayer(this.playerIndex);
		this.shownTo = 1 << this.playerIndex;
		// Measured on 1.29: the allies that share vision with the owner when it is made get its state once as well,
		// whatever the shared vision flag says.
		for (int i = 0, n = game.getGameData().getMaxPlayers(); i < n; i++) {
			if ((i != this.playerIndex) && (owner.hasAlliance(i, CAllianceType.SHARED_VISION)
					|| owner.hasAlliance(i, CAllianceType.SHARED_VISION_FORCED))) {
				this.shownTo |= 1 << i;
			}
		}
		if (this.madeTick == 0) {
			applyNow(game);
		}
		else {
			// Measured on 1.29: in the game it does so at the next step, 0.05 s later, and not at all when it is
			// destroyed before that; the next update of the whole fog leaves the place fogged.
			game.showAtNextStep(this);
		}
	}

	/** The step it was made in. */
	public int getMadeTick() {
		return this.madeTick;
	}

	public void applyNow(final CSimulation game) {
		applyTo(game, game.getPlayer(this.playerIndex));
		for (int i = 0, n = game.getGameData().getMaxPlayers(); i < n; i++) {
			if ((i != this.playerIndex) && ((this.shownTo & (1 << i)) != 0)) {
				applyTo(game, game.getPlayer(i));
			}
		}
	}

	private void applyTo(final CSimulation game, final CPlayer player) {
		this.modifier.applyNow(game, player);
		// Measured: a reveal made while the map sets up, though destroyed at once, leaves the structures of others
		// remembered; one made during play leaves nothing.
		if (game.getGameTurnTick() == 0) {
			for (final CUnit unit : game.getUnitsIncludingNew()) {
				if (unit.isBuilding() && !unit.isHidden() && (unit.getPlayerIndex() != player.getId())
						&& (player.getFogOfWar().getFogState(game, game.getPathingGrid(), unit.getX(),
								unit.getY()) == CFogState.VISIBLE)) {
					unit.markSeenAtStart(player.getId());
				}
			}
		}
	}

	@Override
	public void destroy(CSimulation game) {
		game.forgetFogModifierToShow(this);
		game.getPlayer(this.playerIndex).removeFogModifer(game, this.modifier);
	}

}
