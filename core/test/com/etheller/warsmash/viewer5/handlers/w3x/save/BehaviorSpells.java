package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Made-up data for every ability of the behavior files, one unit type to cast each, and the types it can be cast on.
 */
class BehaviorSpells extends ContinuedGame.Story {
	static final String PLAIN = "x001";
	static final String FORM = "x004";
	static final String SHEEP = "x0s1";
	static final String BUILDING = "x0b1";
	static final String MACHINE = "x0k1";
	static final String IMMUNE = "x0i1";
	static final String INVULNERABLE = "x0v1";
	static final String HERO = "Xh01";
	static final String TRANSPORT = "x0z1";
	static final String HEXER = "x0h1";
	static final String OTHER_TYPE = "x0y1";

	/** The abilities of this game. */
	private final List<String> ids;

	/** How long the buffs last. */
	private int seconds = 2;

	/** One of each dispel of the engine and Spell Steal. */
	static final String[] DISPELS = { "Adis", "Aprg", "Aadm", "Advm", "AIdc", "Asps" };

	private boolean dispels;

	static String dispeller(final int dispel) {
		return "w00" + dispel;
	}

	/** The orders to give before the next step. */
	final List<Runnable> orders = new ArrayList<>();

	@Override
	void before(final int step, final ContinuedGame game) {
		final List<Runnable> given = new ArrayList<>(this.orders);
		this.orders.clear();
		given.forEach(Runnable::run);
	}

	BehaviorSpells(final String... ids) {
		this.ids = new ArrayList<>(new LinkedHashSet<>(Arrays.asList(ids)));
		this.ids.removeIf(id -> !KINDS.containsKey(id));
	}

	BehaviorSpells lasting(final int seconds) {
		this.seconds = seconds;
		return this;
	}

	/** With units that cast every dispel at once. */
	BehaviorSpells withDispels() {
		this.dispels = true;
		for (final String id : Arrays.asList(DISPELS).subList(0, 5)) {
			if (!this.ids.contains(id)) {
				this.ids.add(id);
			}
		}
		return this;
	}

	private static final List<String> FINDS_ITS_PARTNER = Arrays.asList("Amic", "Amil", "Acoi");
	private static final List<String> HEALS_A_UNIT = Arrays.asList("AIrg", "Arej");

	private static final Map<String, JsonObject> DESCRIBED = read();

	/** Every ability of the files with the kind it is, its own or its parent's. */
	static final Map<String, String> KINDS = kinds();
	private static final List<String> IDS = new ArrayList<>(KINDS.keySet());

