package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** A small game with a hero, a unit without an inventory and items on the ground, for tests of other packages. */
public final class PickupWorld {
	private final ContinuedGame story;
	/** The messages the game has shown a player. */
	public final List<String> messages = new ArrayList<>();

	public PickupWorld() throws IOException {
		this.story = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String units() {
				return String.join("\n", "[Xh01]", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17",
						"Primary=STR", "manaN=100", "Propernames=First", "nameCount=1", "abilList=AInv", "[Xf01]",
						OldSaveWorld.FIGHTER, "acquire=0");
			}

			@Override
			String items() {
				return "[xi01]\nHP=75\nLevel=1\nabilList=AIab\nclass=Permanent\n[xp01]\nHP=75\nLevel=1\n"
						+ "abilList=AIxm\npowerup=1\nclass=PowerUp\n";
			}

			@Override
			String abilities() {
				return String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1",
						"DataD1=1", "DataE1=1", "[AIxm]", "code=AIxm", "levels=1", "DataA1=1", "DataB1=1", "DataC1=1",
						"[AIab]", "code=AIab", "levels=1", "DataA1=3", "DataB1=2", "DataC1=1");
			}
		});
		this.story.playTo(2);
		TestObjects.set(game(), "commandErrorListener", Proxy.newProxyInstance(PickupWorld.class.getClassLoader(),
				new Class<?>[] { CommandErrorListener.class }, (proxy, method, arguments) -> {
					if (method.getName().startsWith("show") && (arguments[1] instanceof String)) {
						this.messages.add((String) arguments[1]);
					}
					return null;
				}));
	}

	public CSimulation game() {
		return this.story.game;
	}

	public CPlayerUnitOrderListener orders() {
		return new CPlayerUnitOrderExecutor(game(), 0);
	}

	public CUnit unit(final String type, final int player, final float x, final float y) {
		return this.story.place(type, player, x, y);
	}

	public CItem item(final String type, final float x, final float y) {
		return game().createItem(War3ID.fromString(type), x, y);
	}

	public void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			game().update();
		}
	}
}
