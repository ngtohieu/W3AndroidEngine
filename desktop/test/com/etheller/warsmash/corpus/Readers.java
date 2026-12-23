package com.etheller.warsmash.corpus;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.parsers.jass.CorpusJassAccess;
import com.etheller.warsmash.parsers.w3x.doo.War3MapDoo;
import com.etheller.warsmash.parsers.w3x.unitsdoo.War3MapUnitsDoo;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3r.War3MapW3r;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.units.custom.WTSFile;
import com.etheller.warsmash.units.custom.War3ObjectDataChangeset;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.blp.BlpDecoder;
import com.etheller.warsmash.viewer5.handlers.blp.DdsDecoder;
import com.etheller.warsmash.viewer5.handlers.mdx.SetupGeosets;
import com.etheller.warsmash.viewer5.handlers.tga.TgaFile;
import com.google.common.io.LittleEndianDataInputStream;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;

import net.warsmash.parsers.jass.SmashJassParser;

/** The readers of the engine, called on the bytes of a file exactly as the game calls them. */
final class Readers {
	enum Kind {
		W3I, W3E, WPM, DOO, UNITS_DOO, W3R, WTS, CHANGESET, SLK, TXT, MDX, MDL, BLP, DDS, TGA, JASS, LUA, SHD, NONE
	}

	/** What a reader needs to know about the map and the game besides the bytes. */
	static final class Context {
		War3MapW3i w3i;
		/** common.j and blizzard.j, which come before the map script as they do in the game. */
		final List<String> engineScriptNames = new ArrayList<>();
		final List<byte[]> engineScripts = new ArrayList<>();
		String commonAi = "";
		int mapWidth;
		int mapHeight;
		/** What a reader found that the file names: textures of a model. Cleared by the caller. */
		final List<String> references = new ArrayList<>();
		/** The ids a file of object changes holds, by the kind of the file. */
		final List<String> changedIds = new ArrayList<>();
	}

	private Readers() {
	}

	static String baseName(final String path) {
		final int cut = Math.max(path.lastIndexOf('\\'), path.lastIndexOf('/'));
		return path.substring(cut + 1).toLowerCase(Locale.ROOT);
	}

	static Kind kindOf(final String path) {
		final String name = baseName(path);
		switch (name) {
		case "war3map.w3i":
			return Kind.W3I;
		case "war3map.w3e":
			return Kind.W3E;
		case "war3map.wpm":
			return Kind.WPM;
		case "war3map.doo":
			return Kind.DOO;
		case "war3mapunits.doo":
			return Kind.UNITS_DOO;
		case "war3map.w3r":
			return Kind.W3R;
		case "war3map.wts":
		case "war3campaign.wts":
			return Kind.WTS;
		case "war3map.j":
			return Kind.JASS;
		case "war3map.lua":
			return Kind.LUA;
		case "war3map.shd":
			return Kind.SHD;
		case "war3mapmisc.txt":
		case "war3mapskin.txt":
		case "war3mapextra.txt":
			return Kind.TXT;
		default:
			break;
		}
		if (changeKind(name) != 0) {
			return Kind.CHANGESET;
		}
		final int dot = name.lastIndexOf('.');
		final String extension = dot < 0 ? "" : name.substring(dot + 1);
		switch (extension) {
		case "slk":
			return Kind.SLK;
		case "mdx":
			return Kind.MDX;
		case "mdl":
			return Kind.MDL;
		case "blp":
			return Kind.BLP;
		case "dds":
			return Kind.DDS;
		case "tga":
			return Kind.TGA;
		case "txt":
		case "ini":
			// The game reads these as tables when they stand where its own tables stand.
			final String lower = path.toLowerCase(Locale.ROOT).replace('/', '\\');
			return (lower.startsWith("units\\") || lower.startsWith("ui\\") || lower.startsWith("doodads\\")
					|| lower.startsWith("abilities\\")) ? Kind.TXT : Kind.NONE;
		default:
			return Kind.NONE;
		}
	}

	/** The kind letter of an object changes file (u, t, b, d, a, h, q), or 0 for any other name. */
	static char changeKind(final String name) {
		final int length = name.length();
		if ((length < 6) || !(name.startsWith("war3map.w3") || name.startsWith("war3mapskin.w3")
				|| name.startsWith("war3campaign.w3") || name.startsWith("war3mod.w3"))) {
			return 0;
		}
		if (!name.substring(length - 4, length - 1).equals(".w3")) {
			return 0;
		}
		final char letter = name.charAt(length - 1);
		return "utbdahq".indexOf(letter) >= 0 ? letter : 0;
	}

	static String readerId(final Kind kind, final String path) {
		switch (kind) {
		case W3I:
			return "w3i";
		case W3E:
			return "w3e";
		case WPM:
			return "wpm";
		case DOO:
			return "doo";
		case UNITS_DOO:
			return "units.doo";
		case W3R:
			return "w3r";
		case WTS:
			return "wts";
		case CHANGESET:
			return "objdata." + changeKind(baseName(path));
		case SLK:
			return "slk";
		case TXT:
			return "txt";
		case MDX:
			return "mdx";
		case MDL:
			return "mdl";
		case BLP:
			return "blp";
		case DDS:
			return "dds";
		case TGA:
			return "tga";
		case JASS:
			return "jass";
		case LUA:
			return "lua";
		case SHD:
			return "shd";
		default:
			return "";
		}
	}

