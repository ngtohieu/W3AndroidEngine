package com.etheller.warsmash.testing;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParserUtil;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParserUtil.AbilityBuilderFileListener;
import com.google.gson.Gson;

/**
 * Reads the described spells of the next test worlds beside the test, as the menu does for the next game: more than a
 * third of the time of many tests was that. Each world has its own, since a game writes into them.
 */
public final class BehaviorsAhead {
	private static final String FOLDER = "abilityBehaviors";
	private static final File FILES = new File("assets", FOLDER);
	private static final int WORLDS = 2;

	private static final Queue<Future<List<AbilityBuilderParser>>> NEXT = new ArrayDeque<>();
	private static ExecutorService readers;
	/** A thread that meets the half made adapter of another one fails. */
	private static final ThreadLocal<Gson> GSON = ThreadLocal.withInitial(AbilityBuilderGsonBuilder::create);

	private BehaviorsAhead() {
	}

	/** Before a world is made with the engine's own assets, or with none; does nothing for one with others. */
	public static synchronized void handToNextWorld() {
		if (Gdx.files == null) {
			return;
		}
		final FileHandle folder = Gdx.files.internal(FOLDER);
		if (folder.list().length == 0) {
			// making the reader alone takes longer than all else such a world needs
			hand(CompletableFuture.completedFuture(new ArrayList<>()));
			return;
		}
		if (!folder.file().equals(FILES)) {
			return;
		}
		if (readers == null) {
			readers = Executors.newFixedThreadPool(WORLDS, runnable -> {
				final Thread thread = new Thread(runnable, "behaviors-ahead");
				thread.setDaemon(true);
				return thread;
			});
		}
		while (NEXT.size() <= WORLDS) {
			NEXT.add(readers.submit(BehaviorsAhead::read));
		}
		hand(NEXT.remove());
	}

	@SuppressWarnings("unchecked")
	private static void hand(final Future<List<AbilityBuilderParser>> behaviors) {
		synchronized (AbilityBuilderParserUtil.class) {
			((Map<String, Future<List<AbilityBuilderParser>>>) TestObjects
					.get(TestObjects.allocate(AbilityBuilderParserUtil.class), "PREPARED")).put(FOLDER, behaviors);
		}
	}

	private static List<AbilityBuilderParser> read() {
		final List<AbilityBuilderParser> behaviors = new ArrayList<>();
		TestObjects.call(TestObjects.allocate(AbilityBuilderParserUtil.class), "loadAbilityBuilderFiles",
				new Class<?>[] { Gson.class, FileHandle.class, AbilityBuilderFileListener.class }, GSON.get(),
				new FileHandle(FILES), (AbilityBuilderFileListener) behaviors::add);
		return behaviors;
	}
}
