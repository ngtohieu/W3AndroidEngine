package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Gdx2DPixmap;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.Extrapolator;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;

/** The heroes on the minimap by the colours of their players, or by their side where the player asked for that. */
class HeroMinimapColorsTest {
	private static final int OWN = 0;
	private static final int ALLY = 1;
	private static final int ENEMY = 2;
	private static final int CREEPS = 12;
	private static final int CRITTERS = 15;
	private static final String WHITE = "1.0 1.0 1.0";
	private static final String GREEN = "0.0 1.0 0.0";
	private static final String RED = "1.0 0.0 0.0";

	private final Texture heroPicture = TestObjects.allocate(Texture.class);
	private final Texture dotPicture = TestObjects.allocate(Texture.class);
	private final List<RenderUnit> units = new ArrayList<>();
	private final SimFrame frame = new SimFrame();
	private final UiFrameState players = new UiFrameState();
	private final Marks batch = TestObjects.allocate(Marks.class);
	private final MeleeUIMinimap minimap = minimap();

	/** Keeps what the heroes' marks and the dots of the others are drawn with, in the units' order. */
	private static final class Marks extends SpriteBatch {
		private Texture hero;
		private Texture dot;
		private String color;
		private List<String> heroes;
		private List<String> dots;

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
			this.color = r + " " + g + " " + b;
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
			if (texture == this.hero) {
				this.heroes.add(this.color);
			}
			else if (texture == this.dot) {
				this.dots.add(this.color);
			}
		}
	}

	/** A unit the minimap asks for itself when the game has no frames. */
	private static class Asked extends CUnit {
		private boolean hero;
		private boolean heroHidden;
		private boolean withoutLife;
		private int player;

		private Asked() {
			super(0, 0, 0, 0, 1, null, 0, 0, 1, 0, 0, 0, 0, 0, null);
		}

		@Override
		public boolean isHero() {
			return this.hero;
		}

		@Override
		public boolean isHideHeroMinimap() {
			return this.heroHidden;
		}

		@Override
		public boolean isMadeWithoutLife() {
			return this.withoutLife;
		}

		@Override
		public boolean isHideMinimapIcon() {
			return false;
		}

		@Override
		public int getPlayerIndex() {
			return this.player;
		}

		@Override
		public int getFakePlayerIndex() {
			return this.player;
		}
	}

	private static final class Player extends CPlayer {
		private int color;

		private Player() {
			super(null, null, null, null);
		}

		@Override
		public int getColor() {
			return this.color;
		}

		@Override
		public boolean hasAlliance(final int otherPlayer, final CAllianceType alliance) {
			return false;
		}
	}

	private MeleeUIMinimap minimap() {
		final Texture other = TestObjects.allocate(Texture.class);
		final Texture[] teams = new Texture[16];
		Arrays.fill(teams, this.dotPicture);
		final MeleeUIMinimap minimap = new MeleeUIMinimap(new Rectangle(0, 0, 200, 200),
				new Rectangle(-1024, -1024, 2048, 2048), other, teams,
				new Texture[] { other, other, this.heroPicture, other, other, this.dotPicture });
		TestObjects.set(minimap, "lineTexture", other);
		final Gdx2DPixmap pixels = TestObjects.allocate(Gdx2DPixmap.class);
		TestObjects.set(pixels, "width", 16);
		TestObjects.set(pixels, "height", 16);
		final Pixmap fog = TestObjects.allocate(Pixmap.class);
		TestObjects.set(fog, "pixmap", pixels);
		TestObjects.set(minimap, "fogPixmap", fog);
		TestObjects.set(minimap, "fogTexture", other);
		TestObjects.set(minimap, "fogRefreshedMillis", Long.MAX_VALUE / 2);
		return minimap;
	}

	private void add(final int player, final int shownColor, final boolean hero) {
		final int handle = this.units.size() + 1;
		final Asked unit = TestObjects.allocate(Asked.class);
		TestObjects.set(unit, "handleId", handle);
		unit.hero = hero;
		unit.player = player;
		TestObjects.set(unit, "life", 1f);
		final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(peer, "simulationUnit", unit);
		TestObjects.set(peer, "handleId", handle);
		TestObjects.set(peer, "pose", new Extrapolator.UnitPose());
		TestObjects.set(peer, "location", new float[3]);
		TestObjects.set(peer, "frameMode", true);
		peer.playerIndex = shownColor;
		this.units.add(peer);
		final UnitFrameState state = this.frame.units;
		final int row = state.addRow();
		state.handle[row] = handle;
		state.serial[row] = 0;
		state.flags[row] = UnitFrameState.VISIBLE_TO_LOCAL | (hero ? UnitFrameState.HERO : 0);
		state.owner[row] = player;
		state.teamPlayer[row] = player;
		state.playerColor[row] = colorOf(player);
	}

	/** The players' colours are not their numbers. */
	private static int colorOf(final int player) {
		return (player + 3) % 12;
	}

	private void draw() throws IOException {
		draw(true);
	}

	private void draw(final boolean fromFrames) throws IOException {
		this.batch.hero = this.heroPicture;
		this.batch.dot = this.dotPicture;
		this.batch.heroes = new ArrayList<>();
		this.batch.dots = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			this.players.playerColor[i] = colorOf(i);
		}
		this.players.alliancePassive[OWN] = (1 << OWN) | (1 << ALLY) | (1 << CRITTERS);
		this.players.neutralAggressiveMask = 1 << CREEPS;
		this.players.playersWritten = true;
		final UiFrameSource source = new UiFrameSource(null);
		source.present(this.players);
		final PresentationClock clock = (PresentationClock) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { PresentationClock.class },
				(proxy, method, args) -> "frameBefore".equals(method.getName()) ? this.frame : null);
		this.minimap.setFrameSource(() -> fromFrames ? clock : null, () -> source);
		final War3MapWpm ground = new War3MapWpm(null);
		ground.getSize()[0] = 64;
		ground.getSize()[1] = 64;
		ground.setPathing(new short[64 * 64]);
		final PathingGrid pathing = new PathingGrid(ground, new float[] { -1024, -1024 });
		final List<CPlayer> gamePlayers = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final Player player = TestObjects.allocate(Player.class);
			player.color = colorOf(i);
			gamePlayers.add(player);
		}
		final CPlayer player = gamePlayers.get(OWN);
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "players", gamePlayers);
		this.minimap.render(game, this.batch, this.units, Collections.emptyList(), pathing,
				new CPlayerFogOfWar(pathing), player);
	}

	private static String playerColor(final int player) {
		final int rgba = MeleeChat.playerTextColorRgba(colorOf(player));
		return (((rgba >>> 24) & 0xFF) / 255f) + " " + (((rgba >>> 16) & 0xFF) / 255f) + " "
				+ (((rgba >>> 8) & 0xFF) / 255f);
	}

	private void everyone() {
		for (final int player : new int[] { OWN, ALLY, ENEMY, CREEPS, CRITTERS }) {
			add(player, colorOf(player), true);
		}
		for (final int player : new int[] { OWN, ALLY, ENEMY }) {
			add(player, colorOf(player), false);
		}
	}

	@Test
	void theHeroesTakeTheChoiceAtOnceAndNobodyElseDoes() throws IOException {
		try (OwnOptions options = new OwnOptions()) {
			everyone();
			draw();
			final List<String> ofPlayers = Arrays.asList(WHITE, playerColor(ALLY), playerColor(ENEMY),
					playerColor(CREEPS), playerColor(CRITTERS));
			assertEquals(ofPlayers, this.batch.heroes);
			final List<String> others = this.batch.dots;
			assertEquals(3, others.size());

			GameOptions.get().setHeroMinimapColors(LauncherOptions.HERO_COLORS_BY_SIDE);
			draw();
			assertEquals(Arrays.asList(WHITE, GREEN, RED, RED, playerColor(CRITTERS)), this.batch.heroes);
			assertEquals(others, this.batch.dots);

			GameOptions.get().setHeroMinimapColors(LauncherOptions.HERO_COLORS_OF_PLAYERS);
			draw();
			assertEquals(ofPlayers, this.batch.heroes);
		}
	}

	@Test
	void aHeroTheMapGaveAnotherColorStaysAsItWas() throws IOException {
		try (OwnOptions options = new OwnOptions()) {
			add(ENEMY, colorOf(ENEMY) + 1, true);
			draw();
			final List<String> before = this.batch.heroes;
			GameOptions.get().setHeroMinimapColors(LauncherOptions.HERO_COLORS_BY_SIDE);
			draw();
			assertEquals(before, this.batch.heroes);
		}
	}

	@Test
	void whoOnlyWatchesHasNoSide() throws IOException {
		try (OwnOptions options = new OwnOptions()) {
			everyone();
			this.minimap.setObserverView(true);
			draw();
			final List<String> before = this.batch.heroes;
			GameOptions.get().setHeroMinimapColors(LauncherOptions.HERO_COLORS_BY_SIDE);
			draw();
			assertEquals(before, this.batch.heroes);
		}
	}

	/** The hero whose data hides it on the minimap (uhhm) is a unit there, whichever way the minimap is told of it. */
	@Test
	void aHeroHiddenOnTheMinimapHasTheDotOfAUnit() throws IOException {
		try (OwnOptions options = new OwnOptions()) {
			this.minimap.setObserverView(true);
			add(ENEMY, colorOf(ENEMY), true);
			add(ALLY, colorOf(ALLY), true);
			((Asked) this.units.get(1).getSimulationUnit()).heroHidden = true;
			this.frame.units.flags[1] |= UnitFrameState.HIDE_HERO_MINIMAP;
			for (final boolean fromFrames : new boolean[] { true, false }) {
				draw(fromFrames);
				assertEquals(Collections.singletonList(playerColor(ENEMY)), this.batch.heroes, "from frames " + fromFrames);
				assertEquals(1, this.batch.dots.size(), "from frames " + fromFrames);
			}
		}
	}

	/** One whose data give it no life stands there and is on the minimap; a dead one is not. */
	@Test
	void aUnitMadeWithoutLifeIsOnTheMinimap() throws IOException {
		try (OwnOptions options = new OwnOptions()) {
			this.minimap.setObserverView(true);
			add(ENEMY, colorOf(ENEMY), false);
			add(ENEMY, colorOf(ENEMY), false);
			for (final RenderUnit unit : this.units) {
				TestObjects.set(unit.getSimulationUnit(), "life", 0f);
			}
			((Asked) this.units.get(0).getSimulationUnit()).withoutLife = true;
			this.frame.units.flags[1] |= UnitFrameState.DEAD;
			for (final boolean fromFrames : new boolean[] { true, false }) {
				draw(fromFrames);
				assertEquals(1, this.batch.dots.size(), "from frames " + fromFrames);
			}
		}
	}
}
