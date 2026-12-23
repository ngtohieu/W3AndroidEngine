package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.keeper.CAbilityTranquility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/** Which words of an ability's target list let its caster be the target. */
class CasterTargetWordsTest {
	private static final int PLAYERS = 6;

	private CSimulation game;
	private CUnit caster;
	private CUnit other;

	@BeforeEach
	void setUp() {
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < PLAYERS; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[PLAYERS];
			for (int j = 0; j < PLAYERS; j++) {
				alliances[j] = i == j ? EnumSet.complementOf(
						EnumSet.of(CAllianceType.RESCUABLE, CAllianceType.SHARED_VISION_FORCED))
						: EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "id", i);
			TestObjects.set(player, "alliances", alliances);
			players.add(player);
		}
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "players", players);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "daytime", true);
		this.caster = unit();
		this.other = unit();
	}

	private static CUnit unit() {
		return new CUnit(1, 0, 0f, 0f, 100f, War3ID.fromString("hfoo"), 0f, 0f, 100, 0f, 0,
				270, 522, 0, type());
	}

	private static CUnit hero() {
		return new CUnit(1, 0, 0f, 0f, 100f, War3ID.fromString("Hpal"), 0f, 0f, 100, 0f, 0,
				270, 522, 0, type()) {
			@Override
			public CAbilityHero getHeroData() {
				return TestObjects.allocate(CAbilityHero.class);
			}
		};
	}

	private static CUnitType type() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "sightRadiusDay", 1400);
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		return type;
	}

	private void assertTarget(final boolean expected, final CUnit target, final String words) {
		final BooleanAbilityTargetCheckReceiver<CWidget> receiver = BooleanAbilityTargetCheckReceiver
				.<CWidget>getInstance().reset();
		assertEquals(expected, target.canBeTargetedBy(this.game, this.caster, CTargetType.parseTargetTypeSet(words),
				receiver), words);
	}

	@Test
	void onlySelfLetsTheCasterPass() {
		for (final String words : new String[] { "allies,friend,player", "friend,enemy,neutral", "player", "friend",
				"enemy", "neutral", "allies", "enemy,neutral", "ground,player,vuln,invu", "ground,notself" }) {
			assertTarget(false, this.caster, words);
		}
		for (final String words : new String[] { "friend,self", "self", "player,self", "allies,self", "enemy,self",
				"neutral,self", "ground,enemy,neutral,self", "self,player,allies,friend,neutral,enemy" }) {
			assertTarget(true, this.caster, words);
		}
	}

	@Test
	void aSetWithoutAnOwnerTakesTheCaster() {
		assertTarget(true, this.caster, "ground,air,organic");
		assertTarget(true, this.caster, "_");
	}

	@Test
	void anotherOwnUnitIsNamedByPlayer() {
		assertTarget(true, this.other, "player");
		assertTarget(true, this.other, "allies,friend,player");
		assertTarget(false, this.other, "self");
		assertTarget(false, this.other, "enemy");
	}

	@Test
	void theRefusalSaysThatItIsTheCaster() {
		final String[] error = new String[1];
		this.caster.canBeTargetedBy(this.game, this.caster, CTargetType.parseTargetTypeSet("player"),
				new AbilityTargetCheckReceiver<CWidget>() {
					@Override
					public void targetOk(final CWidget target) {
					}

					@Override
					public void notAnActiveAbility() {
					}

					@Override
					public void orderIdNotAccepted() {
					}

					@Override
					public void targetCheckFailed(final String commandStringErrorKey) {
						error[0] = commandStringErrorKey;
					}
				});
		assertEquals(CommandStringErrorKeys.UNABLE_TO_TARGET_SELF, error[0]);
	}

	private void assertReached(final boolean expected, final CUnit target, final String words) {
		for (final CAreaTargetVisibility visibility : CAreaTargetVisibility.values()) {
			assertEquals(expected, target.canBeAreaTargetedBy(this.game, this.caster, visibility,
					CTargetType.parseTargetTypeSet(words)), words + " " + visibility);
		}
	}

	/** Not measured for auras and areas: "player" keeps the unit they start from, as "friend" alone does not. */
	@Test
	void anAreaTakesItsOwnUnitForPlayerToo() {
		for (final String words : new String[] { "player", "ground,player", "ground,player,vuln,invu",
				"allies,friend,player", "ground,friend,self", "self", "ground,air,organic", "_" }) {
			assertReached(true, this.caster, words);
		}
		for (final String words : new String[] { "friend", "friend,enemy,neutral", "enemy", "neutral", "allies",
				"ground,player,notself" }) {
			assertReached(false, this.caster, words);
		}
		assertReached(true, this.other, "ground,player");
		assertReached(false, this.other, "self");
		this.caster = hero();
		assertReached(true, this.caster, "hero,player");
		assertReached(false, this.other, "hero,player");
		assertTarget(false, this.caster, "hero,player");
	}

	private void placeUnits() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(-1024, -1024, 2048, 2048), 64f);
		collision.addUnit(this.caster);
		collision.addUnit(this.other);
		TestObjects.set(this.game, "worldCollision", collision);
	}

	@Test
	void tranquilityForPlayerUnitsHealsItsCaster() throws ReflectiveOperationException {
		placeUnits();
		final CAbilityTranquility tranquility = new CAbilityTranquility(1, War3ID.fromString("AEtq"));
		tranquility.setTargetsAllowed(CTargetType.parseTargetTypeSet("ground,player"));
		TestObjects.set(tranquility, "areaOfEffect", 900f);
		TestObjects.set(this.caster, "life", 50f);
		TestObjects.set(this.other, "life", 50f);
		final Method heal = CAbilityTranquility.class.getDeclaredMethod("healAround", CSimulation.class, CUnit.class,
				float.class);
		heal.setAccessible(true);
		heal.invoke(tranquility, this.game, this.caster, 10f);
		assertEquals(60f, this.other.getLife());
		assertEquals(60f, this.caster.getLife());
	}
}
