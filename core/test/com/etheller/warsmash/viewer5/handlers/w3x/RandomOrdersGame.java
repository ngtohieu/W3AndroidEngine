package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PlayedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * A made-up map with a unit for every ability the engine knows, and the orders of players that send anything: any
 * order to any unit with any ability at any target.
 */
final class RandomOrdersGame {
	static final int PLAYERS = 3;
	private static final int ABILITIES_PER_UNIT = 4;
	private static final float MAP = 4096;
	private static final int[] ORDERS = orders();

	private static String moreUnits;
	private static String moreAbilities;
	private static final List<War3ID> CASTERS = new ArrayList<>();
	/** The unit types by the code of an ability they have. */
	private static final Map<String, War3ID> CASTER_OF = new HashMap<>();
	private static final Map<String, War3ID> ALIAS_OF = new HashMap<>();

	final CSimulation game;
	private final Random random;
	private final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
	/** Who gives the order {@link #next} made. */
	int player;

	RandomOrdersGame(final long seed) throws IOException {
		makeTypes();
		this.random = new Random(seed);
		this.game = new PlayedGame(moreUnits, moreAbilities).game();
		for (int i = 0; i < PLAYERS; i++) {
			this.game.getPlayer(i).setGold(1000000);
			this.game.getPlayer(i).setLumber(1000000);
		}
		for (int i = 0; i < PLAYERS; i++) {
			for (final String own : new String[] { "x001", "x002", "x003", "x004", "x006", "Xh01", "x0b1", "x0b2" }) {
				create(War3ID.fromString(own), i);
			}
		}
		for (int i = 0; i < CASTERS.size(); i++) {
			create(CASTERS.get(i), i % PLAYERS);
		}
		for (int i = 0; i < 20; i++) {
			this.game.createItem(War3ID.fromString((i % 2) == 0 ? "xi01" : "xi02"), place(), place());
		}
		for (int i = 0; i < 5; i++) {
			this.game.update();
		}
	}

	private float place() {
		return 200 + this.random.nextInt((int) MAP - 400);
	}

	/** The first unit that has an ability of the code. */
	CUnit casterOf(final String code) {
		for (final CUnit unit : this.game.getUnits()) {
			if (unit.getTypeId().equals(CASTER_OF.get(code))) {
				return unit;
			}
		}
		throw new IllegalArgumentException(code);
	}

