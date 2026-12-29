package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.BuffUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandButtonModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;

/**
 * The command card and the inventory are drawn again only when their version changes; what they show then has to be what the game has after
 * every step, whatever a battle, a script or the computer player did to the unit.
 */
class ShownCardTest {
	private static final String[] TYPES = { "x003", "x004", "x003", "x001" };

	private final UiFrameState now = new UiFrameState();
	private final UiFrameState shown = new UiFrameState();
	private CSimulation game;
	private UiFrameWriter writer;
	private int step;
	private int shorts;
	private int autocasts;

	private static IconUI icon(final String name, final int x) {
		return new IconUI(new IconTexture(null, name), new IconTexture(null, name), x, 2, name, name, 'Q');
	}

	private static AbilityDataUI pictures() {
		final AbilityDataUI pictures = TestObjects.allocate(AbilityDataUI.class);
		for (final Field field : AbilityDataUI.class.getDeclaredFields()) {
			if (Map.class.isAssignableFrom(field.getType())) {
				TestObjects.set(pictures, field.getName(), new HashMap<>());
			}
			else if (field.getType() == IconUI.class) {
				TestObjects.set(pictures, field.getName(), icon(field.getName(), 0));
			}
		}
		@SuppressWarnings("unchecked")
		final Map<War3ID, AbilityUI> abilities = (Map<War3ID, AbilityUI>) TestObjects.get(pictures, "rawcodeToUI");
		int place = 0;
		for (final String code : "Ablo Aslo AHad AHtb Ahar".split(" ")) {
			final List<IconUI> icons = List.of(icon(code, place), icon(code, place), icon(code, place));
			final AbilityUI ui = TestObjects.allocate(AbilityUI.class);
			TestObjects.set(ui, "learnIconUI", icon(code, place));
			TestObjects.set(ui, "onIconUIs", icons);
			TestObjects.set(ui, "offIconUIs", icons);
			abilities.put(War3ID.fromString(code), ui);
			place = (place + 1) % 4;
		}
		@SuppressWarnings("unchecked")
		final Map<War3ID, BuffUI> buffs = (Map<War3ID, BuffUI>) TestObjects.get(pictures, "rawcodeToBuffUI");
		for (final String code : "Bblo Bslo BHad BPSE".split(" ")) {
			final BuffUI ui = TestObjects.allocate(BuffUI.class);
			TestObjects.set(ui, "onIconUI", icon(code, 0));
			buffs.put(War3ID.fromString(code), ui);
		}
		return pictures;
	}

	private void start() throws Exception {
		this.game = new StepBenchWorld(160).game;
		this.writer = new UiFrameWriter(pictures(), new FrameTemplateEnvironment(), new DataTable(StringBundle.EMPTY),
				null, 0);
	}

	private void select(final CUnit unit) {
		this.writer.setSelection(new long[] { UiFrameWriter.unitKey(unit.getHandleId(), unit.getCreationSerial()) }, 1,
				unit.getHandleId());
	}

	/** One frame: the card is taken over when its version is another. */
	private void frame() {
		this.now.clear();
		this.writer.write(this.game, this.now, 0);
		if (this.now.commandCard.layoutVersion != this.shown.commandCard.layoutVersion) {
			this.shown.copyFrom(this.now);
		}
	}

	private static String look(final CommandButtonModel button) {
		return button.slot + " " + button.kind + " " + button.id + " enabled " + button.enabled + " autocast "
				+ button.autoCastOrderId + " " + button.autocastOn + " active " + button.toggledOn + " charges "
				+ button.charges + " mana " + button.manaCost + " short " + button.shortOfMana + " " + button.iconPath;
	}

	private static String look(final CommandCardModel card) {
		final StringBuilder look = new StringBuilder();
		for (int i = 0; i < card.buttonCount; i++) {
			look.append(look(card.buttons[i])).append('\n');
		}
		return look.toString();
	}

	private List<CUnit> casters() {
		final List<CUnit> casters = new ArrayList<>();
		for (final CUnit unit : this.game.getUnits()) {
			if ((unit.getPlayerIndex() == 0) && !unit.isDead() && (unit.getMaximumMana() >= 9000)) {
				casters.add(unit);
			}
		}
		return casters;
	}

