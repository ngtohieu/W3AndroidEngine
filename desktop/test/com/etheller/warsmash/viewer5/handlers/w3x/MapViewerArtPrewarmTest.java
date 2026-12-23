package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.EffectAttachmentUIMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * The icons of what the player's units can make are on the graphics card before anything shows them, read and decoded
 * on another thread.
 */
class MapViewerArtPrewarmTest {
	private static final War3ID WORKER = War3ID.fromString("hpea");
	private static final War3ID HALL = War3ID.fromString("htow");
	private static final War3ID HERO = War3ID.fromString("Hamg");
	private static final War3ID ENEMY = War3ID.fromString("ogru");
	private static final War3ID BLIZZARD = War3ID.fromString("AHbz");

	private final Map<String, byte[]> files = new HashMap<>();
	private final Map<String, Thread> opened = new ConcurrentHashMap<>();
	private final Map<String, Element> rows = new HashMap<>();
	private final Map<War3ID, UnitIconUI> unitIcons = new HashMap<>();
	/** For each lightning's texture loaded whether it was to be decoded off this thread. */
	private final List<Boolean> lightnings = new ArrayList<>();
	private final List<String> missing = new ArrayList<>();
	private GL20 gl20Before;
	private GL30 gl30Before;
	private GL20 glBefore;
	private Graphics graphicsBefore;
	private int uploads;
	private DataSource data;
	private GameUI gameUI;
	private War3MapViewer viewer;
	private AbilityDataUI icons;

