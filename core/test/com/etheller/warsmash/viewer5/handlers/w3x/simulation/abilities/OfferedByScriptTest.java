package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.commandbuttons.CommandCardActivationReceiverPreviewCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.SellStockState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

/** The skills of a hero and the items of a shop that a script takes from a player. */
class OfferedByScriptTest {
	private static final War3ID FIRST = War3ID.fromString("AHhb");
	private static final War3ID SECOND = War3ID.fromString("AHds");
	private static final War3ID ITEM = War3ID.fromString("iite");

	private static final class Skills extends CAbilityData {
		Skills() {
			super(null, 1, null);
		}

		@Override
		public int getLevelCount(final War3ID alias) {
			return 3;
		}

		@Override
		public int getHeroRequiredLevel(final CSimulation game, final War3ID alias, final int currentLevelOfAbility) {
			return 1;
		}
	}

	private static final class OneItem extends CItemData {
		private CItemType type;

		OneItem() {
			super(null, 1);
		}

		@Override
		public CItemType getItemType(final War3ID id) {
			return this.type;
		}
	}

	private CSimulation game;
	private CPlayer player;
	private CUnit unit;

	@BeforeEach
	void setUp() {
		this.game = TestObjects.allocate(CSimulation.class);
		for (final String list : new String[] { "units", "newUnits", "postUpdateCallbacks" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<Integer, Runnable>());
		final Skills skills = TestObjects.allocate(Skills.class);
		TestObjects.set(this.game, "abilityData", skills);
		final OneItem items = TestObjects.allocate(OneItem.class);
		items.type = TestObjects.allocate(CItemType.class);
		TestObjects.set(items.type, "requirements", new ArrayList<>());
		TestObjects.set(this.game, "itemData", items);
		this.player = new CPlayer(null, new float[1], new War3MapConfigPlayer(0, 1), null);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.player)));
		this.unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(this.unit, "abilities", new ArrayList<CAbility>());
	}

	private boolean canUse(final CAbility ability, final War3ID id) {
		final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
		ability.checkCanUse(this.game, this.unit, 0, id.getValue(), false, receiver);
		return receiver.isOk();
	}

	private boolean hasButton(final CAbility ability, final War3ID id) {
		final CommandCardActivationReceiverPreviewCallback preview = new CommandCardActivationReceiverPreviewCallback()
				.setup(null, null, new FrameTemplateEnvironment()).reset();
		ability.checkCanUse(this.game, this.unit, 0, id.getValue(), false, preview);
		return !preview.isOmitIconEntirely();
	}

	@Test
	void anUnavailableHeroSkillIsNotOffered() {
		final CAbilityHero hero = new CAbilityHero(2, List.of(FIRST, SECOND));
		TestObjects.set(hero, "heroLevel", 1);
		hero.setSkillPoints(1);
		TestObjects.set(this.unit, "abilities", new ArrayList<CAbility>(List.of(hero)));
		assertTrue(canUse(hero, FIRST));
		this.player.setAbilityEnabled(this.game, FIRST, false);
		assertFalse(canUse(hero, FIRST));
		assertFalse(hasButton(hero, FIRST));
		assertTrue(canUse(hero, SECOND));
		assertTrue(hero.hasSkillToLearn(this.game, this.unit));
		this.player.setAbilityEnabled(this.game, SECOND, false);
		assertFalse(hero.hasSkillToLearn(this.game, this.unit));
		this.player.setAbilityEnabled(this.game, FIRST, true);
		assertTrue(canUse(hero, FIRST));
		assertTrue(hasButton(hero, FIRST));
		assertTrue(hero.hasSkillToLearn(this.game, this.unit));
	}

	@Test
	void anItemTheScriptForbidsIsNotSold() {
		final CAbilitySellItems shop = new CAbilitySellItems(3, List.of(ITEM), false);
		@SuppressWarnings("unchecked")
		final Map<War3ID, SellStockState> stock = (Map<War3ID, SellStockState>) TestObjects.get(shop,
				"itemToSellState");
		final SellStockState state = TestObjects.allocate(SellStockState.class);
		TestObjects.set(state, "stock", 1);
		stock.put(ITEM, state);
		assertTrue(canUse(shop, ITEM));
		this.player.setTechtreeMaxAllowedByScript(this.game, ITEM, 0);
		assertFalse(canUse(shop, ITEM));
		assertFalse(hasButton(shop, ITEM));
		this.player.setTechtreeMaxAllowedByScript(this.game, ITEM, 1);
		assertTrue(canUse(shop, ITEM));
		this.player.setTechtreeMaxAllowedByScript(this.game, ITEM, -1);
		assertTrue(hasButton(shop, ITEM));
		assertEquals(1, state.getStock());
	}
}
