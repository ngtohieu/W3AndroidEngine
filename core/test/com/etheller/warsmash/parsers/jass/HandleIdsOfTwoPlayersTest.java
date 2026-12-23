package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModelBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Handle ids and the game are the same for two players when only one of them looks at every unit, opens every menu and
 * points with every ability at everything.
 */
class HandleIdsOfTwoPlayersTest {
	private static final int[] ORDERS = { 0, OrderIds.smart, OrderIds.attack, OrderIds.move, OrderIds.humanbuild,
			OrderIds.skillmenu, OrderIds.holdposition, OrderIds.blizzard };

	private static final String[] UNITS = { "x001", "x002", "x003", "x004", "x005", "x006", "Xh01", "x0b1", "x0b2" };

	@TempDir
	File temp;

	private LocalPlayerWorld idle;
	private LocalPlayerWorld busy;

	@BeforeEach
	void setUp() throws Exception {
		this.idle = new LocalPlayerWorld(new File(this.temp, "one"), false, "English");
		this.busy = new LocalPlayerWorld(new File(this.temp, "two"), true, "English");
		people(this.idle);
		people(this.busy);
	}

	@AfterEach
	void tearDown() {
		this.busy.close();
		this.idle.close();
	}

	private static void people(final LocalPlayerWorld player) {
		final CSimulation game = player.world.game;
		player.enter();
		for (int i = 0; i < UNITS.length; i++) {
			final War3ID type = War3ID.fromString(UNITS[i]);
			game.createUnit(type, 0, 1000 + (400 * (i % 4)), 1000 + (400 * (i / 4)), 90);
			game.createUnit(type, 1, 1200 + (400 * (i % 4)), 1200 + (400 * (i / 4)), 90);
		}
		game.update();
		for (final CUnit unit : new ArrayList<>(game.getUnits())) {
			if (unit.getInventoryData() != null) {
				for (final String item : new String[] { "xi01", "xi02" }) {
					unit.getInventoryData().giveItem(game, unit,
							game.createItem(War3ID.fromString(item), unit.getX(), unit.getY()), false);
				}
			}
		}
		game.update();
		player.leave();
	}

	private static int integer(final JassValue value) {
		return value.visit(IntegerJassValueVisitor.getInstance());
	}

	/** The ids a script gets for one new handle of each kind, and the counters behind them. */
	private static List<Integer> nextIds(final LocalPlayerWorld player) {
		final List<Integer> ids = new ArrayList<>();
		player.enter();
		try {
			for (final String maker : new String[] { "CreateGroup", "CreateTimer", "CreateForce", "CreateRegion",
					"CreateTrigger", "InitHashtable", "CreateItemPool" }) {
				ids.add(integer(player.call("GetHandleId", player.call(maker))));
			}
			ids.add(integer(player.call("GetHandleId", player.call("Location", RealJassValue.of(1), RealJassValue.of(2)))));
			ids.add(integer(player.call("GetHandleId", player.call("AddSpecialEffect", new StringJassValue("some"),
					RealJassValue.of(1), RealJassValue.of(2)))));
			for (int i = 0; i < 3; i++) {
				ids.add(integer(player.call("GetRandomInt", IntegerJassValue.of(0), IntegerJassValue.of(1 << 30))));
			}
		}
		finally {
			player.leave();
		}
		final HandleIdAllocator handles = player.world.game.getHandleIdAllocator();
		ids.add(handles.getNextId());
		ids.add(handles.getNextHandleId());
		ids.add(handles.getFreeHandleIdCount());
		return ids;
	}

	/** What the interface asks the game about while a player moves the mouse over everything; the buttons it saw. */
	private static int lookAtEverything(final LocalPlayerWorld player) {
		final CSimulation game = player.world.game;
		final CommandCardModelBuilder cards = new CommandCardModelBuilder(player.abilityDataUI, null);
		int buttons = 0;
		player.enter();
		try {
			for (final CUnit unit : new ArrayList<>(game.getUnits())) {
				for (final int menu : ORDERS) {
					final CommandCardModel card = new CommandCardModel();
					cards.build(game, unit, menu, 0, false, unit.getPlayerIndex(), card, null);
					buttons += card.buttonCount;
				}
				for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
					for (final int order : ORDERS) {
						point(game, unit, ability, order);
					}
				}
			}
			for (final String id : new String[] { LocalPlayerWorld.ABILITY, "hfoo", "xi01", "xi02" }) {
				if (player.abilityDataUI.getUI(War3ID.fromString(id)) != null) {
					player.abilityDataUI.getUI(War3ID.fromString(id)).getOnIconUI(0).getUberTip();
				}
			}
		}
		finally {
			player.leave();
		}
		return buttons;
	}

	private static void point(final CSimulation game, final CUnit unit, final CAbility ability, final int order) {
		final int player = unit.getPlayerIndex();
		final AbilityActivationReceiver use = new BooleanAbilityActivationReceiver();
		ability.checkCanUse(game, unit, player, order, false, use);
		ability.checkCanTargetNoTarget(game, unit, player, order, false, new BooleanAbilityTargetCheckReceiver<Void>());
		ability.checkCanTarget(game, unit, player, order, false, new AbilityPointTarget(900, 900),
				new BooleanAbilityTargetCheckReceiver<AbilityPointTarget>());
		for (final CUnit other : game.getUnits()) {
			ability.checkCanTarget(game, unit, player, order, false, other,
					new BooleanAbilityTargetCheckReceiver<>());
		}
	}

	@Test
	void lookingAroundTakesNoIdsAndNoRandomNumbers() {
		assertTrue(lookAtEverything(this.busy) > 10);
		assertEquals(SimulationChecksum.compute(this.idle.world.game), SimulationChecksum.compute(this.busy.world.game));
		assertEquals(nextIds(this.idle), nextIds(this.busy));
	}

	/** The comparison sees one handle more on one machine. */
	@Test
	void anIdTakenOnOneMachineIsSeen() {
		this.busy.world.game.getHandleIdAllocator().createHandleId();
		assertNotEquals(nextIds(this.idle), nextIds(this.busy));
	}
}