	CAbility abilityOf(final CUnit unit, final String code) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ALIAS_OF.get(code).equals(ability.getAlias())) {
				return ability;
			}
		}
		throw new IllegalArgumentException(code);
	}

	private void create(final War3ID type, final int player) {
		create(type, player, place(), place());
	}

	private void create(final War3ID type, final int player, final float x, final float y) {
		final CUnit unit = this.game.createUnit(type, player, x, y, 0);
		if (unit.getHeroData() != null) {
			unit.getHeroData().addXp(this.game, unit, 5000, false);
			for (final War3ID skill : new ArrayList<>(unit.getHeroData().getSkillsAvailable())) {
				unit.getHeroData().selectHeroSkill(this.game, unit, skill);
			}
			if (unit.getInventoryData() != null) {
				for (final String item : new String[] { "xi01", "xi02" }) {
					unit.getInventoryData().giveItem(this.game, unit,
							this.game.createItem(War3ID.fromString(item), unit.getX(), unit.getY()), false);
				}
			}
		}
	}

	/** Some more units, so that the map does not run empty; the same in the game that is to stay equal. */
	void refill(final RandomOrdersGame equal) {
		// a new unit joins the list at the next step
		for (int i = this.game.getUnits().size(); i < 150; i++) {
			final War3ID type = CASTERS.get(this.random.nextInt(CASTERS.size()));
			final int owner = this.random.nextInt(PLAYERS);
			final float x = place();
			final float y = place();
			create(type, owner, x, y);
			if (equal != null) {
				equal.create(type, owner, x, y);
			}
		}
	}

	private static int[] orders() {
		final TreeSet<Integer> ids = new TreeSet<>();
		for (final Field field : OrderIds.class.getDeclaredFields()) {
			if (Modifier.isStatic(field.getModifiers()) && (field.getType() == int.class)) {
				try {
					field.setAccessible(true);
					ids.add(field.getInt(null));
				}
				catch (final IllegalAccessException e) {
					throw new IllegalStateException(e);
				}
			}
		}
		return ids.stream().mapToInt(Integer::intValue).toArray();
	}

	private static synchronized void makeTypes() {
		if (moreUnits != null) {
			return;
		}
		final Files before = Gdx.files;
		Gdx.files = (Files) Proxy.newProxyInstance(RandomOrdersGame.class.getClassLoader(),
				new Class<?>[] { Files.class },
				(proxy, method, args) -> new FileHandle(new File("assets", (String) args[0])));
		final CAbilityData known;
		try {
			known = new CAbilityData(new WarcraftData(null), 25, null);
		}
		finally {
			Gdx.files = before;
		}
		@SuppressWarnings("unchecked")
		final Map<War3ID, Object> codes = (Map<War3ID, Object>) TestObjects.get(known, "codeToAbilityTypeDefinition");
		final TreeSet<String> names = new TreeSet<>();
		for (final War3ID code : codes.keySet()) {
			names.add(code.asStringValue());
		}
		// what lies on a gold mine is only ever made with the mine under it
		names.remove("Agl2");
		// makes a destructable, and this map has no types of them
		names.remove("ANvc");
		final StringBuilder abilities = new StringBuilder();
		final StringBuilder units = new StringBuilder(
				"[ushd]\nName=Test Shade\nHP=100\nspd=270\nmovetp=foot\ncollision=16\ngoldcost=50\nabilList=\n");
		StringBuilder list = new StringBuilder();
		int number = 0;
		int count = 0;
		for (final String code : names) {
			final String alias = "z" + (char) ('A' + (count / 676)) + (char) ('a' + ((count / 26) % 26))
					+ (char) ('a' + (count % 26));
			abilities.append(String.join("\n", "[" + alias + "]", "code=" + code, "levels=1", "Rng1=600", "Dur1=6",
					"HeroDur1=4", "Cost1=1", "Cool1=1", "Area1=300", "DataA1=" + data(code, 'A', "y" + String.format("%03d", number)),
					"DataB1=" + data(code, 'B', "x004"), "DataC1=" + data(code, 'C', "x001"),
					"DataD1=" + data(code, 'D', "x004"),
					"DataE1=" + data(code, 'E', "x001"),
					"DataF1=" + data(code, 'F', "x001"), "DataG1=" + data(code, 'G', "x001"), "DataH1=1", "DataI1=1", "UnitID1=x001", "BuffID1=BHds",
					"EfctID1=XHbz", "Missilespeed=900", "targs1=ground,air,structure,friend,enemy,self,neutral,item,tree",
					""));
			CASTER_OF.put(code, War3ID.fromString("y" + String.format("%03d", number)));
			ALIAS_OF.put(code, War3ID.fromString(alias));
			list.append(list.length() == 0 ? "" : ",").append(alias);
			count++;
			if (((count % ABILITIES_PER_UNIT) == 0) || (count == names.size())) {
				final String unit = "y" + String.format("%03d", number);
				final boolean building = (number % 5) == 4;
				units.append(String.join("\n", "[" + unit + "]", "Name=Test " + unit, "movetp=" + (building ? "" : "foot"),
						"spd=" + (building ? 0 : 270), "turnRate=0.6", "propWin=60", "collision=16", "weapsOn=1",
						"atkType1=normal", "weapTp1=missile", "Missilespeed=900", "MissileHoming=1", "cool1=1.4", "dmgpt1=0.4", "backSw1=0.4", "dmgplus1=5",
						"dice1=1", "sides1=3", "rangeN1=90", "targs1=ground,structure,item", "acquire=300",
						"targType=ground", "defType=large", "race=human", "sight=1400", "nsight=800", "deathType=3",
						"death=2", "HP=2000", "regenHP=5", "regenType=always", "def=2", "level=2", "goldcost=100",
						"bldtm=5", "fused=1", "castpt=0.1", "castbsw=0.1", "prio=5", "manaN=4000", "mana0=4000",
						"regenMana=20", "isbldg=" + (building ? 1 : 0), "Trains=x001", "Builds=x0b2", "Upgrade=x0b1",
						"Researches=Rx01", "Sellunits=x001", "Sellitems=xi01", "Makeitems=xi02", "abilList=" + list, ""));
				CASTERS.add(War3ID.fromString(unit));
				number++;
				list = new StringBuilder();
			}
		}
		moreUnits = units.toString();
		moreAbilities = abilities.toString();
	}

	/** The abilities whose numbers are types: the raise dead ones, the forms, the riders and so on. */
	private static final String TYPES_IN_DATA = "ANdp:A Aply:BCDE AOhx:BCDE Asod:B Assp:B Aspd:B Arai:CD AIrd:CD AUcb:CD Avng:CD Abrf:A Arav:A "
			+ "Abur:A Astn:A Aetf:A Aave:A ANcr:A AEme:A ANrg:A ANsu:A Acpf:A Aphx:A Amil:AB Acoa:A Acoh:A Acoi:A Adec:AB ANsy:B ANfy:B ANef:A AIfs:CD";

	private static String data(final String code, final char field, final String type) {
		if ("ANrc".equals(code)) {
			return "AHds";
		}
		for (final String entry : TYPES_IN_DATA.split(" ")) {
			if (entry.startsWith(code + ":") && (entry.indexOf(field, 5) > 0)) {
				return type;
			}
		}
		return "2";
	}

	private <T> T pick(final List<T> list) {
		return list.isEmpty() ? null : list.get(this.random.nextInt(list.size()));
	}

	private int target() {
		switch (this.random.nextInt(12)) {
		case 0:
			return this.random.nextInt();
		case 1:
			return 0;
		case 2: {
			final CWidget item = pick(this.game.getItems());
			return item == null ? -1 : item.getHandleId();
		}
		default:
			return pick(this.game.getUnits()).getHandleId();
		}
	}

	private float coordinate() {
		switch (this.random.nextInt(20)) {
		case 0:
			return -5000;
		case 1:
			return 1e30f;
		case 2:
			return -Float.MAX_VALUE;
		case 3:
			return 0;
		case 4:
			return MAP;
		default:
			return this.random.nextFloat() * MAP;
		}
	}

	private int order(final CUnit unit, final CAbility ability, final int way) {
		final int any = this.random.nextInt(20);
		if (any == 0) {
			return this.random.nextInt();
		}
		if ((any < 5) || (ability == null)) {
			return ORDERS[this.random.nextInt(ORDERS.length)];
		}
		if (any < 7) {
			final String[] types = { "x001", "x0b1", "x0b2", "Rx01", "xi01", "xi02", "x004", "AHds", "AHwe" };
			return War3ID.fromString(types[this.random.nextInt(types.length)]).getValue();
		}
		// one the ability answers to, when it has one of this way
		final int start = this.random.nextInt(ORDERS.length);
		final AbilityPointTarget point = new AbilityPointTarget(unit.getX() + 50, unit.getY());
		for (int i = 0; i < ORDERS.length; i++) {
			final int order = ORDERS[(start + i) % ORDERS.length];
			final BooleanAbilityActivationReceiver use = new BooleanAbilityActivationReceiver();
			ability.checkCanUse(this.game, unit, unit.getPlayerIndex(), order, false, use);
			if (!use.isOk()) {
				continue;
			}
			final boolean takes;
			if (way == 0) {
				final BooleanAbilityTargetCheckReceiver<Void> check = new BooleanAbilityTargetCheckReceiver<>();
				ability.checkCanTargetNoTarget(this.game, unit, unit.getPlayerIndex(), order, false, check);
				takes = check.isTargetable();
			}
			else if (way == 1) {
				final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> check = new BooleanAbilityTargetCheckReceiver<>();
				ability.checkCanTarget(this.game, unit, unit.getPlayerIndex(), order, false, point, check);
				takes = check.isTargetable();
			}
			else {
				final BooleanAbilityTargetCheckReceiver<CWidget> check = new BooleanAbilityTargetCheckReceiver<>();
				ability.checkCanTarget(this.game, unit, unit.getPlayerIndex(), order, false,
						(CWidget) pick(this.game.getUnits()), check);
				takes = check.isTargetable();
			}
			if (takes) {
				return order;
			}
		}
		return ORDERS[start];
	}

	/** The next order of anyone, as bytes; {@link #player} is who gives it. */
	byte[] next() {
		final CUnit unit = pick(this.game.getUnits());
		this.player = this.random.nextInt(10) == 0 ? this.random.nextInt(PLAYERS) : unit.getPlayerIndex() % PLAYERS;
		CAbility ability = pick(unit.getAbilities());
		final int kind = this.random.nextInt(26);
		final int way = kind < 6 ? 0 : kind < 12 ? 1 : 2;
		int order = order(unit, ability, way);
		if (this.random.nextInt(15) == 0) {
			// a random order seldom meets a unit that is on patrol
			ability = unit.getFirstAbilityOfType(CAbilityMove.class);
			order = OrderIds.patrol;
		}
		if (this.random.nextInt(20) == 0) {
			ability = pick(pick(this.game.getUnits()).getAbilities());
		}
		final int handle = this.random.nextInt(30) == 0 ? this.random.nextInt() : unit.getHandleId();
		final int abilityHandle = (ability == null) || (this.random.nextInt(30) == 0) ? this.random.nextInt(3) * 7777
				: ability.getHandleId();
		final boolean queue = this.random.nextInt(4) == 0;
		final CPlayerCommandCodec.Encoder e = this.encoder;
		if (kind < 6) {
			e.issueImmediateOrder(handle, abilityHandle, order, queue);
		}
		else if (kind < 11) {
			e.issuePointOrder(handle, abilityHandle, order, coordinate(), coordinate(), queue);
		}
		else if (kind < 18) {
			e.issueTargetOrder(handle, abilityHandle, order, target(), queue);
		}
		else {
			switch (kind) {
			case 18:
				e.issueGroupPointOrder(new int[] { handle, target(), handle }, new int[] { abilityHandle, target(), 0 },
						order, new float[] { coordinate(), coordinate(), coordinate() },
						new float[] { coordinate(), coordinate(), coordinate() }, queue);
				break;
			case 19:
				e.issueDropItemAtPointOrder(handle, abilityHandle, order, target(), coordinate(), coordinate(), queue);
				break;
			case 20:
				e.issueDropItemAtTargetOrder(handle, abilityHandle, order, target(), target(), queue);
				break;
			case 21:
				e.unitCancelTrainingItem(handle, this.random.nextInt(12) - 3);
				break;
			case 22:
				e.selectUnits(new int[] { target() }, new int[] { target(), target(), target() });
				break;
			case 23:
				switch (this.random.nextInt(9)) {
				case 0:
					e.setAlliance(this.random.nextInt(40) - 10, this.random.nextInt(14) - 2, this.random.nextBoolean());
					break;
				case 1:
					e.transferResources(this.random.nextInt(40) - 10, this.random.nextInt() >>> 1, this.random.nextInt(9));
					break;
				case 2:
					e.trackableEvent(target(), true);
					break;
				case 3:
					e.mouseEvent(this.random.nextInt(400), coordinate(), coordinate(), this.random.nextInt(9) - 2);
					break;
				case 4:
					e.keyEvent(this.random.nextInt(), this.random.nextInt(), true);
					break;
				case 5:
					e.frameEvent(this.random.nextInt(99), this.random.nextInt(30), 1f, "x");
					break;
				case 6:
					e.issueGuiPlayerEvent(this.random.nextInt(600));
					break;
				case 7:
					e.fireGameEvent(this.random.nextInt(600));
					break;
				default:
					e.minimapSignal(coordinate(), coordinate());
					break;
				}
				break;
			case 24:
				e.syncData("p", "data");
				break;
			default:
				e.chatMessage(this.random.nextInt(4), this.random.nextInt(40) - 10, "hello");
				break;
			}
		}
		return e.take();
	}
}
