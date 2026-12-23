package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.AbstractCAbilityItemInstantUse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** A custom ability cools down under its own id, not with the ability it is made from. */
class AbilityCooldownKeyTest {
	private static final War3ID BASE = War3ID.fromString("AHbn");
	private static final War3ID CUSTOM = War3ID.fromString("Cool");
	private static final War3ID GROUP = War3ID.fromString("Agrp");

	private static final class Spell extends CAbilityNoTargetSpellBase {
		private final War3ID code;
		private int orderId = OrderIds.banish;

		Spell(final int handleId, final War3ID code, final War3ID alias) {
			super(handleId, alias);
			this.code = code;
		}

		@Override
		public War3ID getCode() {
			return this.code;
		}

		@Override
		public int getBaseOrderId() {
			return this.orderId;
		}

		@Override
		public void populateData(final GameObject worldEditorAbility, final int level) {
		}

		@Override
		public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
			return true;
		}
	}

	private static final class Caster extends CUnit {
		private CAbility spellEffectAbility;
		private CAbilityInventory inventory;

		Caster(final CUnitType type, final CAbility... abilities) {
			super(1, 0, 0f, 0f, 100f, War3ID.fromString("Hblm"), 0f, 0f, 100, 0f, 0, 270, 522, 0, type);
			TestObjects.set(this, "abilities", new ArrayList<>(Arrays.asList(abilities)));
		}

		@Override
		public CAbility getSpellEffectAbility() {
			return this.spellEffectAbility;
		}

		@Override
		public CAbilityInventory getInventoryData() {
			return this.inventory;
		}
	}

	private static final class Game extends CSimulation {
		private List<CTimer> timers;
		private int uses;
		private Runnable whenUsed;

		private Game() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		public int getGameTurnTick() {
			return 100;
		}

		@Override
		public CPlayer getPlayer(final int index) {
			return TestObjects.allocate(CPlayer.class);
		}

		@Override
		public void registerTimer(final CTimer timer) {
			this.timers.add(timer);
		}

		@Override
		public GameDataConstants getGameData() {
			return TestObjects.allocate(GameDataConstants.class);
		}

		@Override
		public CPlayerUnitOrderExecutor getDefaultPlayerUnitOrderExecutor(final int index) {
			return new CPlayerUnitOrderExecutor(this, index) {
				@Override
				public void issueImmediateOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
						final boolean queue) {
					Game.this.uses++;
					Game.this.whenUsed.run();
				}
			};
		}
	}

	private final Game game = TestObjects.allocate(Game.class);
	private final JassProgram program = new JassProgram();
	private final Spell base = new Spell(5, BASE, BASE);
	private final Spell custom = new Spell(6, BASE, CUSTOM);
	private final Caster caster;

	AbilityCooldownKeyTest() {
		this.game.timers = new ArrayList<>();
		this.game.whenUsed = () -> {
		};
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "upgradesTo", new ArrayList<War3ID>());
		this.caster = new Caster(type, this.base, this.custom);
	}

	private void register(final Runnable natives) {
		for (int attempt = 0;; attempt++) {
			try {
				natives.run();
				return;
			}
			catch (final RuntimeException exc) {
				Throwable cause = exc;
				while (cause.getCause() != null) {
					cause = cause.getCause();
				}
				final String message = String.valueOf(cause.getMessage());
				if (!message.startsWith("Unknown type: ") || (attempt > 400)) {
					throw exc;
				}
				this.program.getGlobalScope().loadTypeDefinition(message.substring("Unknown type: ".length()),
						"handle");
			}
		}
	}

	private <T extends CommonNatives> T natives(final Class<T> type) throws Exception {
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "simulation", this.game);
		final Constructor<T> constructor = type.getDeclaredConstructor(CommonEnvironment.class);
		constructor.setAccessible(true);
		return constructor.newInstance(environment);
	}

	private JassValue call(final String nativeName, final JassValue... arguments) {
		final GlobalScope globals = this.program.getGlobalScope();
		return this.program.getJassNativeManager().getUndeclaredNative(nativeName).call(Arrays.asList(arguments), globals,
				null);
	}

	private JassValue handle(final Object object) {
		return new HandleJassValue(this.program.getGlobalScope().getHandleType("handle"), object);
	}

	private double cooldown(final String nativeName, final War3ID ability) {
		return call(nativeName, handle(this.caster), IntegerJassValue.of(ability.getValue()))
				.visit(RealJassValueVisitor.getInstance());
	}

	@Test
	void theNativesReadNoCooldownOfTheAbilityACustomOneIsMadeFrom() throws Exception {
		register(natives(AbilityNatives.class)::register);
		for (final String nativeName : new String[] { "GetUnitAbilityCooldownRemaining",
				"GetUnitAbilityCooldownLengthDisplay" }) {
			this.caster.beginCooldown(this.game, BASE, 8f);
			assertEquals(8, cooldown(nativeName, BASE), 0.01, nativeName);
			assertEquals(0, cooldown(nativeName, CUSTOM), 0.01, nativeName);
			this.caster.beginCooldown(this.game, CUSTOM, 3f);
			assertEquals(3, cooldown(nativeName, CUSTOM), 0.01, nativeName);
			this.caster.resetCooldowns();
		}
	}

	@Test
	void aResetFromTheEffectOfACustomSpellKeepsOnlyItsOwnCooldown() {
		final CampaignNatives natives = TestObjects.allocate(CampaignNatives.class);
		TestObjects.set(natives, "program", this.program);
		TestObjects.set(natives, "globals", this.program.getGlobalScope());
		TestObjects.set(natives, "simulation", this.game);
		register(() -> TestObjects.call(natives, "registerUnits", new Class<?>[0]));
		this.caster.beginCooldown(this.game, BASE, 8f);
		this.caster.beginCooldown(this.game, CUSTOM, 3f);
		this.caster.spellEffectAbility = this.custom;
		call("UnitResetCooldown", handle(this.caster));
		this.game.timers.get(0).onFire(this.game);
		assertEquals(0, this.caster.getCooldownRemainingTicks(this.game, BASE));
		assertTrue(this.caster.getCooldownRemainingTicks(this.game, CUSTOM) > 0);
	}

	@Test
	void anItemUsedByAScriptCoolsDownUnderItsCooldownGroup() throws Exception {
		register(natives(OrderNatives.class)::register);
		final CItemType type = TestObjects.allocate(CItemType.class);
		TestObjects.set(type, "cooldownGroup", GROUP);
		final CItem item = TestObjects.allocate(CItem.class);
		TestObjects.set(item, "itemType", type);
		final CAbilityInventory inventory = TestObjects.allocate(CAbilityInventory.class);
		TestObjects.set(inventory, "itemsHeld", new CItem[] { item });
		TestObjects.set(inventory, "itemsHeldAbilities", new List<?>[] { new ArrayList<>(List.of(this.custom)) });
		TestObjects.set(item, "containedInventory", inventory);
		this.caster.inventory = inventory;
		this.custom.setItemAbility(item, 0);
		this.custom.orderId = OrderIds.itemUseFirst(false);
		TestObjects.set(this.custom, "cooldown", 20f);
		call("UnitUseItem", handle(this.caster), handle(item)).visit(BooleanJassValueVisitor.getInstance());
		assertEquals(1, this.game.uses);
		assertTrue(this.caster.getCooldownRemainingTicks(this.game, GROUP) > 0);
		assertEquals(0, this.caster.getCooldownRemainingTicks(this.game, BASE));
	}

	/** The instant use of an item: its own cooldown starts inside the order, which a script then may have ended. */
	private static final class InstantItem extends AbstractCAbilityItemInstantUse {
		InstantItem(final int handleId, final War3ID alias) {
			super(handleId, alias);
		}

		@Override
		public int getBaseOrderId() {
			return OrderIds.itemUseFirst(false);
		}

		@Override
		public void populateData(final GameObject worldEditorAbility, final int level) {
		}
	}

	@Test
	void anItemUsedInsideTheOrderIsNotCooledDownAgainAfterIt() throws Exception {
		register(natives(OrderNatives.class)::register);
		final CItemType type = TestObjects.allocate(CItemType.class);
		TestObjects.set(type, "cooldownGroup", GROUP);
		final CItem item = TestObjects.allocate(CItem.class);
		TestObjects.set(item, "itemType", type);
		final InstantItem use = new InstantItem(7, CUSTOM);
		final CAbilityInventory inventory = TestObjects.allocate(CAbilityInventory.class);
		TestObjects.set(inventory, "itemsHeld", new CItem[] { item });
		TestObjects.set(inventory, "itemsHeldAbilities",
				new List<?>[] { new ArrayList<>(List.of(use, this.custom)) });
		TestObjects.set(item, "containedInventory", inventory);
		this.caster.inventory = inventory;
		TestObjects.set(this.caster, "abilities", new ArrayList<>(List.of(this.custom)));
		use.setItemAbility(item, 0);
		this.custom.setItemAbility(item, 0);
		this.custom.orderId = OrderIds.itemUseFirst(false);
		TestObjects.set(use, "cooldown", 20f);
		TestObjects.set(this.custom, "cooldown", 20f);
		call("UnitUseItem", handle(this.caster), handle(item)).visit(BooleanJassValueVisitor.getInstance());
		assertEquals(1, this.game.uses);
		assertEquals(0, this.caster.getCooldownRemainingTicks(this.game, GROUP));
	}
}
