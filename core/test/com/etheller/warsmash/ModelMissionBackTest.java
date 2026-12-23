package com.etheller.warsmash;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.ModelCinematic;

/**
 * A Back key that is not caught closes the program on Android before 13, also when the game has answered it: the one
 * that skips a campaign mission's cinematic must be caught, and only while the cinematic plays.
 */
class ModelMissionBackTest {
	private final Set<Integer> caught = new HashSet<>();
	private Input input;

	@BeforeEach
	void setUp() {
		this.input = Gdx.input;
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, arguments) -> {
					if ("setCatchKey".equals(method.getName())) {
						if ((Boolean) arguments[1]) {
							this.caught.add((Integer) arguments[0]);
						}
						else {
							this.caught.remove(arguments[0]);
						}
					}
					return method.getReturnType() == boolean.class ? false : null;
				});
	}

	@AfterEach
	void tearDown() {
		Gdx.input = this.input;
	}

	@Test
	void backIsCaughtWhileTheCinematicPlays() throws ReflectiveOperationException {
		final WarsmashGdxMenuScreen screen = new WarsmashGdxMenuScreen(null, null);
		final Field ends = WarsmashGdxMenuScreen.class.getDeclaredField("endsAtCampaignVictory");
		ends.setAccessible(true);
		ends.set(screen, true);
		final String[] result = new String[1];
		screen.setGameEndListener(ended -> result[0] = ended.result);
		final ModelCinematic cinematic = withoutConstructor(ModelCinematic.class);
		final Field instance = ModelCinematic.class.getDeclaredField("instance");
		instance.setAccessible(true);
		instance.set(cinematic, withoutConstructor(MdxComplexInstance.class));
		assertFalse(this.caught.contains(Input.Keys.BACK));
		screen.beginModelMission(cinematic);
		assertTrue(this.caught.contains(Input.Keys.BACK));
		screen.keyDown(Input.Keys.BACK);
		assertTrue(cinematic.isDone());
		screen.endModelMission();
		assertEquals("victory", result[0]);
		assertFalse(this.caught.contains(Input.Keys.BACK));
	}

	private static <T> T withoutConstructor(final Class<T> type) throws ReflectiveOperationException {
		final Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
		unsafe.setAccessible(true);
		return type.cast(((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type));
	}
}
