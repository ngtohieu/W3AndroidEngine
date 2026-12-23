package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;

/** The fog a loaded game shows is the fog the game keeps updating, not a copy that stays as it was saved. */
class CPlayerFogOfWarSaveTest {
	private static final class Rules implements SavedObjectGraph.Rules {
		@Override
		public String externalName(final Object object) {
			return null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return false;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return null;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	private static CPlayerFogOfWar fog() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = 64;
		wpm.getSize()[1] = 64;
		wpm.setPathing(new short[64 * 64]);
		return new CPlayerFogOfWar(new PathingGrid(wpm, new float[] { 0, 0 }));
	}

	private static CPlayerFogOfWar roundTrip(final CPlayerFogOfWar fog) throws IOException {
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), bodies);
			writer.writeRoot(fog);
		}
		final byte[] table = writer.finishTable();
		SavedObjectGraph.checkClassesMatch(table);
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			return (CPlayerFogOfWar) new SavedObjectGraph.Reader(new Rules(), table, bodies).readRoot();
		}
	}

	@Test
	void aLoadedFogKeepsItsCellsAndTheBufferFollowsLaterChanges() throws IOException {
		final CPlayerFogOfWar fog = fog();
		final CPlayerFogOfWar loaded = roundTrip(fog);
		assertEquals(fog.getFogOfWarBuffer().capacity(), loaded.getFogOfWarBuffer().capacity());
		assertEquals(-1, loaded.getFogOfWarBuffer().get(0));

		loaded.revealAll();
		assertEquals(0, loaded.getFogOfWarBuffer().get(0));
		assertEquals(0, loaded.getFogOfWarBuffer().get(loaded.getFogOfWarBuffer().capacity() - 1));
	}

	@Test
	void aBufferOfAnotherArrayIsWrappedAgain() throws Exception {
		final CPlayerFogOfWar fog = fog();
		final ByteBuffer before = fog.getFogOfWarBuffer();
		assertSame(before, fog.getFogOfWarBuffer());

		// Loading into the game that is running replaces the cells and leaves what it held about them.
		final Field cells = CPlayerFogOfWar.class.getDeclaredField("fogOfWar");
		cells.setAccessible(true);
		final byte[] replaced = new byte[before.capacity()];
		cells.set(fog, replaced);
		replaced[3] = 5;
		assertEquals(5, fog.getFogOfWarBuffer().get(3));
	}

	@Test
	void theExploredCellsComeBackAsSaved() throws IOException {
		final CPlayerFogOfWar fog = fog();
		final ByteBuffer cells = fog.getFogOfWarBuffer();
		for (int i = 0; i < cells.capacity(); i++) {
			// Visible, fogged and masked cells in a pattern, so a lost or reset mask shows.
			cells.put(i, (byte) ((i % 3) == 0 ? 0 : ((i % 3) == 1 ? 1 : -1)));
		}
		final CPlayerFogOfWar loaded = roundTrip(fog);
		for (int i = 0; i < cells.capacity(); i++) {
			assertEquals(cells.get(i), loaded.getFogOfWarBuffer().get(i), "cell " + i);
		}
	}

	/** As the game's rules treat a player's fog: named, and read into the fog the loading game already has. */
	private static final class InPlaceRules implements SavedObjectGraph.Rules {
		private final CPlayerFogOfWar target;

		InPlaceRules(final CPlayerFogOfWar target) {
			this.target = target;
		}

		@Override
		public String externalName(final Object object) {
			return object instanceof CPlayerFogOfWar ? "fog:0" : null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return object instanceof CPlayerFogOfWar;
		}

		@Override
		public boolean isDropped(final Object object) {
			return false;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return this.target;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}

	private static final String[] ADDED_BY_SPARSE_FOG = { "cellCount", "allCells", "detectedSinceUpdate", "ownVisible",
			"ownAllVisible" };

	private static CPlayerFogOfWar loadInto(final CPlayerFogOfWar target, final byte[] table, final byte[] bodies)
			throws IOException {
		try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bodies))) {
			return (CPlayerFogOfWar) new SavedObjectGraph.Reader(new InPlaceRules(target), table, in).readRoot();
		}
	}

	private static byte[][] save(final CPlayerFogOfWar fog) throws IOException {
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new InPlaceRules(fog), bodies);
			writer.writeRoot(fog);
		}
		return new byte[][] { writer.finishTable(), bodyBytes.toByteArray() };
	}

	private static CPlayerFogOfWar exploredSource() throws IOException {
		final CPlayerFogOfWar source = fog();
		final ByteBuffer cells = source.getFogOfWarBuffer();
		for (int i = 0; i < cells.capacity(); i++) {
			cells.put(i, (byte) ((i % 3) == 0 ? 0 : ((i % 3) == 1 ? 127 : -1)));
		}
		source.setDetecting(3, 3, com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState.VISIBLE,
				(byte) 1);
		return source;
	}

	@Test
	void theSavedFogReplacesTheFogOfTheGameThatLoadsIt() throws IOException {
		final CPlayerFogOfWar source = exploredSource();
		final byte[][] saved = save(source);
		final CPlayerFogOfWar target = fog();
		target.revealAll();
		final CPlayerFogOfWar loaded = loadInto(target, saved[0], saved[1]);
		assertSame(target, loaded);
		final ByteBuffer expected = source.getFogOfWarBuffer();
		for (int i = 0; i < expected.capacity(); i++) {
			assertEquals(expected.get(i), target.getFogOfWarBuffer().get(i), "cell " + i);
		}
	}

	@Test
	void aFullyUnexploredSaveMasksTheFogOfTheGameThatLoadsIt() throws IOException {
		final byte[][] saved = save(fog());
		final CPlayerFogOfWar target = exploredSource();
		loadInto(target, saved[0], saved[1]);
		for (int i = 0; i < target.getFogOfWarBuffer().capacity(); i++) {
			assertEquals(-1, target.getFogOfWarBuffer().get(i), "cell " + i);
		}
	}

	/**
	 * What a save from before the sparse cells holds: the same fields without the ones added since, and the cells
	 * always as an array.
	 */
	private static byte[][] asOldSave(final byte[][] saved) throws Exception {
		final List<Field> fields = new ArrayList<>();
		for (final Field field : CPlayerFogOfWar.class.getDeclaredFields()) {
			if (!Modifier.isStatic(field.getModifiers())
					&& (field.getAnnotation(com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient.class) == null)) {
				fields.add(field);
			}
		}
		final Set<String> removed = new HashSet<>(Arrays.asList(ADDED_BY_SPARSE_FOG));
		// Root id, then the in place flag, then the fields in order.
		final ByteArrayOutputStream body = new ByteArrayOutputStream();
		int at = 5;
		body.write(saved[1], 0, at);
		for (final Field field : fields) {
			final Class<?> type = field.getType();
			final int size = (type == boolean.class) || (type == byte.class) ? 1 : 4;
			if (!removed.contains(field.getName())) {
				body.write(saved[1], at, size);
			}
			at += size;
		}
		body.write(saved[1], at, saved[1].length - at);

		final DataInputStream in = new DataInputStream(new ByteArrayInputStream(saved[0]));
		final ByteArrayOutputStream table = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(table);
		out.writeInt(in.readInt());
		final int classCount = in.readInt();
		out.writeInt(classCount);
		for (int i = 0; i < classCount; i++) {
			final String name = in.readUTF();
			final int count = in.readInt();
			final List<String> keys = new ArrayList<>();
			for (int j = 0; j < count; j++) {
				final String key = in.readUTF();
				if (!name.equals(CPlayerFogOfWar.class.getName()) || !removed.contains(key.split("#")[1])) {
					keys.add(key);
				}
			}
			out.writeUTF(name);
			out.writeInt(keys.size());
			for (final String key : keys) {
				out.writeUTF(key);
			}
		}
		in.transferTo(out);
		out.flush();
		return new byte[][] { table.toByteArray(), body.toByteArray() };
	}

	@Test
	void anOldSaveBringsItsExploredCellsAndLeavesNothingOfTheLoadingGame() throws Exception {
		final CPlayerFogOfWar source = exploredSource();
		final byte[][] old = asOldSave(save(source));
		// The loading game has revealed everything, so that nothing of what it holds can pass for the saved cells.
		final CPlayerFogOfWar target = fog();
		target.revealAll();
		target.keepOwnVision();
		loadInto(target, old[0], old[1]);
		final ByteBuffer expected = source.getFogOfWarBuffer();
		for (int i = 0; i < expected.capacity(); i++) {
			assertEquals(expected.get(i), target.getFogOfWarBuffer().get(i), "cell " + i);
		}
		assertEquals(-1, privateByte(target, "allCells"));
		assertEquals(true, privateBoolean(target, "detectedSinceUpdate"));
		assertEquals(false, privateBoolean(target, "ownAllVisible"));
		// What the next fog update does must start from the loaded cells, not the loading game's.
		target.beginUpdate();
		for (int i = 0; i < expected.capacity(); i++) {
			final byte before = expected.get(i);
			assertEquals(before == 0 ? 127 : before, target.getFogOfWarBuffer().get(i), "cell " + i);
		}
	}

	private static Object privateField(final CPlayerFogOfWar fog, final String name) throws Exception {
		final Field field = CPlayerFogOfWar.class.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(fog);
	}

	private static byte privateByte(final CPlayerFogOfWar fog, final String name) throws Exception {
		return (Byte) privateField(fog, name);
	}

	private static boolean privateBoolean(final CPlayerFogOfWar fog, final String name) throws Exception {
		return (Boolean) privateField(fog, name);
	}
}
