package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHarmfulAreas;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;

/**
 * A simulation with nothing but units, in which channels run in the order a step has: the casters, the buffs of the
 * units, the timers. Step 0 is the effect of the first spell; the units only note when they are hit and how hard.
 */
public final class AreaSpellGame {
	public final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final List<Target> units = new ArrayList<>();
	private final List<Channel> channels = new ArrayList<>();
	/** What else runs in every step where the casters have their turn. */
	public final List<Runnable> turns = new ArrayList<>();
	private final Random random = new Random(7);

	public final class Target extends CUnit {
		/** Seconds since step 0. */
		public final List<Float> hitTimes = new ArrayList<>();
		public final List<Float> hits = new ArrayList<>();
		public boolean building;
		public boolean frozen;

		private Target(final int handleId, final float x, final CUnitType type) {
			super(handleId, 0, x, 0, 100f, War3ID.fromString("hfoo"), 0f, 100f, 100, 0f, 100, 270, 522, 0, type);
		}

		@Override
		public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
				final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
				final float damage) {
			final double exact = simulation.getTimerFiringExactTime();
			this.hitTimes.add((float) (Double.isNaN(exact)
					? simulation.getGameTurnTick() * (double) WarsmashConstants.SIMULATION_STEP_TIME
					: exact));
			this.hits.add(damage);
			return damage;
		}

		@Override
		public boolean isBuilding() {
			return this.building;
		}

		@Override
		public boolean canBeAreaTargetedBy(final CSimulation simulation, final CUnit source,
				final CAreaTargetVisibility visibility, final Set<CTargetType> targetsAllowed,
				final AbilityTargetCheckReceiver<CWidget> receiver) {
			return source != this;
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source, final boolean targeted,
				final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
			return source != this;
		}

		@Override
		public boolean isPaused() {
			return this.frozen;
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
			return source != this;
		}
	}

	public final class Channel {
		private final CAbilitySpellBase spell;
		private final CUnit caster;
		private final AbilityTarget target;
		private boolean running;

		private Channel(final CAbilitySpellBase spell, final CUnit caster) {
			this.spell = spell;
			this.caster = caster;
			this.target = new AbilityPointTarget(0, 0);
			this.running = spell.doEffect(AreaSpellGame.this.game, caster, this.target);
		}

		private void update() {
			if (this.running && !this.spell.doChannelTick(AreaSpellGame.this.game, this.caster, this.target)) {
				end(false);
			}
		}

		public void end(final boolean interrupted) {
			this.running = false;
			this.spell.doChannelEnd(AreaSpellGame.this.game, this.caster, this.target, interrupted);
		}

		public boolean isRunning() {
			return this.running;
		}
	}

	public AreaSpellGame() {
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "seededRandom", this.random);
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "gameplayConstants", new CGameplayConstants(table("[Misc]\n")));
		TestObjects.set(this.game, "simulationRenderController", new NoRenderController(null));
		TestObjects.set(this.game, "worldCollision",
				new CWorldCollision(new Rectangle(-4096, -4096, 8192, 8192), 128));
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
	}

	public Target unit(final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		final Target unit = new Target(1000 + this.units.size(), x, type);
		this.units.add(unit);
		this.game.getWorldCollision().addUnit(unit);
		return unit;
	}

	/** Moves a unit without a map: in or out of the area. */
	public void place(final Target unit, final float x) {
		this.game.getWorldCollision().removeUnit(unit);
		TestObjects.set(unit, "x", x);
		this.game.getWorldCollision().addUnit(unit);
	}

	public static DataTable table(final String text) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException exc) {
			throw new IllegalStateException(exc);
		}
		return table;
	}

	/** Fills the spell from "field=value" lines and lets the caster channel it from now on. */
	public Channel cast(final CAbilitySpellBase spell, final CUnit caster, final String fields) {
		final GameObject data = table("[Aaaa]\ntargs1=ground\nAnimnames=spell\n" + fields).get("Aaaa");
		spell.populate(data, 1);
		final Channel channel = new Channel(spell, caster);
		this.channels.add(channel);
		return channel;
	}

	public void run(final float seconds) {
		final int steps = Math.round(seconds / WarsmashConstants.SIMULATION_STEP_TIME);
		for (int i = 0; i < steps; i++) {
			for (final Channel channel : new ArrayList<>(this.channels)) {
				channel.update();
			}
			for (final Runnable turn : new ArrayList<>(this.turns)) {
				turn.run();
			}
			for (final Target unit : this.units) {
				if (!unit.frozen) {
					for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
						ability.onTick(this.game, unit);
					}
				}
			}
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			TestObjects.call(this.game, "fireDueTimers", new Class<?>[0]);
		}
	}
}
