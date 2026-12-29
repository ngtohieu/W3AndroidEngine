package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** A game with a few of the described spells, the values a test gives them and unit types of its own. */
class SpellStage extends BehaviorSpells {
	/** The events by the handle id the script hears them under. */
	static final int ORDER = 38, POINT_ORDER = 39, TARGET_ORDER = 40, SUMMON = 47,
			CHANNEL = JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_CHANNEL.getHandleId(),
			CAST = JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_CAST.getHandleId(),
			EFFECT = JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT.getHandleId(),
			FINISH = JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_FINISH.getHandleId(),
			ENDCAST = JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_ENDCAST.getHandleId();
	/** The five of a cast in their order. */
	static final List<Integer> OF_A_CAST = List.of(CHANNEL, CAST, EFFECT, FINISH, ENDCAST);

	private final List<String> types = new ArrayList<>();
	private final List<String[]> values = new ArrayList<>();
	private final List<String> texts = new ArrayList<>();
	private String misc = "";
	private final List<String> heard = new ArrayList<>();
	ContinuedGame game;
	private int step = 1;

	SpellStage(final String... ids) {
		super(ids);
	}

	SpellStage unitType(final String id, final String... fields) {
		this.types.add(type(id, fields));
		return this;
	}

	/** Changes the values of a spell, or adds them: "Dur1=5". */
	SpellStage with(final String id, final String... fields) {
		for (final String field : fields) {
			this.values.add(new String[] { id, field });
		}
		return this;
	}

	/** A whole ability more. */
	SpellStage ability(final String id, final String code, final String... fields) {
		this.texts.add("[" + id + "]\ncode=" + code + "\nlevels=1\n" + String.join("\n", fields) + "\n");
		return this;
	}

	SpellStage constants(final String... lines) {
		this.misc = String.join("\n", lines) + "\n";
		return this;
	}

	SpellStage start() throws IOException {
		this.game = new ContinuedGame(this);
		this.game.listener = this::hear;
		this.game.playTo(1);
		return this;
	}

	private void hear(final String what) {
		if (what.startsWith("event ")) {
			this.heard.add((this.step - 1) + " " + what);
		}
	}

	SpellStage play(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.step++;
			this.game.playTo(this.step);
		}
		return this;
	}

	/** The unit's player gives it the order before the next step. */
	void order(final CUnit unit, final String ability, final int order) {
		this.orders.add(() -> this.game.order(unit, ability, order, false));
	}

	void order(final CUnit unit, final String ability, final int order, final CUnit target) {
		this.orders.add(() -> this.game.order(unit, ability, order, target.getHandleId(), false));
	}

	void order(final CUnit unit, final String ability, final int order, final float x, final float y) {
		this.orders.add(() -> this.game.order(unit, ability, order, x, y, false));
	}

	int now() {
		return this.step;
	}

	/** The order each of the unit's events of this kind told of. */
	List<Integer> orders(final CUnit unit, final int event) {
		final List<Integer> orders = new ArrayList<>();
		for (final String what : this.heard) {
			final String[] words = what.split(" ");
			if (words[2].equals(String.valueOf(event)) && words[4].equals(String.valueOf(unit.getHandleId()))) {
				orders.add(Integer.parseInt(words[6]));
			}
		}
		return orders;
	}

	/** The steps in which the unit had the event. */
	List<Integer> steps(final CUnit unit, final int event) {
		final List<Integer> steps = new ArrayList<>();
		for (final String what : this.heard) {
			final String[] words = what.split(" ");
			if (words[2].equals(String.valueOf(event)) && words[4].equals(String.valueOf(unit.getHandleId()))) {
				steps.add(Integer.parseInt(words[0]));
			}
		}
		return steps;
	}

	/** The seconds from the first of one event to the first of another. */
	double seconds(final CUnit unit, final int from, final int to) {
		return Math.round((steps(unit, to).get(0) - steps(unit, from).get(0)) * 5) / 100.0;
	}

	CUnit place(final String type, final int player, final float x, final float y) {
		return this.game.place(type, player, x, y);
	}

	@Override
	String script() {
		return "native GetUnitFoodUsed takes unit whichUnit returns integer\n"
				+ "native IssueImmediateOrderById takes unit whichUnit, integer order returns boolean\n"
				+ "native RemoveUnit takes unit whichUnit returns nothing\n";
	}

	@Override
	String misc() {
		return this.misc;
	}

	@Override
	String units() {
		return super.units() + String.join("", this.types);
	}

	@Override
	String abilities() {
		String text = super.abilities();
		for (final String[] value : this.values) {
			final String head = "[" + value[0] + "]\n";
			final int from = text.indexOf(head) + head.length();
			final int next = text.indexOf("\n[", from);
			final int end = next < 0 ? text.length() : next + 1;
			final String field = value[1].substring(0, value[1].indexOf('=') + 1);
			final List<String> lines = new ArrayList<>(Arrays.asList(text.substring(from, end).split("\n")));
			lines.removeIf(line -> line.startsWith(field));
			lines.add(value[1]);
			text = text.substring(0, from) + String.join("\n", lines) + "\n" + text.substring(end);
		}
		return text + "\n" + String.join("", this.texts);
	}
}