	private static final Map<String, String> DATA = new HashMap<>();
	static {
		final String[] data = { "Afak 5,30,0.5,1,7", "ANba 10,1,3", "AHca 5,0.3,0.3,0", "ANia 5,20,60,20,90,0.2",
				"AEpa 5,3,0.2,0.2,0", "AOcl 30,4,0.25", "AOhw 30,3,0.25", "ANbs 0,1,3", "ANdo 10,1,3",
				"ANpa 5,0.2,0.2,7,1", "Aprg 5,5,1,1,30,0", "AIlp 5,5,1,1,30,0", "Aadm 1,30", "AIdc 1,30,3",
				"Aply 0,x0s1,x0s1,x0s1,x0s1", "AOhx 0,x0s1,x0s1,x0s1,x0s1", "Auhf 0.5,0", "AUfu 5,3", "AUfa 5,3",
				"Ablo 0.4,0.25,0.3", "Acri 0.4,0.4,0.4", "ANso 5,1,0.3,0.3,0.3", "AHbn 0.5,1.6", "Aslo 0.5,0.25,0",
				"Amls 10", "Ahea 25", "Anhe 25", "Ainf 0.1,5,500,5", "Aivs 1", "AEsh 30,10,0.5,3,0.5", "Afae 4,0",
				"AUsl 1", "Acrs 0.33", "Adis 1,30", "Adch 1,30", "AIdi 1,30", "Adtn 0,30", "Advm 10,10,10,10,30,1",
				"AOwd 1", "Asta 1,0.5,200,30", "ANin 20,1,0.5", "AUin 20,1,0.5", "ANdp x001,1,1", "ANrc ANin,2",
				"AOeq 1,30,0.5,100", "ANvc 3,2,1,0.5,30,0.5", "AOsh 30,1000,600,100", "AHfs 10,0.3,5,0.5,0,500",
				"ANsi 15,0.5,-0.3,-0.3", "AUcs 30,1000,600,100", "AUim 30,600,0.5,1", "Arai 1,1,x001,x001",
				"AIrd 1,1,x001,x001", "AUcb 2,1,x001,x001,3,0", "Avng 1,1,x001,x001,3,0", "Acan 0.5,300",
				"AOsf 0,1", "AIsh 0,1", "AHtc 30,0,0.5,0.5,0", "ACtc 30,0,0.5,0.5,0", "AOws 30,0,0.5,0.5,0",
				"Absk 0.3,0.3,0.2", "AHav 5,100,10,0.2", "Afzy 0.4,0.3,0.2", "AHds 1", "ANht 0.3,3,0,0",
				"Aroa 0.25,3,0,0", "ANbr 0.25,3,0,0", "AOwk 0.3,0.2,30,1", "Adef 0.5,0,0.3,0.1,0,0.3,0.5,0",
				"Amdf 0.5,0,0.3,0.1,0,0.3,0.5,0", "AIdd 0.5,0,0.3,0.1,0,0.3,0.5,0", "Arpl 10,0,0,0,3",
				"Arpm 0,10,0,0,3", "Arpb 10,10,0,0,3", "AIct 6,0", "AItb 3", "AIrg 30,30,0,0,1", "Arej 30,30,0",
				"AIre 30,5", "ANms 2,1", "Amil self,form", "Acoa pair", "Acoh pair", "Acoi pair,1",
				"AHbh 100,0,10,0.5,0,0", "AOcr 100,2,0,0,1,0", "ANdb 100,2,0,0,1,0", "ANic 5,20,60,20,90,0.2",
				"Aliq 5,0.5,0.5,0", "Afbk 5,5,1,1,30", "Aven 3,0.3,0.3,0", "Apoi 3,0.3,0.3,0", "Aspo 3,0.3,0.3,0",
				"Apo2 3,0.3,0.3,0", "Aflk 60,120,1,0.5,0.25", "Afsh 60,120,1,0.5,0.25", "Aroc 10,60,3",
				"Abof 10,1,60,120,5,0.5", "Alit 0.2,0.5", "Awar 100,20,60,120", "ANca 0.5", "AIva 0.5", "AIDB 5",
				"AIcb 5,5", "AIfb 5", "AIsb 5,100,100,100", "Asod 1,x001", "Assp 1,x001", "Aspd 1,x001",
				"AUts 0.15,5,1", "AEev 0.3", "AOre 0.5", "ACrn 0.5", "AIrc 1,100,-1", "AIsr 5,0.3", "Apiv 1",
				"Agho 1,1,1", "Aeth 1,1", "Aamk 1,1,1,1" };
		for (final String line : data) {
			DATA.put(line.substring(0, 4), line.substring(5));
		}
	}

	private static Map<String, JsonObject> read() {
		final Map<String, JsonObject> abilities = new TreeMap<>();
		final File[] files = new File("assets/abilityBehaviors").listFiles((folder, name) -> name.endsWith(".json"));
		Arrays.sort(files);
		try {
			for (final File file : files) {
				final String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
				for (final JsonElement ability : new JsonParser().parse(text).getAsJsonObject()
						.getAsJsonArray("abilityList")) {
					final JsonArray ids = ability.getAsJsonObject().getAsJsonArray("ids");
					for (final JsonElement id : ids) {
						abilities.put(id.getAsJsonObject().get("id").getAsString(), ability.getAsJsonObject());
					}
				}
			}
		}
		catch (final IOException exc) {
			throw new IllegalStateException(exc);
		}
		return abilities;
	}

	private static Map<String, String> kinds() {
		final Map<String, String> kinds = new TreeMap<>();
		for (final Map.Entry<String, JsonObject> entry : DESCRIBED.entrySet()) {
			JsonObject ability = entry.getValue();
			while (ability.has("parentId")) {
				ability = DESCRIBED.get(ability.get("parentId").getAsString());
			}
			kinds.put(entry.getKey(), ability.get("type").getAsString());
		}
		return kinds;
	}

	/** The abilities that are ordered. */
	static List<String> active() {
		final List<String> active = new ArrayList<>();
		for (final Map.Entry<String, String> entry : KINDS.entrySet()) {
			if (entry.getValue().startsWith("NORMAL")) {
				active.add(entry.getKey());
			}
		}
		return active;
	}

	/** The type of the units that have the ability. */
	static String caster(final String ability) {
		return String.format("y%03d", IDS.indexOf(ability));
	}

