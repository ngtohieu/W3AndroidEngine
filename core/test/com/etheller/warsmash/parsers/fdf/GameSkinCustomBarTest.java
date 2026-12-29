package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;

class GameSkinCustomBarTest {
	@Test
	void aLifeBarFileThatIsNowhereLeavesTheGamesFill() {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		final Element user = new Element("Human", table);
		user.setField("SimpleHpBarConsole", "fill.blp");
		final Element custom = new Element("CustomSkin", table);
		custom.setField("SimpleHpBarConsole", "gone.blp");
		final DataSource files = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> "mine.blp".equals(args[0]));

		GameUI.useCustomEntries(user, custom, files);
		assertEquals("fill.blp", user.getField("SimpleHpBarConsole"));

		custom.setField("SimpleHpBarConsole", "mine.blp");
		GameUI.useCustomEntries(user, custom, files);
		assertEquals("mine.blp", user.getField("SimpleHpBarConsole"));
	}
}
