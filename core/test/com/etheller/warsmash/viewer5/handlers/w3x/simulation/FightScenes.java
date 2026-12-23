package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Big fights that each lean on one part of the simulation step, for timing it: "melee" 600 units on each other,
 * "siege" 300 towers against 300 units, "auras" 12 heroes with five auras each among 400 units, "missiles" some 500
 * slow ones in the air, "buffs" 200 fighting units that hold six timed buffs each.
 */
final class FightScenes extends StepBenchWorld {
	static final Set<String> KINDS = Set.of("melee", "siege", "auras", "missiles", "buffs");

	private static final String[] AURAS = { "AHad", "AHab", "AOae", "AUau", "AEar" };
	/** The codes; each has a row of its own in this map, with an X. */
	private static final String[] BUFFS = { "Ablo", "Ainf", "Aslo", "Afae", "Acri", "Auhf" };
	private static final int[] CASTS = { OrderIds.bloodlust, OrderIds.innerfire, OrderIds.slow, OrderIds.faeriefire,
			OrderIds.cripple, OrderIds.unholyfrenzy };
	/** Steps until a buff is given again; it lasts a little longer. */
	private static final int BUFF_STEPS = 1200;

	private static final class Place {
		private War3ID type;
		private int player;
		private float x;
		private float y;
		private boolean auras;
		private CUnit unit;
	}

	private final List<Place> places = new ArrayList<>();
	private final List<CUnit> casters = new ArrayList<>();

	FightScenes(final String kind) throws IOException {
		super("", rows());
		switch (kind) {
		case "melee":
			lines(600, 50, 150, 100, SOLDIER, ARCHER);
			break;
		case "siege":
			for (int i = 0; i < 300; i++) {
				put(TOWER, 0, 2000 + ((i / 30) * 320), 1200 + ((i % 30) * 320));
			}
			for (int i = 0; i < 300; i++) {
				put((i % 3) == 0 ? ARCHER : SOLDIER, 1, 5300 + ((i / 50) * 80), 1500 + ((i % 50) * 180));
			}
			break;
		case "auras":
			lines(400, 40, 150, 100, SOLDIER, ARCHER);
			for (int i = 0; i < 12; i++) {
				put(HERO, i & 1, (SIZE / 2) + ((i & 1) == 0 ? -300 : 300), 1500 + ((i / 2) * 1000)).auras = true;
			}
			break;
		case "missiles":
			lines(200, 50, 120, 350, GUNNER, GUNNER);
			break;
		case "buffs":
			lines(200, 40, 150, 100, GUARD, GUARD);
			for (int i = 0; i < 40; i++) {
				final CUnit caster = unit(RUNNER, i & 1, 300 + ((i % 10) * 100), 300 + ((i / 10) * 100));
				for (final String buff : BUFFS) {
					add(caster, own(buff));
				}
				this.casters.add(caster);
			}
			break;
		default:
			throw new IllegalArgumentException(kind);
		}
		for (final Place place : this.places) {
			fill(place);
		}
		this.game.update();
	}

	private void lines(final int units, final int across, final float apart, final float gap,
			final War3ID first, final War3ID third) {
		for (int i = 0; i < units; i++) {
			final int number = i / 2;
			final float back = gap + ((number / across) * 80);
			put((number % 3) == 0 ? third : first, i & 1, (SIZE / 2) + ((i & 1) == 0 ? -back : back),
					1500 + ((number % across) * apart));
		}
	}

	private Place put(final War3ID type, final int player, final float x, final float y) {
		final Place place = new Place();
		place.type = type;
		place.player = player;
		place.x = x;
		place.y = y;
		this.places.add(place);
		return place;
	}

	private void fill(final Place place) {
		place.unit = unit(place.type, place.player, place.x, place.y);
		if (place.auras) {
			for (final String aura : AURAS) {
				add(place.unit, aura);
			}
		}
	}

	private void add(final CUnit unit, final String code) {
		final CAbility ability = this.game.getAbilityData().createAbility(War3ID.fromString(code),
				this.game.getHandleIdAllocator().createId());
		unit.add(this.game, ability);
	}

	/** How many buffs the living hold. */
	int buffs() {
		int buffs = 0;
		for (final Place place : this.places) {
			if (!place.unit.isDead()) {
				for (final CAbility ability : place.unit.getAbilities()) {
					if (ability.getAbilityCategory() == CAbilityCategory.BUFF) {
						buffs++;
					}
				}
			}
		}
		return buffs;
	}

	@Override
	public String describe() {
		return super.describe() + " all buffs " + buffs();
	}

	@Override
	void replaceLosses() {
		for (final Place place : this.places) {
			if (place.unit.isDead()) {
				fill(place);
			}
		}
	}

	/** Also puts new units in the place of the fallen: these fights go on. */
	@Override
	public void order() {
		replaceLosses();
		if (this.casters.isEmpty()) {
			return;
		}
		final int cast = this.game.getGameTurnTick() % BUFF_STEPS;
		if (cast < (this.places.size() * BUFFS.length)) {
			final CUnit target = this.places.get(cast / BUFFS.length).unit;
			final CUnit caster = this.casters.get(cast % this.casters.size());
			final int buff = cast % BUFFS.length;
			if (!target.isDead()) {
				caster.order(this.game,
						new COrderTargetWidget(caster.getPlayerIndex(),
								caster.getAbilityByRawcode(War3ID.fromString(own(BUFFS[buff]))).getHandleId(), CASTS[buff],
								target.getHandleId(), false),
						false);
			}
		}
	}

	private static String own(final String code) {
		return "X" + code.substring(1);
	}

	private static String rows() {
		final StringBuilder rows = new StringBuilder();
		for (final String aura : AURAS) {
			if (!hasAbility(aura)) {
				rows.append('[').append(aura).append("]\ncode=").append(aura).append(
						"\nlevels=1\nArea1=900\ntargs1=ground,friend,self\nDataA1=0.1\nDataB1=0.1\nBuffID1=B")
						.append(aura.substring(1)).append('\n');
			}
		}
		for (final String buff : BUFFS) {
			rows.append('[').append(own(buff)).append("]\ncode=").append(buff).append(
					"\nlevels=1\nRng1=20000\nDur1=62\nHeroDur1=62\ntargs1=ground\nDataA1=0.1\nDataB1=0.1\nDataC1=0.1\nBuffID1=B")
					.append(buff.substring(1)).append('\n');
		}
		return rows.toString();
	}
}