	private static String form(final String ability) {
		return "z" + caster(ability).substring(1);
	}

	static String type(final String id, final String... more) {
		return "[" + id + "]\n" + OldSaveWorld.FIGHTER.replace("type=mechanical\n", "").replace("acquire=600", "acquire=0")
				.replace("HP=600", "HP=9000") + "\ncargoSize=1\nmanaN=1000\nmana0=1000\nregenMana=0\nred=255\ngreen=255\nblue=255\n"
				+ String.join("\n", more) + "\n";
	}

	@Override
	boolean needsDescribedSpells() {
		return true;
	}

	/** Only what this game needs of the files: reading them all takes longer than playing it. */
	@Override
	String assets() {
		final Set<JsonObject> needed = new LinkedHashSet<>();
		for (final String id : this.ids) {
			for (JsonObject ability = DESCRIBED.get(id); ability != null; ability = ability.has("parentId")
					? DESCRIBED.get(ability.get("parentId").getAsString())
					: null) {
				needed.add(ability);
			}
		}
		final JsonArray list = new JsonArray();
		needed.forEach(list::add);
		final JsonObject file = new JsonObject();
		file.add("abilityList", list);
		final Path folder = new File("build/tmp/behaviorSpells/" + String.join("-", this.ids) + this.seconds).toPath();
		try {
			final Path needs = folder.resolve("abilityBehaviors/needed.json");
			final byte[] text = file.toString().getBytes(StandardCharsets.UTF_8);
			if (!Files.exists(needs) || !Arrays.equals(Files.readAllBytes(needs), text)) {
				Files.createDirectories(needs.getParent());
				Files.write(needs, text);
			}
		}
		catch (final IOException exc) {
			throw new IllegalStateException(exc);
		}
		return folder.toString();
	}

	@Override
	String units() {
		final StringBuilder text = new StringBuilder();
		text.append(type(PLAIN)).append(type(FORM)).append(type(OTHER_TYPE)).append(type(SHEEP)).append(type(MACHINE, "type=mechanical"))
				.append(type(IMMUNE, "abilList=Amim")).append(type(INVULNERABLE, "abilList=Avul"))
				.append(type(HERO, "STR=22", "AGI=13", "INT=17", "Primary=STR", "Propernames=First", "nameCount=1"))
				.append(type(TRANSPORT, "abilList=Acar,Aloa,Adro"))
				.append(type(HEXER, "castpt=0", "propWin=180", "abilList=xply"));
		if (this.dispels) {
			for (int i = 0; i < DISPELS.length; i++) {
				text.append(type(dispeller(i), "castpt=0", "propWin=180", "abilList=" + DISPELS[i].replaceFirst("A", "x")));
			}
		}
		text.append(type("ushd", "bldtm=1")).append("[" + BUILDING + "]\nisbldg=1\nHP=9000\ndefType=fort\ncollision=72\nsight=900\nnsight=600\n"
				+ "targType=structure\npathTex=own4\nrace=human\nred=255\ngreen=255\nblue=255\ntype=mechanical\n");
		for (final String id : this.ids) {
			text.append(type(caster(id), "abilList=" + id, id.equals("Avng") ? "acquire=600\nweapsOn=0" : ""));
			if (FORMS.contains(id)) {
				text.append(type(form(id), "abilList=" + id));
			}
		}
		return text.toString();
	}

	@Override
	String destructables() {
		return "[xd01]\nHP=50\ntargType=debris\npathTex=own4\n";
	}

