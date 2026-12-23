package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.HandleReferences;
import com.etheller.warsmash.parsers.jass.triggers.LocationJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;

/** Destroyed handles whose ids wait for the script to let go of them wait on after the game is loaded. */
class SavedWaitingHandlesTest {
	private static LocationJass location(final HandleIdAllocator allocator) {
		final LocationJass location = new LocationJass(0, 0, allocator.createHandleId());
		HandleReferences.change(location, 1);
		allocator.release(location);
		return location;
	}

	@Test
	void waitingHandlesGiveTheirIdsBackAfterALoad() throws Exception {
		final HandleIdAllocator allocator = new HandleIdAllocator();
		final LocationJass first = location(allocator);
		final LocationJass second = location(allocator);
		final LocationJass third = location(allocator);
		allocator.endStep();
		// let go of, but the step has not ended when the game is saved
		HandleReferences.change(second, -1);
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		allocator.beginSave();
		try (DataOutputStream bodies = new DataOutputStream(bytes)) {
			writer = new SavedObjectGraph.Writer(new PlainRules(), bodies);
			writer.writeRoot(new Object[] { allocator, first, second, third });
		}
		final Object[] loaded;
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			loaded = (Object[]) new SavedObjectGraph.Reader(new PlainRules(), writer.finishTable(), bodies).readRoot();
		}
		final HandleIdAllocator again = (HandleIdAllocator) loaded[0];
		again.endStep();
		assertEquals(1, again.getFreeHandleIdCount());
		assertEquals(second.getHandleId(), again.createHandleId());
		HandleReferences.change(loaded[3], -1);
		HandleReferences.change(loaded[1], -1);
		again.endStep();
		assertEquals(third.getHandleId(), again.createHandleId());
		assertEquals(first.getHandleId(), again.createHandleId());
	}

	static final class PlainRules implements SavedObjectGraph.Rules {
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
}