	@BeforeEach
	void setUp() {
		GdxNativesLoader.load();
		this.glBefore = Gdx.gl;
		this.graphicsBefore = Gdx.graphics;
		this.gl20Before = Gdx.gl20;
		this.gl30Before = Gdx.gl30;
		Gdx.gl30 = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> {
					if ("glTexImage2D".equals(method.getName())) {
						this.uploads++;
					}
					return method.getReturnType() == int.class ? (Object) 1 : null;
				});
		Gdx.gl20 = Gdx.gl30;
		Gdx.gl = Gdx.gl30;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
				new Class<?>[] { Graphics.class },
				(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false : null);
		this.data = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "has":
						return this.files.containsKey(key((String) args[0]));
					case "findFirst":
						for (final String path : (String[]) args[0]) {
							if (this.files.containsKey(key(path))) {
								return path;
							}
						}
						return null;
					case "getResourceAsStream":
						return stream((String) args[0]);
					case "opener": {
						final String path = (String) args[0];
						return this.files.containsKey(key(path)) ? (IndependentStream.Opener) () -> stream(path) : null;
					}
					default:
						throw new UnsupportedOperationException(method.getName());
					}
				});
		this.gameUI = Allocated.allocate(GameUI.class);
		Allocated.set(this.gameUI, "dataSource", this.data);
		Allocated.set(this.gameUI, "pathToTexture", new HashMap<>());
		Allocated.set(this.gameUI, "fileToTexture", new HashMap<>());
		Allocated.set(this.gameUI, "missingTextures", new HashMap<>());

		this.icons = Allocated.allocate(AbilityDataUI.class);
		Allocated.set(this.icons, "rawcodeToUnitUI", this.unitIcons);
		Allocated.set(this.icons, "rawcodeToUpgradeUI", new HashMap<>());
		Allocated.set(this.icons, "rawcodeToItemUI", new HashMap<>());
		Allocated.set(this.icons, "unbuiltAbilityAliases", new HashMap<>());
		final IconUI blizzard = icon("BTNBlizzard");
		final Map<War3ID, AbilityUI> abilities = new ConcurrentHashMap<>();
		abilities.put(BLIZZARD,
				new AbilityUI(icon("BTNLearnBlizzard"), Collections.singletonList(blizzard),
						Collections.singletonList(blizzard), Collections.emptyList(), Collections.emptyList(),
						Collections.emptyList(), Collections.emptyList(), Collections.emptyList(),
						Collections.singletonList(
								new EffectAttachmentUIMissile("Spells\\Shard.mdl", Collections.emptyList(), 0, 0, false)),
						Collections.singletonList("CLPB"), "", "", true));
		Allocated.set(this.icons, "rawcodeToUI", abilities);

		type(WORKER, "BTNPeasant").setField("Builds", "htow");
		type(HALL, "BTNTownHall").setField("Trains", "hpea");
		this.rows.get("htow").setField("Trains", "Hamg", 1);
		type(HERO, "BTNArchmage").setField("heroAbilList", "AHbz");
		this.rows.get("Hamg").setField("Missileart", "Missiles\\Bolt.mdl");
		type(ENEMY, "BTNGrunt").setField("Missileart", "Missiles\\Axe.mdl");

		this.viewer = Allocated.allocate(War3MapViewer.class);
		this.viewer.fastForwardTarget = -1;
		this.viewer.lightningTypeToModel = new HashMap<>();
		this.viewer.dataSource = this.data;
		Allocated.set(this.viewer, "abilityDataUI", this.icons);
		final ObjectData units = (ObjectData) Proxy.newProxyInstance(ObjectData.class.getClassLoader(),
				new Class<?>[] { ObjectData.class },
				(proxy, method, args) -> args[0] == null ? null : this.rows.get(args[0].toString()));
		this.viewer.allObjectData = new Warcraft3MapRuntimeObjectData(units, null, null, null, null, null, null, null,
				null);
		final CSimulation simulation = Allocated.allocate(CSimulation.class);
		Allocated.set(simulation, "units", new ArrayList<>(Arrays.asList(unit(ENEMY, 1), unit(WORKER, 0))));
		Allocated.set(simulation, "gameTurnTick", 5);
		this.viewer.simulation = simulation;
	}

	@AfterEach
	void tearDown() {
		ImageUtils.dropPrefetched();
		Gdx.gl = this.glBefore;
		Gdx.graphics = this.graphicsBefore;
		Gdx.gl20 = this.gl20Before;
		Gdx.gl30 = this.gl30Before;
	}

	private static String key(final String path) {
		return path.replace('/', '\\').toLowerCase(Locale.ROOT);
	}

	private ByteArrayInputStream stream(final String path) {
		final byte[] file = this.files.get(key(path));
		if (file == null) {
			this.missing.add(path);
			return null;
		}
		this.opened.put(key(path), Thread.currentThread());
		return new ByteArrayInputStream(file);
	}

	private IconUI icon(final String name) {
		return new IconUI(texture("Icons\\" + name), texture("Icons\\DIS" + name), 0, 0, "", "", 'A');
	}

	private IconTexture texture(final String path) {
		this.files.put(key(path + ".blp"), blp(64));
		return new IconTexture(this.gameUI, path + ".blp");
	}

	private Element type(final War3ID typeId, final String iconName) {
		this.unitIcons.put(typeId, new UnitIconUI(texture("Icons\\" + iconName), texture("Icons\\DIS" + iconName), 0, 0,
				"", "", 'A', "", ""));
		final Element row = new Element(typeId.asStringValue(), null) {
			// the game's rows answer a field they do not have with an empty list
			@Override
			public List<String> getFieldAsList(final String field) {
				return hasField(field) ? super.getFieldAsList(field) : Collections.emptyList();
			}
		};
		this.rows.put(typeId.asStringValue(), row);
		return row;
	}

	private static CUnit unit(final War3ID typeId, final int playerIndex) {
		final CUnit unit = Allocated.allocate(CUnit.class);
		Allocated.set(unit, "typeId", typeId);
		Allocated.set(unit, "playerIndex", playerIndex);
		return unit;
	}

	/** A BLP1 of one colour with a palette. */
	private static byte[] blp(final int size) {
		final ByteBuffer b = ByteBuffer.allocate(156 + 1024 + (size * size)).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(0, 0x31504C42);
		b.putInt(4, 1);
		b.putInt(12, size);
		b.putInt(16, size);
		b.putInt(28, 156 + 1024);
		b.putInt(92, size * size);
		return b.array();
	}

	private Collection<?> queue(final MapViewerArtPrewarm art, final String name) {
		return (Collection<?>) Allocated.get(art, name);
	}

	@Test
	void iconsOfWhatThePlayerCanMakeAreUploadedBeforeTheyAreShown() throws InterruptedException {
		final MapViewerArtPrewarm art = new MapViewerArtPrewarm();
		int most = 0;
		for (int i = 0; (i < 2000) && (this.uploads < 10); i++) {
			final int before = this.uploads;
			art.update(this.viewer, false);
			most = Math.max(most, this.uploads - before);
			Thread.sleep(1);
		}
		assertEquals(10, this.uploads, "worker, hall, hero, spell and its learning, each with the disabled form");
		assertEquals(1, most, "one a frame");
		for (final Thread reader : this.opened.values()) {
			assertFalse(reader == Thread.currentThread(), "no file is read on the thread that draws");
		}
		assertFalse(this.opened.containsKey("icons\\btngrunt.blp"), "the enemy's units have no buttons for the player");
		assertNotNull(this.unitIcons.get(HERO).getIcon());
		assertNotNull(this.icons.getUI(BLIZZARD).getLearnIconUI().getIconDisabled());
		assertEquals(10, this.uploads);
		assertTrue(this.missing.isEmpty());
	}

	@Test
	void theMissilesOfAttacksAndAbilitiesAreFoundThePlayersFirst() {
		final MapViewerArtPrewarm art = new MapViewerArtPrewarm();
		for (int i = 0; i < 10; i++) {
			art.update(this.viewer, false);
		}
		assertEquals("[Missiles\\Bolt.mdl, Spells\\Shard.mdl, Missiles\\Axe.mdl]",
				queue(art, "missiles").toString());
	}

	/** A viewer whose models only leave their names. */
	private static class ModelViewer extends War3MapViewer {
		private List<String> loaded;
		private boolean room;
		private boolean broken;

		private ModelViewer() throws Exception {
			super(null, null, null, null);
		}

		@Override
		public boolean hasPendingModels() {
			return false;
		}

		@Override
		public boolean hasTextureRoom() {
			return this.room;
		}

		@Override
		public long getTextureBytes() {
			return 0;
		}

		@Override
		public MdxModel loadWaitingModelMdx(final String path) {
			this.loaded.add(path);
			if (this.broken) {
				throw new IllegalStateException("no model");
			}
			return null;
		}
	}

	private ModelViewer modelViewer() {
		final ModelViewer models = Allocated.allocate(ModelViewer.class);
		models.loaded = new ArrayList<>();
		models.room = true;
		models.fastForwardTarget = -1;
		models.dataSource = this.data;
		models.allObjectData = this.viewer.allObjectData;
		models.simulation = this.viewer.simulation;
		Allocated.set(models, "abilityDataUI", this.icons);
		for (final String model : new String[] { "Missiles\\Bolt", "Missiles\\Axe", "Spells\\Shard" }) {
			this.files.put(key(model + ".mdx"), new byte[1]);
		}
		models.lightningTypeToModel = new HashMap<>();
		models.lightningTypeToModel.put("CLPB", new LightningEffectModel(null, null, null, null, null, "CLPB", "", 0, 0,
				null, 0, 0, 0, 0) {
			@Override
			public void loadTexture() {
				MapViewerArtPrewarmTest.this.lightnings.add(models.setDeferTextureLoads(true));
			}
		});
		return models;
	}

	@Test
	void theTextureOfALightningIsLoadedBeforeItsFirstCast() {
		run(new MapViewerArtPrewarm(), modelViewer(), 100);
		assertEquals("[true]", this.lightnings.toString(), "once, and decoded off this thread");
	}

	private static void run(final MapViewerArtPrewarm art, final War3MapViewer viewer, final int frames) {
		for (int i = 0; i < frames; i++) {
			art.update(viewer, true);
		}
	}

	@Test
	void modelsWaitForRoomInsteadOfBeingGivenUp() {
		final ModelViewer models = modelViewer();
		models.room = false;
		final MapViewerArtPrewarm art = new MapViewerArtPrewarm();
		run(art, models, 100);
		assertTrue(models.loaded.isEmpty());
		models.room = true;
		run(art, models, 100);
		assertEquals("[Missiles\\Bolt.mdl, Spells\\Shard.mdl, Missiles\\Axe.mdl]", models.loaded.toString());
	}

	@Test
	void nothingIsPreparedAfterAMemoryWarning() throws InterruptedException {
		final ModelViewer models = modelViewer();
		final MapViewerArtPrewarm art = new MapViewerArtPrewarm();
		run(art, models, 2);
		art.stop();
		ImageUtils.dropPrefetched();
		final int uploaded = this.uploads;
		final int loaded = models.loaded.size();
		for (int i = 0; i < 100; i++) {
			run(art, models, 1);
			Thread.sleep(1);
		}
		assertEquals(uploaded, this.uploads);
		assertEquals(loaded, models.loaded.size());
	}

	@Test
	void aModelThatCannotBeOpenedLeavesTheGameRunning() {
		final ModelViewer models = modelViewer();
		models.broken = true;
		run(new MapViewerArtPrewarm(), models, 100);
		assertEquals(3, models.loaded.size(), "each once");
	}

	@Test
	void preparingEndsBeforeIdleModelsAreLetGo() {
		assertTrue(MapViewerArtPrewarm.heapHasRoom(499, 1000));
		assertFalse(MapViewerArtPrewarm.heapHasRoom(500, 1000));
	}

	@Test
	void whatAGameLeftDecodedIsLetGoWithIt() throws InterruptedException {
		assertTrue(this.gameUI.prefetchTexture("Icons\\BTNPeasant.blp"));
		for (int i = 0; (i < 2000) && this.gameUI.isTexturePrefetching("Icons\\BTNPeasant.blp"); i++) {
			Thread.sleep(1);
		}
		assertTrue(this.gameUI.isTexturePrefetched("Icons\\BTNPeasant.blp"));
		this.gameUI.dropPrefetchedTextures();
		assertFalse(this.gameUI.isTexturePrefetched("Icons\\BTNPeasant.blp"));
	}

	/** Objects of the game without the data their constructors read. */
	private static final class Allocated {
		private static <T> T allocate(final Class<T> type) {
			try {
				final Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
				unsafe.setAccessible(true);
				return type.cast(((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type));
			}
			catch (final ReflectiveOperationException exc) {
				throw new IllegalStateException(exc);
			}
		}

		private static Field field(final Object object, final String name) throws ReflectiveOperationException {
			for (Class<?> type = object.getClass(); type != null; type = type.getSuperclass()) {
				for (final Field field : type.getDeclaredFields()) {
					if (field.getName().equals(name)) {
						field.setAccessible(true);
						return field;
					}
				}
			}
			throw new NoSuchFieldException(name);
		}

		private static void set(final Object object, final String name, final Object value) {
			try {
				field(object, name).set(object, value);
			}
			catch (final ReflectiveOperationException exc) {
				throw new IllegalStateException(exc);
			}
		}

		private static Object get(final Object object, final String name) {
			try {
				return field(object, name).get(object);
			}
			catch (final ReflectiveOperationException exc) {
				throw new IllegalStateException(exc);
			}
		}
	}
}
