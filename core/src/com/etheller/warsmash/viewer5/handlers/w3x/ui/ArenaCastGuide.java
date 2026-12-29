package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Collection;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.warden.CAbilityBlink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.PointAbilityTargetCheckReceiver;

/**
 * What the wheel of {@link HeroArenaHud} aims at: it starts the command of the button as a tap would, finds what
 * lies where the wheel points (the unit the skill would hit, else the ground), marks it on the ground with the game's
 * own range and area pictures, and at the end gives the order a click there would give.
 */
final class ArenaCastGuide {
	/** A skill that reaches over the whole map is aimed within about what the screen shows. */
	static final float FARTHEST = 2000f;
	private static final float BLINK_PART = 0.97f;
	/** The reach of a skill whose data name none. */
	private static final float UNKNOWN_RANGE = 600f;
	/** The ring stands this far from the middle of the range pictures, of half their side. */
	private static final float RING_PART = 0.97f;
	private static final String PLAIN_RING = "ReplaceableTextures\\Selection\\SelectionCircleLarge.blp";
	/** The base skills whose effect runs in a line from the caster. */
	private static final String LINES = "AOsh,AUcs,AUim,ANbf";

	private final MeleeUI ui;
	private boolean aiming;
	private int orderId;
	/** The aimed ability when it is one of the hero's own, so that its loss ends the aim. */
	private CAbilityView ownAbility;
	private boolean abilityLost;
	private float range;
	private float area;
	private float lineWidth;

	private float heroX;
	private float heroY;
	private float pushX;
	private float pushY;
	private float tolerancePx;
	private final float[] ground = new float[2];
	private RenderWidget target;
	private RenderWidget lit;
	private boolean takesPoint;
	private boolean calledOff;
	/** Whether {@link #ground} is this aim's, not the one before. */
	private boolean grounded;

	private SplatMover ring;
	private SplatMover areaMark;
	private float ringX;
	private float ringY;
	private float areaX;
	private float areaY;
	private final AbilityPointTarget point = new AbilityPointTarget();
	private final Vector3 world = new Vector3();
	private final Vector2 screen = new Vector2();
	private final Runnable find = this::find;
	private final CWidgetFilterFunction heroes = this::takesHero;

	ArenaCastGuide(final MeleeUI ui) {
		this.ui = ui;
	}

	/** Whether a tap on the button would wait for a target: a spell or an item ready to be used, not a plain command. */
	boolean aims(final int abilityHandleId, final int orderId, final boolean item) {
		final RenderUnit selected = this.ui.selectedUnit;
		if ((selected == null) || (orderId == 0)) {
			return false;
		}
		final CUnit unit = selected.getSimulationUnit();
		final CAbility ability = item ? unit.getInventoryData() : byHandle(unit, abilityHandleId);
		if ((ability == null) || (spell(ability, orderId) == null)) {
			return false;
		}
		final int player = this.ui.localPlayer.getId();
		final BooleanAbilityActivationReceiver ready = BooleanAbilityActivationReceiver.INSTANCE.reset();
		ability.checkCanUse(this.ui.war3MapViewer.simulation, unit, player, orderId, false, ready);
		if (!ready.isOk()) {
			return false;
		}
		final BooleanAbilityTargetCheckReceiver<Void> none = BooleanAbilityTargetCheckReceiver.<Void>getInstance()
				.reset();
		ability.checkCanTargetNoTarget(this.ui.war3MapViewer.simulation, unit, player, orderId, false, none);
		return !none.isTargetable() || ability.needsTargetFromCommandCard(orderId);
	}

