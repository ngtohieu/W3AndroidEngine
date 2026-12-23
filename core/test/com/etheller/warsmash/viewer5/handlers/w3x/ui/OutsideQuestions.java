package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.PlayedFrames;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventPool;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameRing;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CBuildingPlaceSearch;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlacementGhostUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.BuildOnBuildingIntersector;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CWidgetAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.PointAbilityTargetCheckReceiver;

/**
 * What the screen of one player asks the simulation between two steps, asked in the same calls: the preview of a
 * building, the pointer over the ground, the units as they are drawn, the minimap, the panels and the command card.
 */
public final class OutsideQuestions {
	private static final int[] ORDERS = { OrderIds.smart, OrderIds.move, OrderIds.attack, OrderIds.stop,
			OrderIds.harvest, OrderIds.thunderbolt, OrderIds.bloodlust };

	private final int player;
	private final War3ID building;
	private final Random random;
	private final SimFrameWriter world;
	private final UiFrameWriter panels;
	private final CPlacementGhostUnits ghostUnits = new CPlacementGhostUnits();
	private final BuildOnBuildingIntersector buildOn = new BuildOnBuildingIntersector();
	private final Rectangle area = new Rectangle();
	/** Keeps the answers in use. */
	private long answers;

	public OutsideQuestions(final int player, final War3ID building, final long seed) {
		this.player = player;
		this.building = building;
		this.random = new Random(seed);
		this.world = new SimFrameWriter(new SimFrameRing(SimFrameRing.DEFAULT_CAPACITY, new RenderEventPool()), player);
		this.world.setAutoRelease(true);
		this.panels = new UiFrameWriter(PlayedFrames.pictures(), new FrameTemplateEnvironment(), null, null, player);
		this.panels.setItemPickup(true);
		this.world.setUiPart((game, frame) -> this.panels.write(game, frame.ui, frame.gameTimeMillis));
	}

	public long getAnswers() {
		return this.answers;
	}

	public void askAll(final CSimulation game) {
		for (final Runnable question : questions(game).values()) {
			question.run();
		}
	}

	/** Everything asked, by what asks it. */
	public Map<String, Runnable> questions(final CSimulation game) {
		final Rectangle map = game.getEntireMapBounds();
		final float x = map.x + (this.random.nextFloat() * map.width);
		final float y = map.y + (this.random.nextFloat() * map.height);
		final Map<String, Runnable> questions = new LinkedHashMap<>();
		questions.put("preview", () -> preview(game, x, y));
		questions.put("pointer", () -> pointer(game, x, y));
		questions.put("world and panels", () -> {
			select(game);
			drawn(game);
		});
		questions.put("minimap", () -> minimap(game, x, y));
		questions.put("order takers", () -> takers(game, x, y));
		questions.put("units under a rectangle", () -> marked(game, x, y));
		questions.put("types", () -> types(game));
		questions.put("timers and logs", () -> watched(game));
		return questions;
	}

	/** All the interface asks of one ability: whether it can be used and what it can be aimed at, for one order. */
	public void ability(final CSimulation game, final CUnit unit, final CAbility ability, final int order,
			final List<? extends CWidget> targets) {
		for (final boolean auto : new boolean[] { false, true }) {
			final BooleanAbilityActivationReceiver use = BooleanAbilityActivationReceiver.INSTANCE.reset();
			ability.checkCanUse(game, unit, this.player, order, auto, use);
			this.answers += use.isOk() ? 1 : 0;
			for (final CWidget target : targets) {
				final CWidgetAbilityTargetCheckReceiver aim = CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
				ability.checkCanTarget(game, unit, this.player, order, auto, target, aim);
				this.answers += aim.getTarget() != null ? 1 : 0;
				final PointAbilityTargetCheckReceiver at = PointAbilityTargetCheckReceiver.INSTANCE.reset();
				ability.checkCanTarget(game, unit, this.player, order, auto,
						new AbilityPointTarget(target.getX() + 40, target.getY()), at);
				this.answers += at.getTarget() != null ? 1 : 0;
			}
			final BooleanAbilityTargetCheckReceiver<Void> none = BooleanAbilityTargetCheckReceiver.<Void>getInstance()
					.reset();
			ability.checkCanTargetNoTarget(game, unit, this.player, order, auto, none);
			this.answers += none.isTargetable() ? 1 : 0;
		}
		ability.checkRequirementsMet(game, unit, BooleanAbilityActivationReceiver.INSTANCE.reset());
		this.answers += ability.isRequirementsMet(game, unit) ? 1 : 0;
		this.answers += ability.needsTargetFromCommandCard(order) ? 1 : 0;
		this.answers += ability.getCommandCardTarget(game, unit, order) != null ? 1 : 0;
	}

