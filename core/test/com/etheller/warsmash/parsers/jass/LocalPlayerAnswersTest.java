package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SoundLabelInfo;

/**
 * What scripts read on the machine of a player who has keys of their own, an interface of another race and a graphics
 * package: what the other players read. The player still sees their own.
 */
class LocalPlayerAnswersTest {
	private static final IntegerJassValue ABILITY = IntegerJassValue
			.of(War3ID.fromString(LocalPlayerWorld.ABILITY).getValue());
	private static final IntegerJassValue FIRST_LEVEL = IntegerJassValue.of(0);

	@TempDir
	File temp;

	private LocalPlayerWorld player;

	@BeforeEach
	void setUp() throws Exception {
		this.player = new LocalPlayerWorld(this.temp, true, "English");
		this.player.enter();
	}

	@AfterEach
	void tearDown() {
		this.player.close();
	}

	private String text(final String name, final JassValue... arguments) {
		return this.player.call(name, arguments).visit(StringJassValueVisitor.getInstance());
	}

	private double real(final String name, final JassValue... arguments) {
		return this.player.call(name, arguments).visit(RealJassValueVisitor.getInstance());
	}

	private HandleJassValue handle(final Object object) {
		return new HandleJassValue(this.player.world.program.getGlobalScope().getHandleType("handle"), object);
	}

	private static StringJassValue string(final String text) {
		return new StringJassValue(text);
	}

	private IconUI shown() {
		return this.player.abilityDataUI.getUI(War3ID.fromString(LocalPlayerWorld.ABILITY)).getOnIconUI(0);
	}

	@Test
	void theTextsAndIconOfAnAbilityAreThoseOfTheObjectData() {
		assertEquals("English tip (|cffffcc00D|r)", text("BlzGetAbilityTooltip", ABILITY, FIRST_LEVEL));
		assertEquals("English stop (|cffffcc00D|r)", text("BlzGetAbilityActivatedTooltip", ABILITY, FIRST_LEVEL));
		assertEquals("English learn (|cffffcc00D|r) - [|cffffcc00Level %d|r]",
				text("BlzGetAbilityResearchTooltip", ABILITY, FIRST_LEVEL));
		assertEquals("English text", text("BlzGetAbilityExtendedTooltip", ABILITY, FIRST_LEVEL));
		assertEquals("RaceIcon", text("BlzGetAbilityIcon", ABILITY));
		assertEquals("RaceIcon", text("BlzGetAbilityActivatedIcon", ABILITY));
	}

	@Test
	void thePlayerSeesTheirOwnKeyAndIconUntilAScriptSetsThem() {
		assertEquals('J', shown().getHotkey());
		assertEquals("English tip (|cffffcc00J|r)", shown().getToolTip());
		assertEquals("hd.blp", shown().getIconPath());
		this.player.call("BlzSetAbilityTooltip", ABILITY, string("Mine"), FIRST_LEVEL);
		this.player.call("BlzSetAbilityIcon", ABILITY, string("mine.blp"));
		assertEquals("Mine", shown().getToolTip());
		assertEquals("mine.blp", shown().getIconPath());
		assertEquals("Mine", text("BlzGetAbilityTooltip", ABILITY, FIRST_LEVEL));
		assertEquals("mine.blp", text("BlzGetAbilityIcon", ABILITY));
	}

	/** A script may put back what it read. */
	@Test
	void aTitleAScriptAddsToKeepsThePlayersKey() {
		this.player.call("BlzSetAbilityTooltip", ABILITY,
				string(text("BlzGetAbilityTooltip", ABILITY, FIRST_LEVEL) + " more"), FIRST_LEVEL);
		assertEquals("English tip (|cffffcc00J|r) more", shown().getToolTip());
		assertEquals("English tip (|cffffcc00D|r) more", text("BlzGetAbilityTooltip", ABILITY, FIRST_LEVEL));
	}

	@Test
	void anIconNamedByTheSkinIsShownInThePlayersSkinAndReadByItsName() {
		this.player.call("BlzSetAbilityIcon", ABILITY, string("RaceIcon"));
		assertEquals("orc.blp", shown().getIconPath());
		assertEquals("RaceIcon", text("BlzGetAbilityIcon", ABILITY));
	}

	@Test
	void theTextsAndIconOfAnItemAreThoseOfTheObjectData() {
		final CItem item = this.player.world.game.createItem(War3ID.fromString("xi01"), 1500, 1100);
		assertEquals("English tip (|cffffcc00D|r)", text("BlzGetItemTooltip", handle(item)));
		assertEquals("RaceIcon", text("BlzGetItemIconPath", handle(item)));
	}

	@Test
	void aButtonMadeByAScriptTellsTheTitleAndKeyOfTheObjectData() {
		final JassValue button = this.player.call("CreateOrderButton", handle(null), IntegerJassValue.of(852000));
		this.player.call("SetOrderButtonByIconUI", button, this.player.call("GetAbilityOnIconUI", ABILITY, FIRST_LEVEL));
		assertEquals("English tip (|cffffcc00D|r)", text("GetOrderButtonToolTip", button));
		assertEquals("D", text("GetOrderButtonHotKey", button));
	}

