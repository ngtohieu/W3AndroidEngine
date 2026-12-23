package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.etheller.warsmash.datasources.DataSource;
import com.google.common.io.LittleEndianDataOutputStream;
import com.hiveworkshop.rms.parsers.mdlx.MdlxAttachment;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxEventObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGenericObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;

/**
 * Files of a game that does not exist, made in memory: a small flat map, a few tables, and one and the same small model,
 * picture and sound for every path that asks for one.
 */
final class MadeUpData implements DataSource {
	static final String MAP = "maps\\made.w3m";
	/** Corners along a side of the map. */
	private static final int CORNERS = 33;

	private final Map<String, byte[]> files = new HashMap<>();
	private final byte[] model = model(true);
	private final byte[] light = model(false);
	private final byte[] picture = picture();
	private final byte[] sound = sound();

	MadeUpData(final String misc, final String script) throws IOException {
		put(MAP + "\\war3map.w3i", information());
		put(MAP + "\\war3map.w3e", ground());
		put(MAP + "\\war3map.wpm", pathing());
		put(MAP + "\\war3map.doo", doodads());
		put(MAP + "\\war3mapUnits.doo", placedUnits());
		// The types and natives are the game's own, which a map's script may only use.
		final int mapScript = script.indexOf("globals");
		put("Scripts\\common.j", bytes(script.substring(0, mapScript)));
		put(MAP + "\\war3map.j", bytes(script.substring(mapScript)));
		put("Units\\MiscData.txt", bytes(misc + "\n[Light]\nDirection=0.3,-0.3,-0.25\n[SelectionCircle]\nNumSizes=2\n"
				+ "Size00=100\nTexture00=own\\ring0\nTextureDotted00=own\\dots0\nSize01=300\nTexture01=own\\ring1\n"
				+ "TextureDotted01=own\\dots1\nScaleFactor=72\nImageWalkableZOffset=5\nColorFriend=255,0,255,0\n"
				+ "ColorNeutral=255,255,255,0\nColorEnemy=255,255,0,0\n"));
		put("Units\\UnitGlobalStrings.txt", bytes("[Categories]\nGiant=Giant\n"));
		put("UI\\WorldEditStrings.txt", bytes("OWN=own\n"));
		put("UI\\WorldEditGameStrings.txt", bytes("OWN=own\n"));
		put("UI\\WorldEditData.txt", bytes("[TileSets]\nL=Own,own\\blight\n[TerrainLights]\nL=own\\day.mdx\n"
				+ "[UnitLights]\nL=own\\day.mdx\n"));
		put("TerrainArt\\Terrain.slk", table("tileID,dir,file", "Xgrs,own,grass"));
		put("TerrainArt\\Water.slk",
				table("waterID,height,texFile,numTex,texRate", "LSha,-0.7,own\\water,2,1"));
		put("TerrainArt\\Weather.slk", table("effectID,texDir,texFile,alphaMode,height,emrate,lifespan,particles,"
				+ "veloc,head,scaleStart,scaleMid,scaleEnd,alphaStart,alphaMid,alphaEnd,AmbientSound",
				"XRhr,own,rain,1,200,20,2,100,-100,1,5,5,5,255,255,255,-"));
		put("Splats\\UberSplatData.slk", table(
				"Name,Dir,file,BlendMode,Scale,BirthTime,PauseTime,Decay,StartR,StartG,StartB,StartA,MiddleR,MiddleG,"
						+ "MiddleB,MiddleA,EndR,EndG,EndB,EndA",
				"XSPL,own,uber,0,100,1,2,3,255,255,255,255,255,255,255,255,255,255,255,0"));
		put("Splats\\SplatData.slk", table(
				"Name,Dir,file,Rows,Columns,BlendMode,Scale,Lifespan,Decay,UVLifespanStart,UVLifespanEnd,LifespanRepeat,"
						+ "UVDecayStart,UVDecayEnd,DecayRepeat,StartR,StartG,StartB,StartA,MiddleR,MiddleG,MiddleB,"
						+ "MiddleA,EndR,EndG,EndB,EndA",
				"XBLD,own,blood,1,1,0,30,1,1,0,0,1,0,0,1,255,255,255,255,255,255,255,255,255,255,255,0"));
		put("own\\four.tga", footprint());
		put("Splats\\SpawnData.slk", table("Name,Model", "XSPN,own\\spawned.mdl"));
		put("Splats\\LightningData.slk", table(
				"Name,Dir,file,AvgSegLen,Width,R,G,B,A,NoiseScale,TexCoordScale,Duration,version",
				"XLIG,own,bolt,100,20,255,255,255,255,0.1,1,1,0"));
		put("UI\\SoundInfo\\AnimLookups.slk", table("AnimSoundEvent,SoundLabel", "XSND,OwnStep"));
		put("UI\\SoundInfo\\AnimSounds.slk", table(
				"SoundName,FileNames,DirectoryBase,Volume,Pitch,PitchVariance,Priority,Channel,Flags,MinDistance,MaxDistance",
				"OwnStep,step.wav,own\\,100,1,0,1,1,NODUPES,600,10000"));
	}