	@Override
	String abilities() {
		final String targets = "targs1=ground,air,structure,ward,enemy,friend,self,neutral,organic,mechanical,hero,nonhero,"
				+ "alive,vuln\n";
		final StringBuilder text = new StringBuilder();
		for (final String id : this.ids) {
			final boolean corpses = KINDS.get(id).equals("NORMAL_AUTOTARGET");
			text.append("[" + id + "]\ncode=" + id + "\nlevels=2\n");
			final String[] data = DATA.getOrDefault(id, "1,1,1,1,1").split(",");
			final boolean changesForm = FORMS.contains(id);
			for (int level = 1; level <= 2; level++) {
				final String fields = (corpses ? targets.replace("alive,", "dead,") : targets)
						+ "Rng1=600\nDur1=" + this.seconds + "\nHeroDur1=" + this.seconds + "\nArea1=300\nCost1=10\nCool1=3\nCast1=" + (id.startsWith("Arp") ? 5 : 0.5) + "\n"
						+ "BuffID1=B" + id.substring(1) + ",C" + id.substring(1) + ",D" + id.substring(1) + "\nEfctID1=X"
						+ id.substring(1) + "\nUnitID1=" + (id.equals("ANvc") ? "xd01" : changesForm ? form(id) : FORM) + "\n";
				text.append(fields.replace("1=", level + "="));
				for (int i = 0; i < data.length; i++) {
					text.append("Data").append((char) ('A' + i)).append(level).append('=')
							.append((i == 0) && changesForm ? caster(id) : named(id, atLevel(level, data[i]))).append('\n');
				}
			}
			text.append("Missilespeed=900\nMissileHoming=1\n");
		}
		if (this.dispels) {
			for (final String id : DISPELS) {
				text.append("[" + id.replaceFirst("A", "x") + "]\ncode=" + id
						+ "\nlevels=1\nRng1=600\nArea1=300\nDur1=1\nHeroDur1=1\nBuffID1=Bdsp,Cdsp\nDataA1=0\nDataB1=0\nDataC1="
						+ (id.equals("AIdc") ? 1 : 0) + "\nDataD1=0\nDataE1=0\nMissilespeed=5000\nMissileHoming=1\n" + targets);
			}
		}
		return text + String.join("\n", "[xply]", "code=Aply", "levels=1", "Rng1=9000", "Dur1=2", "HeroDur1=2", "BuffID1=Bply",
				"DataA1=0", "DataB1=x0s1", "DataC1=x0s1", "DataD1=x0s1", "DataE1=x0s1", targets + "[Avul]", "code=Avul", "levels=1", "[Acar]", "code=Acar", "levels=1", "DataA1=8",
				"Dur1=0.1", "Rng1=150", targets + "[Aloa]", "code=Aloa", "levels=1", "Rng1=250", targets + "[Adro]",
				"code=Adro", "levels=1", "Rng1=250", targets);
	}

	/** The second level does more. */
	private static String atLevel(final int level, final String value) {
		return (level == 2) && value.matches("-?\\d+\\.\\d+") ? String.valueOf(Float.parseFloat(value) * 1.5f) : value;
	}

	private static String named(final String id, final String value) {
		switch (value) {
		case "self":
			return caster(id);
		case "form":
			return form(id);
		case "pair":
			return caster(PARTNERS.get(id));
		default:
			return value;
		}
	}

	/** The abilities that two units need, each its own. */
	static final Map<String, String> PARTNERS = Map.of("Acoa", "Acoh", "Acoh", "Acoa", "Acoi", "Acoi", "Amic", "Amil",
			"Amil", "Amic", "Asac", "Alam", "Alam", "Asac");

	static final List<String> FORMS = Arrays.asList("Abrf", "Arav", "Abur", "Astn", "Acpf", "Aetf", "Aave", "ANcr",
			"AEme", "ANrg", "ANsu", "Aphx", "Amil");

	static CAbility ability(final CUnit unit, final String id) {
		return unit.getAbilityByRawcode(War3ID.fromString(id));
	}

	/** The abilities used by attacking with them. */
	static final List<String> ATTACKS = Arrays.asList("AHfa", "AHca", "ANba", "ANia", "AEpa");

	static void dispel(final ContinuedGame game, final CUnit dispeller, final int dispel, final CUnit target) {
		final String id = DISPELS[dispel].replaceFirst("A", "x");
		final int order = dispel == 5 ? OrderIds.spellsteal
				: ((AbilityBuilderActiveAbility) ability(dispeller, id)).getUICastOrderId();
		if ((dispel == 0) || (dispel == 3)) {
			game.order(dispeller, id, order, target.getX(), target.getY(), false);
		}
		else {
			game.order(dispeller, id, order, target.getHandleId(), false);
		}
	}

	static void order(final ContinuedGame game, final CUnit caster, final String id, final CUnit target, final boolean queued) {
		final int order = ((AbilityBuilderActiveAbility) ability(caster, id)).getUICastOrderId();
		switch (KINDS.get(id)) {
		case "NORMAL_UNITTARGET":
			game.order(caster, id, order, target.getHandleId(), queued);
			break;
		case "NORMAL_FLEXTARGET":
			if (HEALS_A_UNIT.contains(id)) {
				game.order(caster, id, order, target.getHandleId(), queued);
			}
			else {
				game.order(caster, id, order, queued);
			}
			break;
		case "NORMAL_POINTTARGET":
			game.order(caster, id, order, target.getX(), target.getY(), queued);
			break;
		case "NORMAL_PAIRING":
			if (FINDS_ITS_PARTNER.contains(id)) {
				game.order(caster, id, order, queued);
			}
			else {
				game.order(caster, id, order, target.getHandleId(), queued);
			}
			break;
		default:
			game.order(caster, id, order, queued);
			break;
		}
	}

