package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.StringBundle;

/** An object without a name has that of the object its code names, also when the codes lead back to it. */
class NamesInACircleTest {
	private static WarcraftData data(final String text) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		final WarcraftData data = new WarcraftData(null);
		data.add(table, "Profile", true);
		return data;
	}

	@Test
	void theNameOfTheObjectTheCodesLeadToIsTaken() throws IOException {
		final WarcraftData data = data("[A001]\ncode=A002\n[A002]\ncode=A003\n[A003]\ncode=A003\nName=Bolt\n");
		assertEquals("Bolt", data.get("A001").getName());
		assertEquals("Bolt", data.get("A002").getName());
		assertEquals("Bolt", data.get("A003").getName());
	}

	@Test
	void codesInACircleEnd() throws IOException {
		final WarcraftData data = data("[A001]\ncode=A002\nEditorName=First\n[A002]\ncode=A001\nEditorName=Second\n"
				+ "[A003]\ncode=A001\nEditorName=Third\n[A004]\ncode=A005\nEditorName=Fourth\n[A005]\ncode=A006\n[A006]\ncode=A004\n"
				+ "[A007]\ncode=a007\nEditorName=Case\n");
		assertEquals("First", data.get("A001").getName());
		assertEquals("Second", data.get("A002").getName());
		assertEquals("First", data.get("A003").getName());
		assertEquals("Fourth", data.get("A004").getName());
		assertEquals("Case", data.get("A007").getName());
	}
}