	private void put(final String path, final byte[] content) {
		this.files.put(key(path), content);
	}

	private static String key(final String path) {
		return path.replace('/', '\\').toLowerCase(Locale.ROOT);
	}

	static byte[] bytes(final String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	/** Rows of a table whose cells are separated by commas. */
	private static byte[] table(final String... rows) {
		final StringBuilder text = new StringBuilder("ID;PWXL;N;E\n");
		text.append("B;X").append(rows[0].split(",").length).append(";Y").append(rows.length).append(";D0\n");
		for (int y = 0; y < rows.length; y++) {
			final String[] cells = rows[y].split(",");
			for (int x = 0; x < cells.length; x++) {
				final boolean number = cells[x].matches("-?[0-9.]+");
				text.append("C;X").append(x + 1).append(";Y").append(y + 1).append(number ? ";K" : ";K\"")
						.append(cells[x]).append(number ? "\n" : "\"\n");
			}
		}
		return bytes(text.append("E\n").toString());
	}

	private byte[] find(final String path) {
		final String key = key(path);
		final byte[] file = this.files.get(key);
		if (file != null) {
			return file;
		}
		if (key.startsWith("_") || key.contains("war3map") || key.contains("war3campaign") || key.contains(".w3mod")
				|| key.contains(".mpq") || key.startsWith("custom_v") || key.startsWith("melee_v")
				|| key.startsWith("maps\\")) {
			return null;
		}
		if (key.endsWith(".mdx")) {
			return key.contains("dnc") || key.equals("own\\day.mdx") ? this.light : this.model;
		}
		if (key.endsWith(".blp")) {
			return this.picture;
		}
		if (key.endsWith(".wav")) {
			return this.sound;
		}
		if (key.endsWith(".slk")) {
			return table("id,own", "none,0");
		}
		return key.endsWith(".txt") ? new byte[0] : null;
	}

	@Override
	public InputStream getResourceAsStream(final String filepath) {
		final byte[] found = find(filepath);
		return found == null ? null : new ByteArrayInputStream(found);
	}

	@Override
	public ByteBuffer read(final String path) {
		final byte[] found = find(path);
		return found == null ? null : ByteBuffer.wrap(found);
	}

	@Override
	public boolean has(final String filepath) {
		return find(filepath) != null;
	}

	@Override
	public File getFile(final String filepath) {
		return null;
	}

	@Override
	public File getDirectory(final String filepath) {
		return null;
	}

	@Override
	public Collection<String> getListfile() {
		return this.files.keySet();
	}

	@Override
	public void close() {
	}

	private static void add(final MdlxModel model, final MdlxGenericObject object, final String name) {
		object.name = name;
		object.objectId = model.pivotPoints.size();
		model.pivotPoints.add(new float[] { 0, 0, 10 });
	}

	/** A triangle that stands, walks, strikes and dies, with a place to hang things on, particles, a sound and a splat. */
	private static byte[] model(final boolean withEffects) {
		final MdlxModel model = new MdlxModel();
		model.name = "Own";
		model.extent.min = new float[] { -50, -50, 0 };
		model.extent.max = new float[] { 50, 50, 100 };
		model.extent.boundsRadius = 80;
		long time = 0;
		for (final String name : new String[] { "Stand", "Walk", "Attack", "Spell", "Birth", "Portrait", "Death",
				"Decay Flesh", "Decay Bone", "Dissipate" }) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = name;
			sequence.interval = new long[] { time, time + 1000 };
			sequence.flags = (time < 2000) ? 0 : 1;
			sequence.extent = model.extent;
			model.sequences.add(sequence);
			time += 2000;
		}
		final MdlxTexture skin = new MdlxTexture();
		skin.path = "own\\skin.blp";
		model.textures.add(skin);
		final MdlxTexture team = new MdlxTexture();
		team.replaceableId = 1;
		model.textures.add(team);
		for (int i = 0; i < 2; i++) {
			final MdlxLayer layer = new MdlxLayer();
			layer.textureId = i;
			final MdlxMaterial material = new MdlxMaterial();
			material.layers.add(layer);
			model.materials.add(material);
			final MdlxGeoset geoset = new MdlxGeoset();
			geoset.materialId = i;
			geoset.vertices = new float[] { 0, 0, 0, 50, 0, 0, 0, 0, 50 };
			geoset.normals = new float[] { 0, 0, 1, 0, 0, 1, 0, 0, 1 };
			geoset.faceTypeGroups = new long[] { 4 };
			geoset.faceGroups = new long[] { 3 };
			geoset.faces = new short[] { 0, 1, 2 };
			geoset.vertexGroups = new short[3];
			geoset.matrixGroups = new long[] { 1 };
			geoset.matrixIndices = new long[] { 0 };
			geoset.uvSets = new float[][] { { 0, 0, 1, 0, 0, 1 } };
			geoset.extent = model.extent;
			for (int s = 0; s < model.sequences.size(); s++) {
				geoset.sequenceExtents.add(model.extent);
			}
			model.geosets.add(geoset);
		}
		final MdlxBone bone = new MdlxBone();
		add(model, bone, "Root");
		model.bones.add(bone);
		for (final String place : new String[] { "Overhead Ref", "Origin Ref", "Chest Ref", "Hand Left Ref",
				"Weapon Ref" }) {
			final MdlxAttachment attachment = new MdlxAttachment();
			add(model, attachment, place);
			attachment.attachmentId = model.attachments.size();
			model.attachments.add(attachment);
		}
		if (withEffects) {
			addEffects(model);
		}
		final ByteBuffer buffer = model.saveMdx();
		final byte[] bytes = new byte[buffer.limit()];
		System.arraycopy(buffer.array(), 0, bytes, 0, bytes.length);
		return bytes;
	}

