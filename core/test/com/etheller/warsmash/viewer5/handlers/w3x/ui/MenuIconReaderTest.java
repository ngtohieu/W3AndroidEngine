package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter.MenuIcon;

/** The icons of menus that can be opened are read, decoded beside the frames and uploaded, one of these in a frame. */
class MenuIconReaderTest {
	private final Deque<MenuIcon> named = new ArrayDeque<>();
	private final List<String> done = new ArrayList<>();
	private final Set<String> decoding = new HashSet<>();
	private final Set<String> notReadAhead = new HashSet<>();
	private final MenuIconReader reader = new MenuIconReader(this.named::poll, new MenuIconReader.Textures() {
		@Override
		public boolean readAhead(final MenuIcon icon) {
			if (MenuIconReaderTest.this.notReadAhead.contains(icon.path)) {
				return false;
			}
			MenuIconReaderTest.this.done.add("read " + icon.path);
			MenuIconReaderTest.this.decoding.add(icon.path);
			return true;
		}

		@Override
		public boolean isDecoded(final MenuIcon icon) {
			return !MenuIconReaderTest.this.decoding.contains(icon.path);
		}

		@Override
		public void load(final MenuIcon icon) {
			MenuIconReaderTest.this.done.add("load " + icon.path);
		}
	});

	private void name(final String... paths) {
		for (final String path : paths) {
			final MenuIcon icon = TestObjects.allocate(MenuIcon.class);
			TestObjects.set(icon, "path", path);
			TestObjects.set(icon, "enabled", true);
			this.named.add(icon);
		}
	}

	private List<String> frames(final int count) {
		this.done.clear();
		for (int i = 0; i < count; i++) {
			this.reader.update();
		}
		return new ArrayList<>(this.done);
	}

	@Test
	void anIconIsLoadedOnlyOnceItIsDecoded() {
		name("a", "b");
		assertEquals(Arrays.asList("read a"), frames(1));
		assertEquals(Arrays.asList("read b"), frames(1));
		assertEquals(Collections.emptyList(), frames(3));
		this.decoding.clear();
		assertEquals(Arrays.asList("load a"), frames(1));
		assertEquals(Arrays.asList("load b"), frames(4));
	}

	@Test
	void onlyAFewWaitForTheirDecoding() {
		name("a", "b", "c", "d", "e", "f");
		assertEquals(Arrays.asList("read a", "read b", "read c", "read d"), frames(10));
		this.decoding.remove("a");
		assertEquals(Arrays.asList("load a", "read e"), frames(3));
	}

	@Test
	void whatCannotBeDecodedAheadIsLoadedAtOnce() {
		this.notReadAhead.add("a");
		name("a", "b");
		assertEquals(Arrays.asList("load a", "read b"), frames(2));
	}
}
