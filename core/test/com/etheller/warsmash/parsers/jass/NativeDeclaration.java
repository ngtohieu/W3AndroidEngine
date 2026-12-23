package com.etheller.warsmash.parsers.jass;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A native as a script declares it. */
final class NativeDeclaration {
	private static final Pattern NATIVE = Pattern
			.compile("(?m)^\\s*(?:constant\\s+)?native\\s+(\\w+)\\s+takes\\s+(.*?)\\s+returns\\s+(\\w+)");

	final String name;
	final List<String> types = new ArrayList<>();
	final List<String> parameterNames = new ArrayList<>();
	final String returnType;

	private NativeDeclaration(final String name, final String parameters, final String returnType) {
		this.name = name;
		this.returnType = returnType;
		if (!parameters.equals("nothing")) {
			for (final String parameter : parameters.split(",")) {
				final String[] parts = parameter.trim().split("\\s+");
				this.types.add(parts[0]);
				this.parameterNames.add(parts[1]);
			}
		}
	}

	/** Whether a value of the type is a handle: everything but the types the language has itself. */
	static boolean isHandle(final String type) {
		switch (type) {
		case "integer":
		case "real":
		case "string":
		case "boolean":
		case "code":
		case "nothing":
			return false;
		default:
			return true;
		}
	}

	boolean takesHandle() {
		for (final String type : this.types) {
			if (isHandle(type)) {
				return true;
			}
		}
		return false;
	}

	static List<NativeDeclaration> inText(final String script) {
		final List<NativeDeclaration> declarations = new ArrayList<>();
		final Matcher matcher = NATIVE.matcher(script);
		while (matcher.find()) {
			declarations.add(new NativeDeclaration(matcher.group(1), matcher.group(2), matcher.group(3)));
		}
		return declarations;
	}

	/** The natives a script the engine ships declares. */
	static List<NativeDeclaration> inScript(final String file) throws IOException {
		return inText(new String(Files.readAllBytes(script(file)), StandardCharsets.UTF_8));
	}

	static Path script(final String file) {
		for (final String folder : new String[] { "../resources/Scripts/", "resources/Scripts/" }) {
			final Path path = Paths.get(folder + file);
			if (Files.exists(path)) {
				return path;
			}
		}
		throw new IllegalStateException(file + " not found");
	}
}
