package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A small map where one unit each has every ability the engine knows, with made up numbers. */
public final class EveryAbilityWorld {
	/** Whose numbers are the id of a unit type. */
	private static final Set<String> UNIT_IN_DATA = Set.of("ANrc", "ANsy", "Acoa", "Acoh", "Acoi", "Adec", "Amil",
			"AEme", "ANcr", "ANrg", "Aave", "Abrf", "Abur", "Acpf", "Aetf", "Arav", "Astn");

	private static final Set<String> NEEDS_HOLD = Set.of("Adri", "Astd", "Aloa", "Adro", "Abtl");
	/** Whose price one of the engine's own abilities asks for. */
	private static final String SHADE = "ushd";

	public final StepBenchWorld world;
	public final CSimulation game;
	/** The unit with each ability. */
	public final List<CUnit> casters = new ArrayList<>();
	public final List<CAbility> abilities = new ArrayList<>();
	public final List<CWidget> targets = new ArrayList<>();

	public EveryAbilityWorld() throws IOException {
		final TreeSet<String> codes = new TreeSet<>();
		final Map<?, ?> known = (Map<?, ?>) TestObjects.get(new StepBenchWorld().game.getAbilityData(),
				"codeToAbilityTypeDefinition");
		for (final Object code : known.keySet()) {
			codes.add(code.toString());
		}
		this.world = new StepBenchWorld(SHADE, rows(codes));
		this.game = this.world.game;
		for (int i = 0; i < 4; i++) {
			this.game.getPlayer(i).setGold(100000);
			this.game.getPlayer(i).setLumber(100000);
		}
		int place = 0;
		for (final String code : codes) {
			final float x = 1000 + ((place % 16) * 500);
			final float y = 1000 + ((place / 16) * 500);
			place++;
			final CUnit caster = this.world.unit(StepBenchWorld.HERO, 0, x, y);
			if (NEEDS_HOLD.contains(code)) {
				// they load and empty the hold their unit has
				caster.add(this.game, ability("Acar"));
			}
			final CAbility ability = ability(code);
			if (ability instanceof CAbilityOverlayedMine) {
				final CUnit mine = this.world.unit(StepBenchWorld.MINE, 3, x, y);
				((CAbilityOverlayedMine) ability).setParentMine(mine,
						(CAbilityGoldMinable) mine.getAbilityByRawcode(War3ID.fromString("Agld")));
			}
			caster.add(this.game, ability);
			this.casters.add(caster);
			this.abilities.add(ability);
		}
		this.targets.add(this.world.unit(StepBenchWorld.ARCHER, 0, 700, 700));
		this.targets.add(this.world.unit(StepBenchWorld.RUNNER, 1, 800, 700));
		this.targets.add(this.world.unit(StepBenchWorld.HERO, 1, 900, 700));
		this.targets.add(this.world.unit(StepBenchWorld.HALL, 0, 700, 300));
		this.targets.add(this.world.unit(StepBenchWorld.MINE, 3, 1200, 300));
		this.targets.add(this.world.tree(1600, 300));
	}

	private CAbility ability(final String code) {
		return this.game.getAbilityData().createAbility(War3ID.fromString(code),
				this.game.getHandleIdAllocator().createId());
	}

	/** Every order id the engine names, and those that make a building and a unit. */
	public static List<Integer> orders() throws IllegalAccessException {
		final List<Integer> orders = new ArrayList<>();
		for (final Field field : OrderIds.class.getFields()) {
			if (field.getType() == int.class) {
				orders.add(field.getInt(null));
			}
		}
		orders.add(StepBenchWorld.HALL.getValue());
		orders.add(StepBenchWorld.SOLDIER.getValue());
		return orders;
	}

	private static String rows(final Collection<String> codes) {
		final StringBuilder rows = new StringBuilder();
		for (final String code : codes) {
			if (StepBenchWorld.hasAbility(code)) {
				continue;
			}
			rows.append('[').append(code).append("]\ncode=").append(code).append(
					"\nlevels=1\nRng1=600\nArea1=300\nDur1=5\nHeroDur1=5\nCost1=1\nCool1=0\ntargs1=\nBuffID1=Bblo\nEfctID1=Bblo\nUnitID1=x001\nMissilespeed=600\n");
			final String number = UNIT_IN_DATA.contains(code) ? "x001" : "1";
			for (char field = 'A'; field <= 'I'; field++) {
				rows.append("Data").append(field).append("1=").append(number).append('\n');
			}
		}
		return rows.toString();
	}
}