	private static CAbility byHandle(final CUnit unit, final int handle) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability.getHandleId() == handle) {
				return ability;
			}
		}
		return null;
	}

	/** The spell the command casts, the one of the item for an item; null when it is no spell. */
	private CAbilityView spell(final CAbilityView ability, final int orderId) {
		if (ability instanceof CAbilityInventory) {
			final CAbility used = ((CAbilityInventory) ability).getUsedAbility(this.ui.war3MapViewer.simulation, orderId);
			return isSpell(used) ? used : null;
		}
		return isSpell(ability) ? ability : null;
	}

	private static boolean isSpell(final CAbilityView ability) {
		return (ability instanceof CAbilitySpellBase) || (ability instanceof AbilityBuilderAbility);
	}

	/**
	 * The command that now waits for its target is aimed by the wheel.
	 *
	 * @return false when none waits, as when the tap was refused
	 */
	boolean begin() {
		final CAbilityView active = this.ui.activeCommand;
		final CAbilityView spell = active == null ? null : spell(active, this.ui.activeCommandOrderId);
		if (spell == null) {
			return false;
		}
		if (this.ui.placementCursor != null) {
			// The command was already waiting after a tap: its mark under the last touch gives way to the wheel's.
			this.ui.placementCursor.destroy(Gdx.gl30, this.ui.war3MapViewer.terrain.centerOffset);
			this.ui.placementCursor = null;
		}
		this.aiming = true;
		this.abilityLost = false;
		this.ownAbility = (this.ui.activeCommandUnit != null)
				&& this.ui.activeCommandUnit.getSimulationUnit().getAbilities().contains(active) ? active : null;
		this.gate.reset();
		this.orderId = this.ui.activeCommandOrderId;
		this.range = wheelRange(castRange(spell));
		this.area = spell instanceof GenericSingleIconActiveAbility
				? ((GenericSingleIconActiveAbility) spell).getUIAreaOfEffect()
				: Float.NaN;
		this.lineWidth = 0;
		if (isLine(spell.getCode())) {
			final float width = spell instanceof AbilityBuilderAbility ? ((AbilityBuilderAbility) spell).getArea() : this.area;
			this.lineWidth = Float.isNaN(width) ? 0 : 2 * width;
			this.area = Float.NaN;
		}
		this.target = null;
		this.takesPoint = false;
		this.calledOff = false;
		this.grounded = false;
		return true;
	}

	private static float castRange(final CAbilityView spell) {
		if (spell instanceof CAbilityBlink) {
			// Past its range a blink falls short by a fifth, so the rim stays a little inside it for a hero on the move.
			return ((CAbilityBlink) spell).getMaximumRange() * BLINK_PART;
		}
		return spell instanceof CAbilitySpellBase ? ((CAbilitySpellBase) spell).getCastRange()
				: ((AbilityBuilderAbility) spell).getCastRange();
	}

	/** The range the rim of the wheel stands for. */
	static float wheelRange(final float castRange) {
		return !(castRange > 0) ? UNKNOWN_RANGE : Math.min(castRange, FARTHEST);
	}

	static boolean isLine(final War3ID code) {
		return (code != null) && LINES.contains(code.toString());
	}

	boolean isAiming() {
		return this.aiming;
	}

	/** Whether the command the wheel started still waits: a death, a script or a new selection may have ended it. */
	boolean isWaiting() {
		return this.aiming && !this.abilityLost && (this.ui.activeCommand != null)
				&& (this.ui.activeCommandOrderId == this.orderId)
				&& (this.ui.activeCommandUnit != null);
	}

	/** Where the wheel points now; with {@code calledOff} letting go would cast nothing. */
	void point(final float pushX, final float pushY, final float tolerancePx, final boolean calledOff) {
		this.pushX = pushX;
		this.pushY = pushY;
		this.tolerancePx = tolerancePx;
		this.calledOff = calledOff;
	}

	private final StepGate gate = new StepGate();

	/** On every frame while it aims: what the wheel points at moves with the hero and with the units there. */
	void update() {
		if (!isWaiting()) {
			return;
		}
		aimGround();
		if (this.calledOff) {
			this.target = null;
			this.takesPoint = false;
			this.gate.reset();
		}
		else {
			final int tick = this.ui.war3MapViewer.getPresentedTick();
			final long now = TimeUtils.millis();
			if (this.gate.isDue(tick, now) && this.ui.war3MapViewer.tryWhileSimulationHeld(this.find)) {
				this.gate.passed(tick, now);
			}
		}
		showMarks();
	}

	private void aimGround() {
		final War3MapViewer viewer = this.ui.war3MapViewer;
		final RenderUnit hero = this.ui.activeCommandUnit;
		this.heroX = hero.getX();
		this.heroY = hero.getY();
		final Vector3 right = viewer.worldScene.camera.directionX;
		final Rectangle playable = viewer.terrain.getPlayableMapArea();
		ArenaCastWheel.ground(this.heroX, this.heroY, right.x, right.y, this.pushX, this.pushY, this.range, playable,
				this.ground);
		this.grounded = true;
	}

	/** Whether letting go could cast at a place known by now, which {@link #groundX} then tells. */
	boolean leadsSomewhere() {
		return this.aiming && this.grounded && !this.calledOff;
	}

	/** What stands where the wheel points and whether the command takes it; with the simulation held. */
	private void find() {
		aimGround();
		final War3MapViewer viewer = this.ui.war3MapViewer;
		final RenderUnit hero = this.ui.activeCommandUnit;
		this.target = null;
		this.takesPoint = false;
		this.abilityLost = lost(this.ownAbility, hero.getSimulationUnit().getAbilities());
		if (this.abilityLost || this.calledOff) {
			return;
		}
		final PointAbilityTargetCheckReceiver receiver = PointAbilityTargetCheckReceiver.INSTANCE.reset();
		this.point.set(this.ground[0], this.ground[1]);
		this.ui.activeCommand.checkCanTarget(viewer.simulation, hero.getSimulationUnit(), this.ui.localPlayer.getId(),
				this.orderId, false, this.point, receiver);
		this.takesPoint = receiver.getTarget() != null;
		this.world.set(this.ground[0], this.ground[1], viewer.terrain.getGroundHeight(this.ground[0], this.ground[1]));
		viewer.worldScene.camera.worldToScreen(this.screen, this.world);
		final float x = this.screen.x;
		final float y = viewer.canvas.getHeight() - this.screen.y;
		this.ui.commands.activeCommandUnitTargetFilter.reset();
		final CWidgetFilterFunction filter = this.ui.arenaExtras.heroesOnly(this.ui.arenaSettings()) ? this.heroes
				: this.ui.commands.activeCommandUnitTargetFilter;
		this.target = viewer.rayPickUnit(x, y, filter);
		if ((this.target == null) && !this.takesPoint) {
			// A skill that needs a unit takes the nearest one it can be cast on.
			this.target = viewer.pickNearestUnit(x, y, this.tolerancePx, filter);
			if (this.target == null) {
				this.target = viewer.pickNearestTree(x, y, this.tolerancePx, filter);
			}
		}
	}

	/** The command's own filter, with units that are no heroes left out; a tree is still taken. */
	private boolean takesHero(final CWidget widget) {
		return (!(widget instanceof CUnit) || ((CUnit) widget).isHero())
				&& this.ui.commands.activeCommandUnitTargetFilter.call(widget);
	}

	/**
	 * The finger let go: the order goes where the wheel points, by the way a click goes, so what the game says of a wrong
	 * target is said as well; a refused one ends the aiming too.
	 */
	void release() {
		if (!isWaiting()) {
			end();
			return;
		}
		this.ui.war3MapViewer.whileSimulationHeld(this.find);
		final boolean off = this.calledOff;
		final RenderWidget unit = this.target;
		final float x = this.ground[0];
		final float y = this.ground[1];
		clearMarks();
		this.aiming = false;
		if (!off) {
			if (unit != null) {
				this.ui.commands.useActiveCommandOnUnit(MeleeUIInput.isShiftDown(), unit);
			}
			else {
				this.ui.input.useActiveCommandOnGround(MeleeUIInput.isShiftDown(), x, y);
			}
		}
		dropCommand();
	}

	/** Lets go of the aiming without an order, the command it started included. */
	void cancel() {
		if (!this.aiming) {
			return;
		}
		end();
		dropCommand();
	}

	private void dropCommand() {
		if ((this.ui.activeCommand != null) && (this.ui.activeCommandOrderId == this.orderId)
				&& (this.ui.draggingItem == null)) {
			this.ui.commands.openMenu(this.ui.commands.getSubMenuOrderId());
		}
	}

	/** Ends an aim whose command no longer waits, and drops the command when only its ability is gone. */
	void stop() {
		if (this.abilityLost) {
			this.ui.war3MapViewer.whileSimulationHeld(this::dropCommand);
		}
		end();
	}

	/** Whether an aim at one of the hero's own abilities has nothing left to cast; null for any other aim. */
	static boolean lost(final Object ownAbility, final Collection<?> held) {
		return (ownAbility != null) && !held.contains(ownAbility);
	}

	void end() {
		this.aiming = false;
		clearMarks();
	}

	private void showMarks() {
		final War3MapViewer viewer = this.ui.war3MapViewer;
		if (this.ring == null) {
			this.ring = viewer.terrain.addUberSplat(ringPath(), this.heroX, this.heroY, 10,
					this.range / RING_PART, true, true, true, true);
			this.ringX = this.heroX;
			this.ringY = this.heroY;
		}
		else if ((this.ringX != this.heroX) || (this.ringY != this.heroY)) {
			this.ringX = this.heroX;
			this.ringY = this.heroY;
			this.ring.setLocation(this.heroX, this.heroY, viewer.terrain.centerOffset);
		}
		final boolean areaShown = !this.calledOff && (this.area > 0) && ((this.target != null) || this.takesPoint);
		final float x = this.target != null ? this.target.getX() : this.ground[0];
		final float y = this.target != null ? this.target.getY() : this.ground[1];
		if (!areaShown) {
			if (this.areaMark != null) {
				this.areaMark.destroy(Gdx.gl30, viewer.terrain.centerOffset);
				this.areaMark = null;
			}
		}
		else if (this.areaMark == null) {
			this.areaMark = viewer.terrain.addUberSplat(this.ui.rootFrame.getSkinField("PlacementCursor"), x, y, 10,
					this.area, true, true, true, true);
			this.areaX = x;
			this.areaY = y;
		}
		else if ((this.areaX != x) || (this.areaY != y)) {
			this.areaX = x;
			this.areaY = y;
			this.areaMark.setLocation(x, y, viewer.terrain.centerOffset);
		}
		light(this.target);
	}

	/** The range picture of the console's race, or the plain circle for data older than those pictures. */
	private String ringPath() {
		final String path = this.ui.rootFrame.trySkinField("RangeIndicator");
		return (path == null) || "RangeIndicator".equals(path) ? PLAIN_RING : path;
	}

	/** The circle the game shows under a unit the cursor is over marks the one that would be hit. */
	private void light(final RenderWidget widget) {
		if (widget == this.lit) {
			return;
		}
		if (this.lit != null) {
			this.ui.war3MapViewer.clearUnitMouseOverHighlight(this.lit);
		}
		this.lit = widget;
		if ((widget != null) && (widget.getSelectionPreviewHighlight() == null)) {
			this.ui.war3MapViewer.showUnitMouseOverHighlight(widget);
		}
	}

	private void clearMarks() {
		if (this.ring != null) {
			this.ring.destroy(Gdx.gl30, this.ui.war3MapViewer.terrain.centerOffset);
			this.ring = null;
		}
		if (this.areaMark != null) {
			this.areaMark.destroy(Gdx.gl30, this.ui.war3MapViewer.terrain.centerOffset);
			this.areaMark = null;
		}
		light(null);
	}

	boolean isCalledOff() {
		return this.calledOff;
	}

	RenderWidget target() {
		return this.target;
	}

	boolean hasArea() {
		return this.area > 0;
	}

	/** How wide the skill's path is, 0 for a skill that has none. */
	float lineWidth() {
		return this.lineWidth;
	}

	float range() {
		return this.range;
	}

	float heroX() {
		return this.heroX;
	}

	float heroY() {
		return this.heroY;
	}

	float groundX() {
		return this.ground[0];
	}

	float groundY() {
		return this.ground[1];
	}
}