	@Test
	void theFieldsOfAbilitiesAreThoseOfTheDataEveryPlayerHas() {
		final CAbility ability = this.player.world.game.getAbilityData()
				.createAbility(War3ID.fromString(LocalPlayerWorld.ABILITY), 1);
		assertEquals("a0", text("BlzGetAbilityStringField", handle(ability),
				handle(new ConvertedConstant("abilitystringfield", War3ID.fromString(LocalPlayerWorld.FIELD).getValue()))));
	}

	@Test
	void theServersClockIsTheGames() {
		assertEquals(LocalPlayerWorld.START,
				this.player.call("JNServerUnixTime").visit(IntegerJassValueVisitor.getInstance()).intValue());
		assertEquals("2001-09-09 02:46:40", text("JNServerTime"));
		for (int i = 0; i < 40; i++) {
			this.player.world.game.update();
		}
		assertEquals("2001-09-09 02:46:42", text("JNServerTime"));
	}

	@Test
	void anAnimationRunsAsLongAsThatOfTheModelEveryPlayerHas() {
		final CUnit unit = this.player.world.game.createUnit(War3ID.fromString("x001"), 0, 1500, 1024, 90);
		assertEquals(1.0, real("BlzGetUnitAnimationDuration", handle(unit), string("stand")), 1e-6);
		assertEquals(2.0, real("BlzGetUnitAnimationDuration", handle(unit), string("walk")), 1e-6);
		assertEquals(2.0, real("BlzGetUnitAnimationDurationByIndex", handle(unit), IntegerJassValue.of(1)), 1e-6);
		assertEquals(0.0, real("BlzGetUnitAnimationDurationByIndex", handle(unit), IntegerJassValue.of(3)), 1e-6);
	}

	@Test
	void theScaleOfAnEffectIsTheOneTheScriptGaveIt() {
		final JassValue effect = this.player.call("AddSpecialEffect", string("missing.mdl"), RealJassValue.of(1),
				RealJassValue.of(2));
		assertEquals(1.0, real("BlzGetSpecialEffectScale", effect), 1e-6);
		this.player.call("BlzSetSpecialEffectScale", effect, RealJassValue.of(2.5));
		assertEquals(2.5, real("BlzGetSpecialEffectScale", effect), 1e-6);
		this.player.call("BlzSetSpecialEffectMatrixScale", effect, RealJassValue.of(3), RealJassValue.of(1),
				RealJassValue.of(1));
		assertEquals(3.0, real("BlzGetSpecialEffectScale", effect), 1e-6);
		this.player.call("BlzResetSpecialEffectMatrix", effect);
		assertEquals(1.0, real("BlzGetSpecialEffectScale", effect), 1e-6);
		assertEquals(0.0, real("BlzGetSpecialEffectScale", handle(null)), 1e-6);
	}

	/** The graphics package has another length for the first file and one more file. */
	@Test
	void theSoundsOfALabelAreAsLongAsThoseEveryPlayerHas() {
		final SoundLabelInfo info = this.player.world.viewer.getSoundLabelInfo(LocalPlayerWorld.SHARED);
		assertEquals(2, info.getFileCount());
		assertEquals(1f, info.getDuration(0));
		assertEquals(3f, info.getDuration(1));
	}

	private Object made(final JassValue value) {
		return value.visit(ObjectJassValueVisitor.getInstance());
	}

	private JassValue lightning(final String type) {
		return this.player.call("AddLightning", string(type), BooleanJassValue.FALSE, RealJassValue.of(0),
				RealJassValue.of(0), RealJassValue.of(9), RealJassValue.of(9));
	}

	@Test
	void whatOnlyTheGraphicsPackageHasIsNotThereForScripts() {
		assertEquals(null, made(lightning(LocalPlayerWorld.PACKAGE_ONLY)));
		assertEquals("PendingLightning", made(lightning(LocalPlayerWorld.SHARED)).getClass().getSimpleName());
		final HandleJassValue where = handle(new Rectangle(0, 0, 500, 500));
		assertEquals(made(this.player.call("AddWeatherEffect", where, IntegerJassValue.of(War3ID.fromString("none").getValue()))),
				made(this.player.call("AddWeatherEffect", where, IntegerJassValue.of(War3ID.fromString("HDhr").getValue()))));
		assertEquals(false, this.player.call("BlzChangeMinimapTerrainTex", string(LocalPlayerWorld.PACKAGE_ONLY))
				.visit(BooleanJassValueVisitor.getInstance()));
		assertEquals(true, this.player.call("BlzChangeMinimapTerrainTex", string(LocalPlayerWorld.SHARED))
				.visit(BooleanJassValueVisitor.getInstance()));
	}
}