	private static void addEffects(final MdlxModel model) {
		final MdlxParticleEmitter2 emitter = new MdlxParticleEmitter2();
		add(model, emitter, "Sparks");
		emitter.setEmissionRate(5);
		emitter.setLifeSpan(1);
		emitter.setWidth(10);
		emitter.setLength(10);
		emitter.setSpeed(20);
		emitter.setRows(1);
		emitter.setColumns(1);
		emitter.setSegmentScaling(new float[] { 1, 1, 1 });
		emitter.setSegmentAlphas(new short[] { 255, 255, 0 });
		emitter.setHeadIntervals(new long[][] { { 0, 0, 1 }, { 0, 0, 1 } });
		emitter.setTailIntervals(new long[][] { { 0, 0, 1 }, { 0, 0, 1 } });
		emitter.setTextureId(0);
		model.particleEmitters2.add(emitter);
		for (final String event : new String[] { "SNDxXSND", "SPLxXBLD", "UBRxXSPL" }) {
			final MdlxEventObject object = new MdlxEventObject();
			add(model, object, event);
			object.keyFrames = new long[] { 2300, 4300, 12300 };
			model.eventObjects.add(object);
		}
	}

	/** A black square of colours from a palette. */
	private static byte[] picture() {
		final int size = 128;
		final int head = 28 + (2 * 16 * 4) + (256 * 4);
		final ByteBuffer buffer = ByteBuffer.allocate(head + (size * size)).order(ByteOrder.LITTLE_ENDIAN);
		buffer.put(bytes("BLP1")).putInt(1).putInt(0).putInt(size).putInt(size).putInt(5).putInt(0);
		buffer.putInt(head).putInt(28 + (16 * 4), size * size);
		return buffer.array();
	}

	/** A square of four cells a building stands on. */
	private static byte[] footprint() {
		final int size = 4;
		final ByteBuffer buffer = ByteBuffer.allocate(18 + (size * size * 4)).order(ByteOrder.LITTLE_ENDIAN);
		buffer.put(2, (byte) 2).putShort(12, (short) size).putShort(14, (short) size).put(16, (byte) 32)
				.put(17, (byte) 8);
		for (int i = 18; i < buffer.capacity(); i += 4) {
			buffer.putInt(i, 0xFFFF00FF);
		}
		return buffer.array();
	}

