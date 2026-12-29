package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;

class ClearedPanelTest {
	private static class SilentText extends StringFrame {
		private String shown;

		private SilentText() {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public void setText(final String text, final GameUI gameUI, final Viewport viewport) {
			this.shown = text;
		}
	}

	private final Map<String, UIFrame> frames = new LinkedHashMap<>();

	void fill(final Object owner) throws IllegalAccessException {
		fill(owner, owner.getClass());
	}

	void fill(final Object owner, final Class<?> declaring) throws IllegalAccessException {
		for (final Field field : declaring.getDeclaredFields()) {
			final Class<?> type = field.getType();
			final Class<?> element = type.isArray() ? type.getComponentType() : type;
			if (!UIFrame.class.isAssignableFrom(element) || CommandCardIcon.class.isAssignableFrom(element)
					|| (element == BuffBarIcon.class)
					|| ((element != UIFrame.class) && Modifier.isAbstract(element.getModifiers()))) {
				continue;
			}
			field.setAccessible(true);
			if (!type.isArray()) {
				field.set(owner, frame(field.getName(), element));
			}
			else {
				if (field.get(owner) == null) {
					TestObjects.set(owner, field.getName(), Array.newInstance(element, 2));
				}
				for (int i = 0; i < Array.getLength(field.get(owner)); i++) {
					Array.set(field.get(owner), i, frame(field.getName() + i, element));
				}
			}
		}
	}

	private UIFrame frame(final String name, final Class<?> type) {
		final Class<?> made = type == UIFrame.class ? SimpleFrame.class
				: type == StringFrame.class ? SilentText.class : type;
		final UIFrame frame = (UIFrame) TestObjects.allocate(made);
		frame.setVisible(true);
		this.frames.put(name, frame);
		return frame;
	}

	static void fillIcons(final CommandCardIcon[] icons) {
		for (int i = 0; i < icons.length; i++) {
			icons[i] = new CommandCardIcon("Icon", null, null) {
				@Override
				public void clear() {
				}
			};
		}
	}

	@Test
	void nothingOfTheOldUnitStaysOnTheConsole() throws IllegalAccessException {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "rootFrame", TestObjects.allocate(GameUI.class));
		final CommandCardIcon[][] card = new CommandCardIcon[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH];
		for (final CommandCardIcon[] row : card) {
			fillIcons(row);
		}
		TestObjects.set(ui, "commandCard", card);
		TestObjects.set(ui, "inventoryIcons", new CommandCardIcon[0][0]);
		final BuffBarIcon[] buffs = new BuffBarIcon[MeleeUI.BUFF_DISPLAY_MAX];
		for (int i = 0; i < buffs.length; i++) {
			buffs[i] = new BuffBarIcon("Buff", null, "Level:");
		}
		TestObjects.set(ui, "buffBarIcons", buffs);
		TestObjects.set(ui, "commands", new MeleeUICommands(ui));
		final MeleeUIInfoPanel panel = new MeleeUIInfoPanel(ui);
		TestObjects.set(ui, "infoPanel", panel);
		fill(ui);
		fill(panel);
		TestObjects.call(ui, "clearPanelSet", new Class<?>[0]);
		final String[] cleared = { "cargoUnitFrames0", "cargoBackdrop0", "cargoUnitFrames11", "cargoBackdrop11",
				"rankIcon", "foodIcon", "goldIcon", "simpleInfoPanelItemDetail", "simpleInfoPanelDestructableDetail",
				"simpleBuildQueueBackdrop", "simpleProgressIndicator", "queueIconFrames0", "selectedUnitFrames0",
				"attack1Icon", "heroInfoPanel", "simpleInfoPanelUnitDetail", "simpleInfoPanelBuildingDetail" };
		for (final String name : cleared) {
			assertFalse(this.frames.get(name).isVisible(), name);
		}
		assertTrue(this.frames.get("consoleUI").isVisible());
		assertTrue(this.frames.get("resourceBar").isVisible());
	}

	@Test
	void aGoldMineShowsItsGold() throws IllegalAccessException {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "rootFrame", TestObjects.allocate(GameUI.class));
		final MeleeUIInfoPanel panel = new MeleeUIInfoPanel(ui);
		fill(ui);
		fill(panel);
		final UnitDetailsModel unit = new UnitDetailsModel();
		for (final int gold : new int[] { -1, 12500, 0 }) {
			this.frames.get("goldIcon").setVisible(false);
			unit.mineGold = gold;
			TestObjects.call(panel, "updateRankFoodAndGoldIcons", new Class<?>[] { UnitDetailsModel.class }, unit);
			assertEquals(gold >= 0, this.frames.get("goldIcon").isVisible());
			assertEquals(gold < 0 ? null : Integer.toString(gold),
					((SilentText) this.frames.get("goldInfoPanelIconValue")).shown);
		}
	}
}