	@Test
	void theCardIsThatOfTheUnitAfterEveryStep() throws Exception {
		start();
		final Random random = new Random(5);
		CUnit unit = null;
		int buttons = 0;
		for (this.step = 0; this.step < 900; this.step++) {
			if ((unit == null) || ((this.step % 90) == 0)) {
				final List<CUnit> casters = casters();
				if (!casters.isEmpty()) {
					unit = casters.get(random.nextInt(casters.size()));
				}
				unit.changeOwner(this.game, 0, true);
				unit.setTypeId(this.game, War3ID.fromString(TYPES[random.nextInt(2)]), true);
				select(unit);
			}
			final String act = change(random, unit);
			this.game.update();
			frame();
			assertEquals(look(this.now.commandCard), look(this.shown.commandCard), "step " + this.step + " " + act);
			for (int i = 0; i < this.now.commandCard.buttonCount; i++) {
				final CommandButtonModel button = this.now.commandCard.buttons[i];
				assertEquals(unit.getMana() < button.manaCost, button.shortOfMana);
				this.shorts += button.shortOfMana ? 1 : 0;
				this.autocasts += button.autocastOn ? 1 : 0;
				buttons++;
			}
		}
		assertTrue((this.shorts > 20) && (this.shorts < buttons) && (this.autocasts > 20),
				buttons + " buttons, " + this.shorts + " short of mana, " + this.autocasts + " cast by themselves");
	}

	private String change(final Random random, final CUnit unit) {
		switch (random.nextInt(12)) {
		case 0:
			unit.setMana(0);
			return "no mana";
		case 1:
			unit.setMana(unit.getMaximumMana());
			return "full mana";
		case 2:
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof CAutocastAbility) {
					((CAutocastAbility) ability).setAutoCastOn(this.game, unit, random.nextBoolean(), false);
				}
			}
			return "autocast";
		case 3:
			unit.changeOwner(this.game, random.nextInt(2), true);
			return "owner";
		case 4:
			unit.setTypeId(this.game, War3ID.fromString(TYPES[random.nextInt(TYPES.length)]), true);
			return "type";
		case 5:
			unit.setPaused(random.nextInt(3) == 0, this.game);
			return "pause";
		default:
			return "nothing";
		}
	}

	@Test
	void manaThatComesBackLightsTheButton() throws Exception {
		start();
		CUnit caster = null;
		for (final CUnit unit : casters()) {
			if (unit.getTypeId().equals(War3ID.fromString("x004"))) {
				caster = unit;
			}
		}
		caster.setMana(0);
		select(caster);
		frame();
		assertTrue(look(this.shown.commandCard).contains("mana 1 short true"));
		int steps = 0;
		while (caster.getMana() < 1) {
			this.game.update();
			steps++;
		}
		assertTrue(steps < 40);
		frame();
		assertTrue(look(this.shown.commandCard).contains("mana 1 short false"));
	}

	/** What a map does to the description of an item it upgrades, while its carrier is selected. */
	@Test
	void aScriptsNewTextOfACarriedItemIsShown() throws Exception {
		start();
		final War3ID sword = War3ID.fromString("x0i1");
		final CItemType type = TestObjects.allocate(CItemType.class);
		TestObjects.set(type, "abilityList", new ArrayList<>());
		final CUnit carrier = casters().get(0);
		final CAbilityInventory inventory = new CAbilityInventory(this.game.getHandleIdAllocator().createId(),
				War3ID.fromString("AInv"), War3ID.fromString("AInv"), true, true, true, true, 6, new ArrayList<>());
		carrier.add(this.game, inventory);
		((CItem[]) TestObjects.get(inventory, "itemsHeld"))[0] = new CItem(
				this.game.getHandleIdAllocator().createId(), 0, 0, 75, sword, type);
		final IconUI icon = icon("Sword", 0);
		final ItemUI item = new ItemUI(icon, "Sword", "", "Sword");
		@SuppressWarnings("unchecked")
		final Map<War3ID, ItemUI> items = (Map<War3ID, ItemUI>) TestObjects
				.get(TestObjects.get(this.writer, "abilityDataUI"), "rawcodeToItemUI");
		items.put(sword, item);
		select(carrier);
		frame();
		final int version = this.shown.commandCard.layoutVersion;
		frame();
		assertEquals(version, this.shown.commandCard.layoutVersion);
		item.setName("Sword +1");
		frame();
		assertEquals("Sword +1", this.shown.active.itemNames[0]);
		icon.setUberTip("Damage 12");
		frame();
		assertEquals("Damage 12", this.shown.active.itemUberTips[0]);
		TestObjects.set(icon, "icon", new IconTexture(null, "Gold"));
		frame();
		assertEquals("Gold", this.shown.active.itemIconPaths[0]);
	}
}
