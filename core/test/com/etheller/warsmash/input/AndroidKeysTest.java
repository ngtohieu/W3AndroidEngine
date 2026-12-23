package com.etheller.warsmash.input;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Input.Keys;
import com.etheller.warsmash.parsers.jass.OsKeys;

class AndroidKeysTest {
	@Test
	void theKeysOfAKeyboardAreTheOnesTheGameKnows() {
		assertEquals(Keys.CONTROL_LEFT, AndroidKeys.toGdx(113));
		assertEquals(Keys.CONTROL_RIGHT, AndroidKeys.toGdx(114));
		assertEquals(0x24, OsKeys.toVirtual(AndroidKeys.toGdx(122)), "Home");
		assertEquals(0x23, OsKeys.toVirtual(AndroidKeys.toGdx(123)), "End");
		assertEquals(0x70, OsKeys.toVirtual(AndroidKeys.toGdx(131)), "F1");
		assertEquals('A', OsKeys.toVirtual(AndroidKeys.toGdx(29)));
	}

	@Test
	void theEjectAndRecordKeysAreNoCtrl() {
		assertEquals(-1, OsKeys.toVirtual(AndroidKeys.toGdx(129)));
		assertEquals(-1, OsKeys.toVirtual(AndroidKeys.toGdx(130)));
	}
}
