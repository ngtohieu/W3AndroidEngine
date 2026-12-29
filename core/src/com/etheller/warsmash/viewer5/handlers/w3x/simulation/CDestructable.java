package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Set;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CDestructableBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CDestructable extends CWidget implements SavedAddedFields {

	private final CDestructableType destType;
	private final RemovablePathingMapInstance pathingInstance;
	private final RemovablePathingMapInstance pathingInstanceDeath;
	/** What the simulation tells about animations and wakes: the peer's own listener, or a stand-in that records them. */
	@SavedTransient
	private CUnitAnimationListener unitAnimationListener;
	/** The listener the peer made; the render side's, never called by the simulation when a stand-in is set. */
	@SavedTransient
	private CUnitAnimationListener peerAnimationListener;
	@SavedTransient
	private boolean simulationListenerSet;
	private CWalkableState walkableState;
	/** Who holds it for the height on it, told when it is removed. */
	@SavedTransient
	private Consumer<CDestructable> walkableRemoval;
	@SavedTransient
	private Supplier<? extends CUnitAnimationListener> unitAnimationListenerSource;
	private boolean removedFromGame;
	private boolean removalBegun;
	@SavedTransient
	private boolean removalQueued;
	private boolean invulnerable;
	private boolean blighted;
	private Rectangle registeredEnumRectangle;
	/** The number of its coming into the cell of the map it is in; 0 in a save from before they were counted. */
	@SavedDefault("0")
	long cellEntry;

	private List<CDestructableBuff> buffs;
	private float maxLifeOverride = -1;
	private float occluderHeightOverride = -1;
	/** Animation speed a script gave the destructable, or null while it has given none; never read by the game. */
	private Float scriptAnimationSpeed;
	/** What scripts gave its look, never read by the game: a player's colour, a tint (null while none did), hidden. */
	private Integer scriptPlayerColor;
	private float[] scriptVertexColor;
	private boolean scriptHidden;
	/** The type a script made it look like, or null for its own; it stays of its own type in all else. */
	private War3ID scriptSkin;

	public CDestructable(final int handleId, final float x, final float y, final float life,
			final CDestructableType destTypeInstance, final RemovablePathingMapInstance pathingInstance,
			final RemovablePathingMapInstance pathingInstanceDeath) {
		super(handleId, x, y, life);
		this.destType = destTypeInstance;
		this.pathingInstance = pathingInstance;
		this.pathingInstanceDeath = pathingInstanceDeath;
		if ((this.destType.getOcclusionHeight() > 0) && (pathingInstance != null)) {
			blockSight();
		}
	}

	/** The animation speed a script gave the destructable, or null while it has given none. */
	public Float getScriptAnimationSpeed() {
		return this.scriptAnimationSpeed;
	}

	public void setScriptAnimationSpeed(final Float scriptAnimationSpeed) {
		this.scriptAnimationSpeed = scriptAnimationSpeed;
	}

	/** The number of the player colour a script gave the destructable, or null while it has given none. */
	public Integer getScriptPlayerColor() {
		return this.scriptPlayerColor;
	}

	public void setScriptPlayerColor(final Integer scriptPlayerColor) {
		this.scriptPlayerColor = scriptPlayerColor;
	}

	/** The tint a script gave the destructable (red, green, blue, alpha from 0 to 1), or null while it has given none. */
	public float[] getScriptVertexColor() {
		return this.scriptVertexColor;
	}

	public void setScriptVertexColor(final float[] scriptVertexColor) {
		this.scriptVertexColor = scriptVertexColor;
	}

	/** The type a script made the destructable look like, or null for its own. */
	public War3ID getScriptSkin() {
		return this.scriptSkin;
	}

	public void setScriptSkin(final War3ID scriptSkin) {
		this.scriptSkin = scriptSkin;
	}

	/** Whether a script hid the destructable. */
	public boolean isScriptHidden() {
		return this.scriptHidden;
	}

	/** Null for one that is not walked on. */
	public CWalkableState getWalkableState() {
		return this.walkableState;
	}

	public void setWalkableState(final CWalkableState walkableState) {
		this.walkableState = walkableState;
	}

	public void setWalkableRemoval(final Consumer<CDestructable> walkableRemoval) {
		this.walkableRemoval = walkableRemoval;
	}

	/** What the loading game knows of a walkable one is from its start: one that has fallen since stays down. */
	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("walkableState") && (this.walkableState != null)) {
			this.walkableState.play(isDead() ? "death" : "stand", -1000000);
		}
	}

	/** Keeps up with the animation a script or a change of life gives it, for the height on it. */
	public void playWalkableAnimation(final CSimulation simulation, final String animation) {
		if (this.walkableState != null) {
			this.walkableState.play(animation, simulation.getGameTurnTick());
		}
	}

	public void queueWalkableAnimation(final CSimulation simulation, final String animation) {
		if (this.walkableState != null) {
			this.walkableState.queue(animation, simulation.getGameTurnTick());
		}
	}

	public void setScriptHidden(final boolean scriptHidden) {
		this.scriptHidden = scriptHidden;
	}

	@Override
	public float getFlyHeight() {
		return 0;
	}

	@Override
	public float getImpactZ() {
		return 0; // TODO maybe from DestructableType
	}

	/** The facing its pathing map was laid into the grid with (the type's fixed rotation, e.g. 0 for a vertical gate). */
	public int getPathingRotation() {
		if (this.pathingInstance != null) {
			return this.pathingInstance.getRotationInput();
		}
		if (this.pathingInstanceDeath != null) {
			return this.pathingInstanceDeath.getRotationInput();
		}
		return 270;
	}

	public Rectangle getOrCreateRegisteredEnumRectangle() {
		if (this.registeredEnumRectangle == null) {
			ArgbImage pathingPixelMap = this.destType.getPathingPixelMap();
			ArgbImage pathingDeathPixelMap = this.destType.getPathingDeathPixelMap();
			if (pathingPixelMap == null) {
				pathingPixelMap = PathingGrid.BLANK_PATHING;
			}
			if (pathingDeathPixelMap == null) {
				pathingDeathPixelMap = PathingGrid.BLANK_PATHING;
			}
			final float width = Math.max(pathingPixelMap.getWidth() * 16, pathingDeathPixelMap.getWidth() * 16);
			final float height = Math.max(pathingPixelMap.getHeight() * 16, pathingDeathPixelMap.getHeight() * 16);
			this.registeredEnumRectangle = new Rectangle(getX() - (width / 2), getY() - (height / 2), width, height);
		}
		return this.registeredEnumRectangle;
	}

	@Override
	public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
			final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
			final float amount) {
		if (isInvulnerable()) {
			return 0;
		}
		final float damage = finiteDamage(amount);
		final boolean wasDead = isDead();
		this.life -= damage;
		if ((this.life < 0) || wasDead) {
			// Measured on 1.29: a destructable killed by damage reads 0 life, not the overkill.
			this.life = 0;
		}
		changed(simulation);
		simulation.destructableDamageEvent(this, weaponSoundType, this.destType.getArmorType());
		if (!wasDead && isDead()) {
			kill(simulation);
		}
		return damage;
	}

	@Override
	public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
			final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
			final float damage, final float bonusDamage) {
		return this.damage(simulation, source, flags, attackType, damageType, weaponSoundType, damage + bonusDamage);
	}

	private void kill(final CSimulation simulation) {
		playWalkableAnimation(simulation, "death");
		if (this.pathingInstance != null) {
			// out of the grid first, so that its cells change once
			this.pathingInstance.remove();
			this.pathingInstance.setOccluderHeight(0);
		}
		if (this.pathingInstanceDeath != null) {
			this.pathingInstanceDeath.add();
		}
		if (this.buffs != null) {
			for (int i = this.buffs.size() - 1; i >= 0; i--) {
				// okay if it removes self from this during onDeath() because of reverse
				// iteration order
				this.buffs.get(i).onDeath(simulation, this);
			}
		}
		fireDeathEvents(simulation);
	}

	@Override
	public void setLife(final CSimulation simulation, final float life) {
		final boolean wasDead = isDead();
		super.setLife(simulation, life);
		changed(simulation);
		if (isDead() && !wasDead) {
			kill(simulation);
		}
		else if (!isDead() && wasDead) {
			playWalkableAnimation(simulation, "birth");
			queueWalkableAnimation(simulation, "stand");
			if (this.pathingInstanceDeath != null) {
				this.pathingInstanceDeath.remove();
			}
			if (this.pathingInstance != null) {
				if (getOccluderHeight() > 0) {
					blockSight();
				}
				this.pathingInstance.add();
			}
		}
	}

	@Override
	public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
			final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (targetsAllowed.containsAll(this.destType.getTargetedAs())) {
			if (isDead()) {
				if (targetsAllowed.contains(CTargetType.DEAD)) {
					return true;
				}
				receiver.targetCheckFailed(CommandStringErrorKeys.TARGET_MUST_BE_LIVING);
			}
			else {
				if (!targetsAllowed.contains(CTargetType.DEAD) || targetsAllowed.contains(CTargetType.ALIVE)) {
					return true;
				}
				receiver.targetCheckFailed(CommandStringErrorKeys.SOMETHING_IS_BLOCKING_THAT_TREE_STUMP);
			}
		}
		else {
			if (this.destType.getTargetedAs().contains(CTargetType.TREE)
					&& !targetsAllowed.contains(CTargetType.TREE)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_TREES);
			}
			else if (this.destType.getTargetedAs().contains(CTargetType.DEBRIS)
					&& !targetsAllowed.contains(CTargetType.DEBRIS)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_DEBRIS);
			}
			else if (this.destType.getTargetedAs().contains(CTargetType.WALL)
					&& !targetsAllowed.contains(CTargetType.WALL)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_WALLS);
			}
			else if (this.destType.getTargetedAs().contains(CTargetType.BRIDGE)
					&& !targetsAllowed.contains(CTargetType.BRIDGE)) {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_BRIDGES);
			}
			else {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_THIS_UNIT);
			}
		}
		return false;
	}

	@Override
	public <T> T visit(final AbilityTargetVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	public <T> T visit(final CWidgetVisitor<T> visitor) {
		return visitor.accept(this);
	}

	public CDestructableType getDestType() {
		return this.destType;
	}

	/** The peer's listener. The simulation uses it unless {@link #setSimulationAnimationListener} gave it a stand-in. */
	public void setUnitAnimationListener(final CUnitAnimationListener peerAnimationListener) {
		this.peerAnimationListener = peerAnimationListener;
		if (!this.simulationListenerSet) {
			this.unitAnimationListener = peerAnimationListener;
		}
	}

	/** The listener the peer made, made now if the peer has left it for when it is first asked for; render side only. */
	public CUnitAnimationListener makePeerAnimationListener() {
		if ((this.peerAnimationListener == null) && (this.unitAnimationListenerSource != null)) {
			return this.unitAnimationListenerSource.get();
		}
		return this.peerAnimationListener;
	}

	/** With a simulation thread: the listener the simulation calls, made before the peer exists. */
	public void setSimulationAnimationListener(final CUnitAnimationListener listener) {
		this.unitAnimationListener = listener;
		this.simulationListenerSet = true;
	}

	public boolean hasSimulationAnimationListener() {
		return this.simulationListenerSet;
	}

	/** The listener the peer registered; render side only. */
	public CUnitAnimationListener getPeerAnimationListener() {
		return this.peerAnimationListener;
	}

	/** For a destructable whose listener is only made when it is first needed. */
	public void setUnitAnimationListenerSource(final Supplier<? extends CUnitAnimationListener> source) {
		this.unitAnimationListenerSource = source;
	}

	public CUnitAnimationListener getUnitAnimationListener() {
		if ((this.unitAnimationListener == null) && (this.unitAnimationListenerSource != null)) {
			return this.unitAnimationListenerSource.get();
		}
		return this.unitAnimationListener;
	}

	@Override
	public float getMaxLife() {
		return this.maxLifeOverride >= 0 ? this.maxLifeOverride : this.destType.getMaxLife();
	}

	/**
	 * SetDestructableMaxLife, measured: the life keeps its share of the maximum.
	 */
	public void setMaxLife(final CSimulation simulation, final float maxLife) {
		final float previousMax = getMaxLife();
		final float share = previousMax > 0 ? getLife() / previousMax : 1;
		this.maxLifeOverride = maxLife;
		if (!isDead()) {
			setLife(simulation, maxLife * share);
		}
		else if (!this.removedFromGame) {
			simulation.getDestructableChanges().add(this);
		}
	}

	public float getOccluderHeight() {
		return this.occluderHeightOverride >= 0 ? this.occluderHeightOverride : this.destType.getOcclusionHeight();
	}

	public void setOccluderHeight(final float height) {
		this.occluderHeightOverride = height;
		if (!isDead() && (this.pathingInstance != null)) {
			blockSight();
		}
	}

	private void blockSight() {
		this.pathingInstance.setOccludesAtCentre(!this.destType.isFatLineOfSight());
		this.pathingInstance.setOccluderHeight(getOccluderHeight());
	}

	public void setInvulnerable(final boolean invulnerable) {
		this.invulnerable = invulnerable;
	}

	@Override
	public boolean isInvulnerable() {
		return this.invulnerable;
	}

	public void setBlighted(final CSimulation simulation, final boolean blighted) {
		this.blighted = blighted;
		changed(simulation);
	}

	/** Called after every change of what the render side sees of it. */
	private void changed(final CSimulation simulation) {
		if (this.removedFromGame) {
			return;
		}
		simulation.getDestructableChanges().add(this);
		if (this.unitAnimationListener != null) {
			this.unitAnimationListener.wake();
		}
	}

	public boolean isBlighted() {
		return this.blighted;
	}

	public boolean checkIsOnBlight(final CSimulation game) {
		return !game.getPathingGrid().checkPathingTexture(getX(), getY(), 0, this.destType.getPathingPixelMap(),
				EnumSet.of(CBuildingPathingType.BLIGHTED), EnumSet.noneOf(CBuildingPathingType.class),
				game.getWorldCollision(), null);
	}

	@Override
	public double distance(final float x, final float y) {
		return StrictMath.sqrt(distanceSquaredNoCollision(x, y));
	}

	public void add(final CSimulation simulation, final CDestructableBuff buff) {
		if (this.buffs == null) {
			this.buffs = new ArrayList<>();
		}
		this.buffs.add(buff);
		buff.onAdd(simulation, this);
	}

	public void remove(final CSimulation simulation, final CDestructableBuff buff) {
		if (this.buffs == null) {
			// none was ever added
			return;
		}
		this.buffs.remove(buff);
		buff.onRemove(simulation, this);
	}
	
	public List<CDestructableBuff> getBuffs() {
		return this.buffs;
	}

	public void onRemove(CSimulation cSimulation) {
		if (this.pathingInstance != null) {
			this.pathingInstance.remove();
		}
		if (this.pathingInstanceDeath != null) {
			this.pathingInstanceDeath.remove();
		}
		if (!isDead()) {
			// a script gave it life again in the step it was removed in
			this.life = 0;
			changed(cSimulation);
		}
		this.removedFromGame = true;
		if (this.walkableRemoval != null) {
			this.walkableRemoval.accept(this);
		}
	}

	/** Whether the game was asked to remove it and does so at the end of the step it is in. */
	public boolean isRemovalQueued() {
		return this.removalQueued;
	}

	/** False if it is being removed already: its own death trigger may remove it as well. */
	boolean beginRemoval() {
		final boolean first = !this.removalBegun;
		this.removalBegun = true;
		return first;
	}

	void queueRemoval() {
		this.removalQueued = true;
	}

	/** Measured (1.29): a removed destructable's handle reads position 0 and type 0. */
	public boolean isRemovedFromGame() {
		return this.removedFromGame;
	}
}