	/** @return a note when the reader took the file without taking its content, or null */
	static String read(final Kind kind, final String path, final byte[] bytes, final Context context)
			throws Exception {
		final ByteArrayInputStream raw = new ByteArrayInputStream(bytes);
		switch (kind) {
		case W3I: {
			context.w3i = new War3MapW3i(raw);
			return context.w3i.getProblem();
		}
		case W3E: {
			final War3MapW3e environment = new War3MapW3e(raw);
			context.mapWidth = environment.getMapSize()[0];
			context.mapHeight = environment.getMapSize()[1];
			return null;
		}
		case WPM: {
			new War3MapWpm(raw);
			return null;
		}
		case DOO: {
			return new War3MapDoo(raw, mapInformation(context)).getProblem();
		}
		case UNITS_DOO: {
			return new War3MapUnitsDoo(raw, mapInformation(context)).getProblem();
		}
		case W3R: {
			return new War3MapW3r(raw).getProblem();
		}
		case WTS: {
			final WTSFile strings = new WTSFile(raw);
			strings.get(0);
			return null;
		}
		case CHANGESET: {
			final char letter = changeKind(baseName(path));
			final War3ObjectDataChangeset changeset = new War3ObjectDataChangeset(letter);
			final boolean taken = changeset.load(new LittleEndianDataInputStream(raw), WTS.DO_NOTHING, true);
			if (taken) {
				for (final var entry : changeset.getOriginal().entrySet()) {
					context.changedIds.add(letter + ":" + entry.getKey().asStringValue());
				}
				for (final var entry : changeset.getCustom().entrySet()) {
					context.changedIds.add(letter + ":" + entry.getKey().asStringValue());
				}
			}
			return changeset.getProblems().isEmpty() ? null : String.join("; ", changeset.getProblems());
		}
		case SLK: {
			new DataTable(StringBundle.EMPTY).readSLK(raw);
			return null;
		}
		case TXT: {
			new DataTable(StringBundle.EMPTY).readTXT(raw, true);
			return null;
		}
		case MDX:
		case MDL: {
			final MdlxModel parser = new MdlxModel(ByteBuffer.wrap(bytes));
			final SetupGeosets.Prepared geometry = SetupGeosets.prepare(parser.getGeosets(), parser.getMaterials(),
					parser.getBones().size() >= 256);
			geometry.dispose();
			for (final MdlxTexture texture : parser.getTextures()) {
				final String texturePath = texture.getPath();
				if ((texturePath != null) && !texturePath.isEmpty()) {
					context.references.add(texturePath);
				}
			}
			return null;
		}
		case BLP: {
			final ByteBuffer buffer = ByteBuffer.wrap(bytes);
			if (DdsDecoder.isDds(buffer)) {
				DdsDecoder.decode(buffer, 512, false);
			}
			else {
				BlpDecoder.decode(buffer, 512, false);
			}
			return null;
		}
		case DDS: {
			DdsDecoder.decode(ByteBuffer.wrap(bytes), 512, false);
			return null;
		}
		case TGA: {
			TgaFile.readTGAPixels(path, raw);
			return null;
		}
		case JASS: {
			jass(path, bytes, context);
			return null;
		}
		case LUA: {
			lua(bytes);
			return null;
		}
		case SHD: {
			if ((context.mapWidth > 0) && (context.mapHeight > 0)) {
				final long expected = ((long) (context.mapWidth - 1) * 4) * ((long) (context.mapHeight - 1) * 4);
				if (bytes.length != expected) {
					return "shadow map has " + bytes.length + " bytes, the environment of the map needs " + expected;
				}
			}
			return null;
		}
		default:
			return null;
		}
	}

	/** The reader of doodads and units needs the map information; a file read alone gets an empty one. */
	private static War3MapW3i mapInformation(final Context context) throws IOException {
		return context.w3i != null ? context.w3i : new War3MapW3i(null);
	}

	private static void parse(final String path, final byte[] bytes, final JassProgram program) throws IOException {
		try (InputStreamReader reader = new InputStreamReader(new ByteArrayInputStream(bytes),
				StandardCharsets.UTF_8)) {
			new SmashJassParser(reader).scanAndParse(path, program);
		}
	}

	/** What a loader does with a map script: common.j and blizzard.j first, then the script, then the native check. */
	static void jass(final String path, final byte[] bytes, final Context context) throws Exception {
		final JassProgram program = new JassProgram();
		for (int i = 0; i < context.engineScripts.size(); i++) {
			try {
				parse(context.engineScriptNames.get(i), context.engineScripts.get(i), program);
			}
			catch (final Exception e) {
				throw new IllegalStateException("the game script " + context.engineScriptNames.get(i)
						+ " does not parse", e);
			}
		}
		final List<JassDefinitionBlock> blocks = program.everythingElse;
		final int engineBlocks = blocks.size();
		parse(path, bytes, program);
		if (!context.engineScripts.isEmpty()) {
			final Set<String> shared = CorpusJassAccess.declaredIn(context.commonAi);
			final String refusal = CorpusJassAccess.refusal(new ArrayList<>(blocks.subList(0, engineBlocks)),
					new ArrayList<>(blocks.subList(engineBlocks, blocks.size())), shared);
			if (refusal != null) {
				throw new IllegalStateException(refusal);
			}
		}
	}

	static void lua(final byte[] bytes) {
		try (LuaState state = new LuaState()) {
			state.load(bytes, "=war3map.lua");
		}
	}
}
