package com.etheller.warsmash;

import java.io.PrintStream;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Pattern;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import com.etheller.interpreter.ast.util.JassLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABActionGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParserUtil;

/**
 * Lets a test fail when an error came up in it that the game logs and survives: in a timer, an event, a buff or a
 * missile of the ability files, a script callback or native, a command to the interface. It is found through
 * META-INF/services and stands around every test of the module.
 */
public final class NoSurvivedErrors implements BeforeEachCallback, AfterEachCallback {
	/** For a test about how the game survives an error. */
	@Retention(RetentionPolicy.RUNTIME)
	@Target({ ElementType.METHOD, ElementType.TYPE })
	public @interface Expected {
		/** What fails there and why. */
		String value();
	}

	private static final int SHOWN = 5;

	/** What the log says before or instead of the error itself, where the game goes on. */
	private static final Pattern SURVIVED = Pattern.compile("Ability builder .* failed and was skipped .*"
			+ "|Native .* (failed on a null value or an index out of range|got a handle of the wrong kind); .*"
			+ "|JASS (thread|condition) stopped: threads nested too deeply|Attack [12] failed to parse with: .*"
			+ "|Failed to load Ability Builder config file: .*", Pattern.DOTALL);
	/** Classes that log an error and go on without a word of their own. */
	private static final Set<String> SURVIVING = Set.of(LocalUiLink.class.getName(),
			AbilityBuilderParserUtil.class.getName());

	private final Queue<String> errors = new ConcurrentLinkedQueue<>();
	private PrintStream errorStream;
	private PrintStream scriptLog;

	@Override
	public void beforeEach(final ExtensionContext context) {
		this.errors.clear();
		// A failure of an ability is logged once a place for the whole run, which would hide it from a later test.
		try {
			final Field loggedSites = ABActionGuard.class.getDeclaredField("LOGGED_SITES");
			loggedSites.setAccessible(true);
			((Set<?>) loggedSites.get(null)).clear();
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
		this.errorStream = System.err;
		System.setErr(new Listening(this.errorStream) {
			@Override
			void heard(final Object said) {
				if (said instanceof Throwable ? isSurvived((Throwable) said) : SURVIVED.matcher(String.valueOf(said)).matches()) {
					NoSurvivedErrors.this.errors.add(describe(said));
				}
			}
		});
		this.scriptLog = JassLog.jassLogWriter;
		JassLog.jassLogWriter = new Listening(this.scriptLog != null ? this.scriptLog : this.errorStream) {
			@Override
			void heard(final Object said) {
				if (said instanceof Throwable) {
					NoSurvivedErrors.this.errors.add("script: " + describe(said));
				}
			}
		};
	}

	@Override
	public void afterEach(final ExtensionContext context) {
		System.setErr(this.errorStream);
		JassLog.jassLogWriter = this.scriptLog;
		final boolean expected = context.getRequiredTestMethod().isAnnotationPresent(Expected.class)
				|| context.getRequiredTestClass().isAnnotationPresent(Expected.class);
		if (!expected && !this.errors.isEmpty()) {
			final StringBuilder text = new StringBuilder(this.errors.size() + " errors the game survives:");
			this.errors.stream().distinct().limit(SHOWN).forEach(error -> text.append('\n').append(error));
			throw new AssertionError(text.toString());
		}
	}

	private static boolean isSurvived(final Throwable error) {
		for (final StackTraceElement element : error.getStackTrace()) {
			if (SURVIVING.contains(element.getClassName().replaceFirst("\\$.*", ""))) {
				return true;
			}
		}
		return false;
	}

	/** Passes on what is printed and hears each object of it, an error also from its own printStackTrace. */
	private abstract static class Listening extends PrintStream {
		private Listening(final PrintStream to) {
			super(to, true);
		}

		abstract void heard(Object said);

		@Override
		public void println(final Object said) {
			heard(said);
			super.println(said);
		}
	}

	private static String describe(final Object said) {
		if (!(said instanceof Throwable)) {
			return String.valueOf(said);
		}
		Throwable cause = (Throwable) said;
		while ((cause.getCause() != null) && (cause.getCause() != cause)) {
			cause = cause.getCause();
		}
		final StringBuilder text = new StringBuilder().append(cause);
		final StackTraceElement[] trace = cause.getStackTrace();
		for (int i = 0; i < Math.min(4, trace.length); i++) {
			text.append("\n\tat ").append(trace[i]);
		}
		return text.toString();
	}
}