	/** What a unit is, apart from where it stands, its life and mana and what it does: every value and the size of every list. */
	static Map<String, String> state(final CUnit unit) {
		final Map<String, String> state = new TreeMap<>();
		values(unit, "", state);
		final List<String> abilities = new ArrayList<>();
		for (final CAbility ability : unit.getAbilities()) {
			abilities.add(ability.getAlias() + (ability.isDisabled() ? "-" : "") + (ability.isIconShowing() ? "" : "."));
		}
		// what is left of the changes of the sight radius that have run
		state.remove("visibility.sightGlides");
		state.put("abilities", abilities.toString());
		state.putIfAbsent("vertexColor", "none");
		if (state.get("vertexColor").equals("[1.0, 1.0, 1.0, 1.0]") || state.get("vertexColor").equals("null")) {
			state.put("vertexColor", "none");
		}
		return state;
	}

	private static String listed(final Collection<?> values) {
		final StringBuilder text = new StringBuilder("[");
		for (final Object value : values) {
			if (value instanceof CAbility) {
				text.append(((CAbility) value).getAlias()).append(' ');
			}
			else if (value instanceof StateModBuff) {
				text.append(((StateModBuff) value).getBuffType()).append(' ');
			}
			else if (value instanceof Number) {
				text.append(value).append(' ');
			}
			else {
				text.append(value == null ? "null" : value.getClass().getSimpleName()).append(' ');
			}
		}
		return text.append(']').toString();
	}

	private static void values(final Object owner, final String path, final Map<String, String> state) {
		try {
			for (final Field field : FIELDS.computeIfAbsent(owner.getClass(), BehaviorSpells::fields)) {
				final Object value = field.get(owner);
				final String name = path + field.getName();
				if (value instanceof float[]) {
					state.put(name, Arrays.toString((float[]) value));
				}
				else if ((value == null) || (value instanceof Number) || (value instanceof Boolean) || (value instanceof String)
						|| (value instanceof Enum) || (value instanceof War3ID)) {
					state.put(name, String.valueOf(value));
				}
				else if (value instanceof Collection) {
					state.put(name, listed((Collection<?>) value));
				}
				else if (value instanceof Map) {
					int size = 0;
					for (final Object held : ((Map<?, ?>) value).values()) {
						size += held instanceof Collection ? ((Collection<?>) held).size() : 1;
					}
					state.put(name, "size " + size);
				}
				else if (PARTS.computeIfAbsent(value.getClass(),
						type -> type.getSimpleName().matches("CUnit\\w*State|CUnitStats|CUnit\\w*Buffs"))) {
					values(value, name + ".", state);
				}
			}
		}
		catch (final IllegalAccessException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private static final Map<Class<?>, List<Field>> FIELDS = new HashMap<>();
	/** Whether an object of the class is a part of a unit whose fields are looked at as well. */
	private static final Map<Class<?>, Boolean> PARTS = new HashMap<>();

	/** All that a unit keeps for itself, apart from what changes in the course of any game. */
	private static List<Field> fields(final Class<?> owner) {
		final List<Field> fields = new ArrayList<>();
		for (Class<?> type = owner; type != Object.class; type = type.getSuperclass()) {
			for (final Field field : type.getDeclaredFields()) {
				if (!Modifier.isStatic(field.getModifiers()) && !field.getName().matches(PASSING)
						&& !field.getType().getSimpleName().matches("CUnit(Acquisition|Aggro|Placement|Movement)State")) {
					field.setAccessible(true);
					fields.add(field);
				}
			}
		}
		return fields;
	}

	private static final String PASSING = "\\w*[tT]ick|drawnFacing|life\\w*Regen|manaRegenGiven|manaAfterRegen|mana|lifeRegenGiven|life|x|y|facing"
			+ "|enumStamp|drawnTurnVelocity|creationSerial|spellOwnerChangeStep|visionStamp|lastStep[XY]|cooldownEndTime|seenByPlayers|castOrderId|rawcode\\w*|fadeHoldGeneration|lastStartedOrder|orderNumber|\\w*queuedUnitFoodPaid|\\w*workerInside";
}