	/** The frame and the panels with this one unit selected, in the card and in one of its menus. */
	public void shown(final CSimulation game, final CUnit unit, final int menuOrder) {
		final long[] selected = { UiFrameWriter.unitKey(unit.getHandleId(), unit.getCreationSerial()) };
		this.panels.setSelection(selected, 1, unit.getHandleId());
		this.panels.setHoveredUnit(selected[0]);
		this.panels.setSubMenu(menuOrder, 0);
		this.panels.inputsChanged();
		this.world.onStepEnd(game);
		this.panels.setSubMenu(0, 0);
	}

	/** Which of some units take an order of the command card. */
	private void takers(final CSimulation game, final float x, final float y) {
		final List<CUnit> units = game.getUnits();
		if (units.isEmpty()) {
			return;
		}
		final List<CUnit> selected = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			selected.add(units.get(this.random.nextInt(units.size())));
		}
		final CUnit shown = selected.get(0);
		final CUnit clicked = units.get(this.random.nextInt(units.size()));
		for (final CAbility ability : shown.getAbilities()) {
			for (final int order : ORDERS) {
				this.answers += new OrderTakers(game, this.player, order, shown, ability, clicked,
						new AbilityPointTarget(x, y), false).choose(selected).size();
				this.answers += new OrderTakers(game, this.player, order, shown, ability, null, null, false)
						.choose(selected).size();
			}
		}
	}

	private void marked(final CSimulation game, final float x, final float y) {
		game.getWorldCollision().enumUnitsInRect(this.area.set(x - 800, y - 800, 1600, 1600), unit -> {
			this.answers++;
			return false;
		});
		game.getWorldCollision().enumDestructablesInRange(x, y, 800, tree -> {
			this.answers++;
			return false;
		});
	}

	private void types(final CSimulation game) {
		for (final CUnit unit : game.getUnits()) {
			this.answers += game.getUnitData().getUnitType(unit.getTypeId()).getMaxLife();
			this.answers += unit.getBuildQueueTimeRemaining(game) + unit.getConstructionDuration(game);
		}
		for (final String code : new String[] { "Ablo", "AHtb", "Ahar", "none" }) {
			this.answers += game.getAbilityData().getLevelCount(War3ID.fromString(code));
		}
	}

	private void watched(final CSimulation game) {
		this.answers += game.getRevivalWatch().hashCode() + game.getRevivalProbe().hashCode();
		this.answers += game.getPlayerCommandLog().hashCode();
	}

	/** Of the build cursor in the command panel. */
	private void preview(final CSimulation game, final float x, final float y) {
		final CUnitType type = game.getUnitData().getUnitType(this.building);
		final PathingGrid grid = game.getPathingGrid();
		game.getWorldCollision().enumBuildingsAtPoint(x, y, this.buildOn.reset(x, y));
		this.answers += CBuildingPlaceSearch.isTooNearToMine(game, type, x, y) ? 1 : 0;
		final CUnit worker = game.getUnits().isEmpty() ? null : game.getUnits().get(0);
		final CPlacementGhostUnits units = this.ghostUnits.reset(game, worker, this.player);
		for (int i = 0; i < 4; i++) {
			for (int j = 0; j < 4; j++) {
				this.answers += grid.getPathing((x + (i * 32)) - 64, (y + (j * 32)) - 64);
				this.area.set((x + (i * 32)) - 64, (y + (j * 32)) - 64, 32, 32);
				this.answers += units.getPathing(this.area, game.getWorldCollision());
			}
		}
	}

	private void pointer(final CSimulation game, final float x, final float y) {
		this.answers += game.getPathingGrid().getPathing(x, y);
	}

	/** Where a unit swims, and the frame the world and the panels are drawn from. */
	private void drawn(final CSimulation game) {
		for (final CUnit unit : game.getUnits()) {
			this.answers += game.getPathingGrid().getPathing(unit.getX(), unit.getY());
		}
		this.world.onStepEnd(game);
	}

	/** The panels show some units and the command card of the first. */
	private void select(final CSimulation game) {
		final List<CUnit> units = game.getUnits();
		if (units.isEmpty()) {
			return;
		}
		final long[] selected = new long[1 + this.random.nextInt(3)];
		for (int i = 0; i < selected.length; i++) {
			final CUnit unit = units.get(this.random.nextInt(units.size()));
			selected[i] = UiFrameWriter.unitKey(unit.getHandleId(), unit.getCreationSerial());
		}
		this.panels.setSelection(selected, selected.length, 0);
		this.panels.setHoveredUnit(selected[0]);
	}

	private void minimap(final CSimulation game, final float x, final float y) {
		final PathingGrid grid = game.getPathingGrid();
		final CPlayerFogOfWar fog = game.getPlayer(this.player).getFogOfWar();
		this.answers += fog.getFogState(game, grid.getFogOfWarIndexX(x), grid.getFogOfWarIndexY(y)).ordinal();
		for (int i = 0; i < game.getGameData().getMaxPlayers(); i++) {
			this.answers += game.getPlayer(i).getFogOfWar().getFogOfWarBuffer().get(0);
		}
		for (final CUnit unit : game.getUnits()) {
			this.answers += unit.isVisible(game, this.player) ? 1 : 0;
		}
	}
}
