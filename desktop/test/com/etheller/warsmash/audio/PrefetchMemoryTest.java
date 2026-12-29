package com.etheller.warsmash.audio;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class PrefetchMemoryTest {
	@Test
	void aReadThatRunsOutOfMemoryEndsItsFuture() throws Exception {
		final Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
		unsafe.setAccessible(true);
		// the constructor opens the sound device
		final OpenALAudio audio = (OpenALAudio) ((sun.misc.Unsafe) unsafe.get(null))
				.allocateInstance(OpenALAudio.class);
		final Method run = OpenALAudio.class.getDeclaredMethod("runPrefetch", Callable.class);
		run.setAccessible(true);
		final Callable<Object> task = () -> {
			throw new OutOfMemoryError("test");
		};
		final CompletableFuture<?> future = (CompletableFuture<?>) run.invoke(audio, task);
		final ExecutionException failed = assertThrows(ExecutionException.class,
				() -> future.get(10, TimeUnit.SECONDS));
		assertInstanceOf(OutOfMemoryError.class, failed.getCause());
		final Field executor = OpenALAudio.class.getDeclaredField("prefetchExecutor");
		executor.setAccessible(true);
		((ExecutorService) executor.get(audio)).shutdown();
	}
}