	/** A tenth of a second of silence. */
	private static byte[] sound() {
		final int samples = 2205;
		final ByteBuffer buffer = ByteBuffer.allocate(44 + (samples * 2)).order(ByteOrder.LITTLE_ENDIAN);
		buffer.put(bytes("RIFF")).putInt(36 + (samples * 2)).put(bytes("WAVEfmt ")).putInt(16).putShort((short) 1)
				.putShort((short) 1).putInt(22050).putInt(44100).putShort((short) 2).putShort((short) 16)
				.put(bytes("data")).putInt(samples * 2);
		return buffer.array();
	}

	private interface Writing {
		void to(LittleEndianDataOutputStream out) throws IOException;
	}

	private static byte[] file(final Writing writing) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes)) {
			writing.to(out);
		}
		return bytes.toByteArray();
	}

	private static byte[] ground() throws IOException {
		return file(out -> {
			out.write(bytes("W3E!"));
			out.writeInt(11);
			out.write('L');
			out.writeInt(0);
			out.writeInt(1);
			out.write(bytes("Xgrs"));
			out.writeInt(0);
			out.writeInt(CORNERS);
			out.writeInt(CORNERS);
			out.writeFloat(0);
			out.writeFloat(0);
			for (int i = 0; i < (CORNERS * CORNERS); i++) {
				out.writeShort(8192);
				out.writeShort(8192);
				out.write(0);
				out.write(0);
				out.write(2);
			}
		});
	}

	private static byte[] pathing() throws IOException {
		final int cells = (CORNERS - 1) * 4;
		return file(out -> {
			out.write(bytes("MP3W"));
			out.writeInt(0);
			out.writeInt(cells);
			out.writeInt(cells);
			out.write(new byte[cells * cells]);
		});
	}

	private static byte[] doodads() throws IOException {
		return file(out -> {
			out.write(bytes("W3do"));
			out.writeInt(8);
			out.writeInt(11);
			out.writeInt(0);
			out.writeInt(0);
			out.writeInt(0);
		});
	}

	private static byte[] placedUnits() throws IOException {
		return file(out -> {
			out.write(bytes("W3do"));
			out.writeInt(8);
			out.writeInt(11);
			out.writeInt(0);
		});
	}

	private static void string(final LittleEndianDataOutputStream out, final String value) throws IOException {
		out.write(bytes(value));
		out.write(0);
	}

	private static byte[] information() throws IOException {
		return file(out -> {
			for (final int value : new int[] { 28, 3, 6034, 1, 31, 0, 11527 }) {
				out.writeInt(value);
			}
			for (int i = 0; i < 4; i++) {
				string(out, "own");
			}
			final float end = (CORNERS - 1) * 128;
			for (final float bound : new float[] { 0, 0, end, end, 0, end, end, 0 }) {
				out.writeFloat(bound);
			}
			for (final int value : new int[] { 0, 0, 0, 0, CORNERS - 1, CORNERS - 1 }) {
				out.writeInt(value);
			}
			out.writeInt(0);
			out.write('L');
			out.writeInt(-1);
			for (int i = 0; i < 4; i++) {
				string(out, "");
			}
			out.writeInt(0);
			for (int i = 0; i < 4; i++) {
				string(out, "");
			}
			out.writeInt(0);
			out.writeFloat(3000);
			out.writeFloat(5000);
			out.writeFloat(0.5f);
			out.write(new byte[] { 0, 0, 0, (byte) 255 });
			out.writeInt(0);
			string(out, "");
			out.write(0);
			out.write(new byte[] { (byte) 255, (byte) 255, (byte) 255, (byte) 255 });
			out.write(new byte[4]);
			out.writeInt(2);
			for (int i = 0; i < 2; i++) {
				out.writeInt(i);
				out.writeInt(1);
				out.writeInt(i + 1);
				out.writeInt(0);
				string(out, "p" + i);
				out.writeFloat(1000);
				out.writeFloat(1000);
				out.writeInt(0);
				out.writeInt(0);
			}
			out.writeInt(1);
			out.writeInt(0);
			out.writeInt(-1);
			string(out, "force");
		});
	}
}
