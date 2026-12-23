package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;

/** The handles a script got the ids of are found by them in a loaded game, and empty places between them cost nothing. */
class SavedHandleTableTest {
	private static final class Handle extends AllocatedHandle {
	}

	private static Handle handle(final HandleIdAllocator allocator, final int id) {
		final Handle handle = new Handle();
		handle.setHandleId(id);
		assertEquals(id, allocator.handleIdOf(handle));
		return handle;
	}

	private byte[] table;
	private byte[] bodies;

	private void save(final HandleIdAllocator allocator) throws Exception {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		allocator.beginSave();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			writer = new SavedObjectGraph.Writer(new SavedWaitingHandlesTest.PlainRules(), out);
			writer.writeRoot(allocator);
		}
		allocator.endSave();
		this.table = writer.finishTable();
		this.bodies = bytes.toByteArray();
	}

	private HandleIdAllocator load() throws Exception {
		try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(this.bodies))) {
			return (HandleIdAllocator) new SavedObjectGraph.Reader(new SavedWaitingHandlesTest.PlainRules(), this.table, in)
					.readRoot();
		}
	}

	private static int idOf(final HandleIdAllocator allocator, final int id) {
		return ((Handle) allocator.handleOfId(id, null)).getHandleId();
	}

	@Test
	void theyAreFoundAfterEveryLoad() throws Exception {
		final int first = HandleIdAllocator.FIRST_HANDLE_ID;
		// The last two are where abilities are numbered, and far above.
		final int[] ids = { first, first + 63, first + 64, first + 5000, first + (1 << 21) - 1, first + (1 << 21),
				HandleIdAllocator.LEGACY_FIRST_ID + 7, HandleIdAllocator.LEGACY_FIRST_ID + 0x1000000 };
		final HandleIdAllocator allocator = new HandleIdAllocator();
		final Handle[] handles = new Handle[ids.length];
		for (int i = 0; i < ids.length; i++) {
			handles[i] = handle(allocator, ids[i]);
		}
		save(allocator);
		assertTrue((this.table.length + this.bodies.length) < 40000, (this.table.length + this.bodies.length) + " bytes");
		HandleIdAllocator loaded = load();
		for (int round = 0; round < 2; round++) {
			loaded.endStep();
			for (final int id : ids) {
				assertEquals(id, idOf(loaded, id));
				assertNull(loaded.handleOfId(id + 2, null));
			}
			save(loaded);
			loaded = load();
		}
		// The saved game goes on with its own.
		for (int i = 0; i < ids.length; i++) {
			assertSame(handles[i], allocator.handleOfId(ids[i], null));
		}
	}
}
