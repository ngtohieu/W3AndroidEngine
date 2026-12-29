package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.hiveworkshop.rms.parsers.mdlx.MdlxEventObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** The sounds of a model's events that the newer tables name by a label of the dialogue tables instead of a file. */
class EventSoundLabelTest {
	private static final String EVENTS = "SoundName,AnimationEventCode,FileNames,DirectoryBase,Volume,Pitch,PitchVariance,"
			+ "Channel,Flags,MinDistance,MaxDistance,DistanceCutoff";
	private static final String LABELS = "DialogueLabel,Filepath,Volume,Pitch,PitchVariance,Channel,Flags,MinDistance,"
			+ "MaxDistance,DistanceCutoff";

	private final List<String> prefetched = new ArrayList<>();
	private ModelBench bench;
	private AudioExtension saved;
	private SessionResources.Scope scope;

	@BeforeEach
	void setUp() {
		this.scope = SessionResources.begin();
		DataErrors.clear();
		this.saved = Extensions.audio;
		Extensions.audio = new AudioExtension() {
			@Override
			public AudioContext createContext(final boolean world) {
				return null;
			}

			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3DSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				return 0;
			}

			@Override
			public void prefetchSound(final FileHandle file) {
				EventSoundLabelTest.this.prefetched.add(file.path().replace('/', '\\'));
			}

			@Override
			public Sound newSound(final FileHandle file) {
				return null;
			}
		};
		this.bench = new ModelBench();
		this.bench.viewer.audioEnabled = true;
	}

	@AfterEach
	void tearDown() {
		this.bench.close();
		Extensions.audio = this.saved;
		this.scope.dispose();
	}

	private static byte[] table(final String... rows) {
		final StringBuilder text = new StringBuilder("ID;PWXL;N;E\nB;X")
				.append(rows[0].split(",").length).append(";Y").append(rows.length).append(";D0\n");
		for (int y = 0; y < rows.length; y++) {
			final String[] cells = rows[y].split(",");
			for (int x = 0; x < cells.length; x++) {
				if (!cells[x].isEmpty()) {
					final boolean number = cells[x].matches("-?[0-9.]+");
					text.append("C;X").append(x + 1).append(";Y").append(y + 1).append(number ? ";K" : ";K\"")
							.append(cells[x].replace('+', ',')).append(number ? "\n" : "\"\n");
				}
			}
		}
		return text.append("E\n").toString().getBytes(StandardCharsets.UTF_8);
	}

	private void sound(final String path) {
		this.bench.put(path, new byte[] { 1 });
	}

	private EventObjectEmitterObject event(final String code) {
		final MdlxModel model = new MdlxModel();
		model.version = 800;
		model.name = "Test";
		final MdlxEventObject object = new MdlxEventObject();
		object.name = "SNDx" + code;
		object.objectId = 0;
		object.parentId = -1;
		object.keyFrames = new long[] { 0 };
		model.eventObjects.add(object);
		model.pivotPoints.add(new float[] { 0, 0, 0 });
		final ByteBuffer file = model.saveMdx();
		file.rewind();
		final byte[] bytes = new byte[file.remaining()];
		file.get(bytes);
		final MdxModel loaded = this.bench.load(code + ".mdx", bytes);
		assertTrue(loaded.ok);
		this.prefetched.clear();
		this.bench.viewer.fetchCache.clear();
		EventObjectEmitterObject.prefetchSounds(loaded, object, new HashSet<>());
		return loaded.eventObjects.get(0);
	}

	private String prefetched() {
		return new TreeSet<>(this.prefetched).toString().toLowerCase();
	}

	@Test
	void aLabelLeadsToTheFileOfItsRow() {
		this.bench.put("UI\\SoundInfo\\AnimSounds.slk", table(EVENTS,
				"PeasantDeath,DPES,PeasantDeath1,_,_,_,_,_,_,_,_,_"));
		this.bench.put("UI\\SoundInfo\\DialogueHumanBase.slk", table(LABELS,
				"PeasantDeath1,Units/Human/Peasant/PeasantDeath.ogg,127,0.5,0.25,5,RANDOMPITCH,600,8000,3000"));
		sound("Units\\Human\\Peasant\\PeasantDeath.ogg");
		final EventObjectEmitterObject event = event("DPES");
		assertEquals(1, event.decodedBuffers.size());
		assertEquals("[units\\human\\peasant\\peasantdeath.ogg]", prefetched());
		assertEquals(1f, event.volume);
		assertEquals(0.5f, event.pitch);
		assertEquals(0.25f, event.pitchVariance);
		assertEquals(5, event.channel);
		assertEquals(600f, event.minDistance);
		assertEquals(3000f, event.distanceCutoff);
		assertEquals("[]", DataErrors.entries().toString());
	}

	@Test
	void whatTheRowOfTheEventGivesWins() {
		this.bench.put("UI\\SoundInfo\\AnimSounds.slk", table(EVENTS,
				"PeasantDeath,DPES,PeasantDeath1,,63.5,1,0,3,WANT3D,500,7000,"));
		this.bench.put("UI\\SoundInfo\\DialogueHumanBase.slk", table(LABELS,
				"PeasantDeath1,Units/Human/Peasant/PeasantDeath.ogg,127,0.5,0.25,5,RANDOMPITCH,600,8000,3000"));
		sound("Units\\Human\\Peasant\\PeasantDeath.ogg");
		final EventObjectEmitterObject event = event("DPES");
		assertEquals(1, event.decodedBuffers.size());
		assertEquals(0.5f, event.volume);
		assertEquals(1f, event.pitch);
		assertEquals(0f, event.pitchVariance);
		assertEquals(3, event.channel);
		assertEquals(500f, event.minDistance);
		assertEquals(7000f, event.distanceCutoff);
	}

	/** Neither row gives a volume or a pitch: it is played as its file is, not in silence. */
	@Test
	void aLabelWithoutValuesIsHeard() {
		this.bench.put("UI\\SoundInfo\\AnimSounds.slk", table("SoundName,AnimationEventCode,FileNames",
				"PeasantDeath,DPES,PeasantDeath1"));
		this.bench.put("UI\\SoundInfo\\DialogueHumanBase.slk", table("DialogueLabel,Filepath",
				"PeasantDeath1,Units/Human/Peasant/PeasantDeath.ogg"));
		sound("Units\\Human\\Peasant\\PeasantDeath.ogg");
		final EventObjectEmitterObject event = event("DPES");
		assertEquals(1f, event.volume);
		assertEquals(1f, event.pitch);
	}

	private void deathsWithOneOfTheHdLook() {
		this.bench.put("UI\\SoundInfo\\AnimSounds.slk", table(EVENTS,
				"FootmanDeath,DFOO,FootmanDeath1+FootmanDeath2,,127,1,0,5,WANT3D,600,8000,"));
		this.bench.put("UI\\SoundInfo\\DialogueHumanBase.slk", table("DialogueLabel,Filepath,Flags",
				"FootmanDeath1,Units/Human/Footman/FootmanDeath.ogg,",
				"FootmanDeath2,Units/Human/Footman/FootmanDeath2.ogg,HD_ONLY"));
		sound("Units\\Human\\Footman\\FootmanDeath.ogg");
		sound("Units\\Human\\Footman\\FootmanDeath2.ogg");
	}

	@Test
	void aLabelOfTheHdLookIsLeftOutInTheClassicOne() {
		deathsWithOneOfTheHdLook();
		assertEquals(1, event("DFOO").decodedBuffers.size());
		assertEquals("[units\\human\\footman\\footmandeath.ogg]", prefetched());
		assertEquals("[]", DataErrors.entries().toString());
	}

	@Test
	void aLabelOfTheHdLookIsPlayedInThatLook() {
		deathsWithOneOfTheHdLook();
		this.bench.put("_hd.w3mod\\units\\human\\footman\\footman.mdx", new byte[] { 1 });
		this.bench.viewer.dataSource = LayeredDataSource.wrap(this.bench.viewer.dataSource, GraphicsSet.REFORGED, "enus");
		assertEquals(2, event("DFOO").decodedBuffers.size());
	}

	@Test
	void theOlderTablesReadAsBefore() {
		this.bench.put("UI\\SoundInfo\\AnimLookups.slk", table("AnimSoundEvent,SoundLabel", "DPES,PeasantDeath"));
		this.bench.put("UI\\SoundInfo\\AnimSounds.slk", table(
				"SoundName,FileNames,DirectoryBase,Volume,Pitch,PitchVariance,Channel,Flags,MinDistance,MaxDistance,DistanceCutoff",
				"PeasantDeath,PeasantDeath.wav,Units\\Human\\Peasant\\,127,1,1,5,WANT3D,600,8000,3000"));
		// not asked for a name that is a file
		this.bench.put("UI\\SoundInfo\\DialogueHumanBase.slk", table(LABELS, "PeasantDeath.wav,Other.wav,1,1,1,1,_,1,1,1"));
		sound("Units\\Human\\Peasant\\PeasantDeath.wav");
		final EventObjectEmitterObject event = event("DPES");
		assertEquals(1, event.decodedBuffers.size());
		assertEquals("[units\\human\\peasant\\peasantdeath.wav]", prefetched());
		assertEquals(3000f, event.distanceCutoff);
	}

	@Test
	void aBareNameThatIsNoLabelIsAFileAsBefore() {
		this.bench.put("UI\\SoundInfo\\AnimSounds.slk", table(EVENTS, "Step,STEP,OwnStep,,127,1,0,5,_,600,8000,3000"));
		sound("OwnStep.wav");
		assertEquals(1, event("STEP").decodedBuffers.size());
	}

	@Test
	void aNameThatLeadsNowhereIsTold() {
		this.bench.put("UI\\SoundInfo\\AnimSounds.slk", table(EVENTS, "Step,STEP,OwnStep,,127,1,0,5,_,600,8000,3000"));
		assertEquals(0, event("STEP").decodedBuffers.size());
		assertEquals("[missing sound: OwnStep.wav]", DataErrors.entries().toString());
	}
}
