package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.JassStrings;
import com.etheller.warsmash.lan.LanCommandSender;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

import net.warsmash.parsers.jass.SmashJassParser;

/** Lua strings are bytes of any kind; what a Lua map sends arrives byte for byte. */
class LuaSentDataTest {
	@Test
	void theBytesOfALuaStringArriveAsTheyAre() throws Exception {
		final NativeTestWorld world = new NativeTestWorld();
		final List<byte[]> sent = new ArrayList<>();
		final CPlayerUnitOrderListener listener = new LanCommandSender(sent::add);
		ReforgedInputNatives.register(world.program, world.viewer,
				(WarsmashUI) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { WarsmashUI.class },
						(proxy, method, args) -> method.getName().equals("getUnitOrderListener") ? listener : null));
		new SmashJassParser(
				new StringReader("native BlzSendSyncData takes string prefix, string data returns boolean\n"))
						.scanAndParse("send.j", world.program);
		world.program.initialize();
		try (LuaEnvironment lua = new LuaEnvironment(world.program.getGlobalScope(), new LuaEnvironment.Host() {
			@Override
			public LuaRandomSource random() {
				return () -> 4;
			}

			@Override
			public void print(final String text) {
			}

			@Override
			public double gameSeconds() {
				return 0;
			}

			@Override
			public long startTimeSeconds() {
				return 0;
			}
		})) {
			lua.runNow(lua.loadChunk(("local all = {} for i = 1, 255 do all[i] = string.char(i) end "
					+ "BlzSendSyncData('p\\200', table.concat(all)) BlzSendSyncData('p', '') "
					+ "BlzSendSyncData('p', string.rep('x', 256))").getBytes(StandardCharsets.UTF_8), "send.lua"));
		}
		assertEquals(2, sent.size());
		final List<String> heard = new ArrayList<>();
		for (final byte[] command : sent) {
			CPlayerCommandCodec.decode(command,
					(CPlayerUnitOrderListener) Proxy.newProxyInstance(getClass().getClassLoader(),
							new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, args) -> {
								heard.add((String) args[0]);
								heard.add((String) args[1]);
								return null;
							}));
		}
		assertArrayEquals(new byte[] { 'p', (byte) 200 }, JassStrings.toBytes(heard.get(0)));
		final byte[] all = JassStrings.toBytes(heard.get(1));
		assertEquals(255, all.length);
		for (int i = 0; i < 255; i++) {
			assertEquals((byte) (i + 1), all[i]);
		}
		assertEquals("", heard.get(3));
	}
}
