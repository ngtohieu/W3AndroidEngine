package com.etheller.warsmash.units.custom;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.War3ID;
import com.google.common.io.LittleEndianDataOutputStream;

/**
 * Inspired by PitzerMike's obj.h, without a lot of immediate focus on Java
 * conventions. I will probably get it converted over to Java conventions once I
 * have a working replica of his obj.h code.
 *
 * @author Eric
 *
 */
public final class War3ObjectDataChangeset {
	public static final int VAR_TYPE_INT = 0;
	public static final int VAR_TYPE_REAL = 1;
	public static final int VAR_TYPE_UNREAL = 2;
	public static final int VAR_TYPE_STRING = 3;
	public static final int VAR_TYPE_BOOLEAN = 4;
	public static final int MAX_STR_LEN = 1024;
	private static final Set<War3ID> UNIT_ID_SET;
	private static final Set<War3ID> ABILITY_ID_SET;
	static {
		final HashSet<War3ID> unitHashSet = new HashSet<>();
		unitHashSet.add(War3ID.fromString("ubpx"));
		unitHashSet.add(War3ID.fromString("ubpy"));
		unitHashSet.add(War3ID.fromString("ides"));
		unitHashSet.add(War3ID.fromString("uhot"));
		unitHashSet.add(War3ID.fromString("unam"));
		unitHashSet.add(War3ID.fromString("ureq"));
		unitHashSet.add(War3ID.fromString("urqa"));
		unitHashSet.add(War3ID.fromString("utip"));
		unitHashSet.add(War3ID.fromString("utub"));
		UNIT_ID_SET = unitHashSet;
		final HashSet<War3ID> abilHashSet = new HashSet<>();
		abilHashSet.add(War3ID.fromString("irc2"));
		abilHashSet.add(War3ID.fromString("irc3"));
		abilHashSet.add(War3ID.fromString("bsk1"));
		abilHashSet.add(War3ID.fromString("bsk2"));
		abilHashSet.add(War3ID.fromString("bsk3"));
		abilHashSet.add(War3ID.fromString("coau"));
		abilHashSet.add(War3ID.fromString("coa1"));
		abilHashSet.add(War3ID.fromString("coa2"));
		abilHashSet.add(War3ID.fromString("cyc1"));
		abilHashSet.add(War3ID.fromString("dcp1"));
		abilHashSet.add(War3ID.fromString("dcp2"));
		abilHashSet.add(War3ID.fromString("dvm1"));
		abilHashSet.add(War3ID.fromString("dvm2"));
		abilHashSet.add(War3ID.fromString("dvm3"));
		abilHashSet.add(War3ID.fromString("dvm4"));
		abilHashSet.add(War3ID.fromString("dvm5"));
		abilHashSet.add(War3ID.fromString("exh1"));
		abilHashSet.add(War3ID.fromString("exhu"));
		abilHashSet.add(War3ID.fromString("fak1"));
		abilHashSet.add(War3ID.fromString("fak2"));
		abilHashSet.add(War3ID.fromString("fak3"));
		abilHashSet.add(War3ID.fromString("hwdu"));
		abilHashSet.add(War3ID.fromString("inv1"));
		abilHashSet.add(War3ID.fromString("inv2"));
		abilHashSet.add(War3ID.fromString("inv3"));
		abilHashSet.add(War3ID.fromString("inv4"));
		abilHashSet.add(War3ID.fromString("inv5"));
		abilHashSet.add(War3ID.fromString("liq1"));
		abilHashSet.add(War3ID.fromString("liq2"));
		abilHashSet.add(War3ID.fromString("liq3"));
		abilHashSet.add(War3ID.fromString("liq4"));
		abilHashSet.add(War3ID.fromString("mim1"));
		abilHashSet.add(War3ID.fromString("mfl1"));
		abilHashSet.add(War3ID.fromString("mfl2"));
		abilHashSet.add(War3ID.fromString("mfl3"));
		abilHashSet.add(War3ID.fromString("mfl4"));
		abilHashSet.add(War3ID.fromString("mfl5"));
		abilHashSet.add(War3ID.fromString("tpi1"));
		abilHashSet.add(War3ID.fromString("tpi2"));
		abilHashSet.add(War3ID.fromString("spl1"));
		abilHashSet.add(War3ID.fromString("spl2"));
		abilHashSet.add(War3ID.fromString("irl1"));
		abilHashSet.add(War3ID.fromString("irl2"));
		abilHashSet.add(War3ID.fromString("irl3"));
		abilHashSet.add(War3ID.fromString("irl4"));
		abilHashSet.add(War3ID.fromString("irl5"));
		abilHashSet.add(War3ID.fromString("idc1"));
		abilHashSet.add(War3ID.fromString("idc2"));
		abilHashSet.add(War3ID.fromString("idc3"));
		abilHashSet.add(War3ID.fromString("imo1"));
		abilHashSet.add(War3ID.fromString("imo2"));
		abilHashSet.add(War3ID.fromString("imo3"));
		abilHashSet.add(War3ID.fromString("imou"));
		abilHashSet.add(War3ID.fromString("ict1"));
		abilHashSet.add(War3ID.fromString("ict2"));
		abilHashSet.add(War3ID.fromString("isr1"));
		abilHashSet.add(War3ID.fromString("isr2"));
		abilHashSet.add(War3ID.fromString("ipv1"));
		abilHashSet.add(War3ID.fromString("ipv2"));
		abilHashSet.add(War3ID.fromString("ipv3"));
		abilHashSet.add(War3ID.fromString("mec1"));
		abilHashSet.add(War3ID.fromString("spb1"));
		abilHashSet.add(War3ID.fromString("spb2"));
		abilHashSet.add(War3ID.fromString("spb3"));
		abilHashSet.add(War3ID.fromString("spb4"));
		abilHashSet.add(War3ID.fromString("spb5"));
		abilHashSet.add(War3ID.fromString("gra1"));
		abilHashSet.add(War3ID.fromString("gra2"));
		abilHashSet.add(War3ID.fromString("gra3"));
		abilHashSet.add(War3ID.fromString("gra4"));
		abilHashSet.add(War3ID.fromString("gra5"));
		abilHashSet.add(War3ID.fromString("ipmu"));
		abilHashSet.add(War3ID.fromString("flk1"));
		abilHashSet.add(War3ID.fromString("flk2"));
		abilHashSet.add(War3ID.fromString("flk3"));
		abilHashSet.add(War3ID.fromString("flk4"));
		abilHashSet.add(War3ID.fromString("flk5"));
		abilHashSet.add(War3ID.fromString("fbk1"));
		abilHashSet.add(War3ID.fromString("fbk2"));
		abilHashSet.add(War3ID.fromString("fbk3"));
		abilHashSet.add(War3ID.fromString("fbk4"));
		abilHashSet.add(War3ID.fromString("nca1"));
		abilHashSet.add(War3ID.fromString("pxf1"));
		abilHashSet.add(War3ID.fromString("pxf2"));
		abilHashSet.add(War3ID.fromString("mls1"));
		abilHashSet.add(War3ID.fromString("sla1"));
		abilHashSet.add(War3ID.fromString("sla2"));
		ABILITY_ID_SET = abilHashSet;
	}

	private int version;
	private ObjectMap original = new ObjectMap();
	private ObjectMap custom = new ObjectMap();
	private char expected;
	private War3ID lastused;
	private final List<String> problems = new ArrayList<>();
	private IOException damage;

	public char kind;
	public boolean detected;

	public War3ID nameField;

	public War3ObjectDataChangeset() {
		this.version = 2;
		this.kind = 'u';
		this.expected = 'u';
		this.detected = false;
		this.lastused = War3ID.fromString("u~~~");
	}

	public War3ObjectDataChangeset(final char expectedkind) {
		this.version = 2;
		this.kind = 'u';
		this.expected = expectedkind;
		this.detected = false;
		this.lastused = War3ID.fromString("u~~~");
	}

	public boolean detectKind(final War3ID chid) {
		if (UNIT_ID_SET.contains(chid)) {
			this.kind = 'u';
			return false;
		}
		else if (ABILITY_ID_SET.contains(chid)) {
			this.kind = 'a';
		}
		else {
			switch (chid.asStringValue().charAt(0)) {
			case 'f':
				this.kind = 'h';
				break;
			case 'i':
				this.kind = 't';
				break;
			case 'g':
				this.kind = 'q';
				break;
			case 'a':
			case 'u':
			case 'b':
			case 'd':
				this.kind = chid.asStringValue().charAt(0);
				break;
			default:
				this.kind = this.expected;
			}
		}
		return true;
	}

	public char getExpectedKind() {
		return this.expected;
	}

	public War3ID getNameField() {
		final War3ID field = War3ID.fromString("unam");
		char cmp = this.kind;
		if (!this.detected) {
			cmp = this.expected;
		}
		switch (cmp) {
		case 'h':
			this.nameField = field.set(0, 'f');
			break;
		case 't':
			this.nameField = field.set(0, 'u');
			break;
		case 'q':
			this.nameField = field.set(0, 'g');
			break;
		default:
			this.nameField = field.set(0, cmp);
			break;
		}
		return this.nameField;
	}

	/** Whether a change has a level and a data pointer: the file's own kind tells, its first field may be unknown. */
	public boolean extended() {
		switch (this.expected) {
		case 'u':
		case 'h':
		case 'b':
		case 't':
			return false;
		case 'd':
			// Version 1 doodad files (the 1.29 Frozen Throne campaign maps) have no variation and data pointer.
			return this.version >= 2;
		}
		return true;
	}

	// ' ' - '/'
	// ':' - '@'
	// '[' - '`'
	// '{' - '~'
	public char nextchar(final char cur) {
		switch (cur) {
		case '&': // skip ' because often jass parsers don't handle escaped rawcodes like '\''
			return '(';
		case '/': // skip digits
			return ':';
		case '@': // skip capital letters
			return '['; // skip \ for the sam reason like ' ('\\')
		case '[':
			return ']';
		case '_': // skip � and lower case letters (� can't be seen very well)
			return '{';
		case '~': // close circle and restart at !
			return '!';
		default:
			return (char) ((short) cur + 1);
		}
	}

	// we use only special characters to avoid collisions with existing objects
	// the first character must remain unchanged though because it can have a
	// special meaning
	public War3ID getunusedid(final War3ID substitutefor) {
		this.lastused = this.lastused.set(0, substitutefor.charAt(0));
		this.lastused = this.lastused.set(3, nextchar(substitutefor.charAt(3)));
		if (this.lastused.charAt(3) == '!') {
			this.lastused = this.lastused.set(2, nextchar(substitutefor.charAt(2)));
			if (this.lastused.charAt(2) == '!') {
				this.lastused = this.lastused.set(1, nextchar(substitutefor.charAt(1)));
			}
		}
		return this.lastused;
	}

	public void mergetable(final ObjectMap target, final ObjectMap targetCustom, final ObjectMap source,
			final CollisionHandling collisionHandling) {
		final Iterator<Map.Entry<War3ID, ObjectDataChangeEntry>> sourceObjectIterator = source.iterator();
		while (sourceObjectIterator.hasNext()) {
			final Map.Entry<War3ID, ObjectDataChangeEntry> sourceObject = sourceObjectIterator.next();
			if (target.containsKey(sourceObject.getKey())) {
				// obj.cpp: we have a collision
				War3ID oldId;
				War3ID replacementId;

				switch (collisionHandling) {
				case CREATE_NEW_ID:
					oldId = sourceObject.getKey();
					// obj.cpp: get new id until we finally have one that isn't used yet, or we're
					// out of ids
					replacementId = getunusedid(oldId);
					while (!((oldId.charAt(1) == '~') && (oldId.charAt(2) == '~') && (oldId.charAt(3) == '~'))
							&& targetCustom.containsKey(replacementId)) {
						oldId = replacementId;
						replacementId = getunusedid(oldId);
					}
					if (!((oldId.charAt(1) == '~') && (oldId.charAt(2) == '~') && (oldId.charAt(3) == '~'))) {
						sourceObject.getValue().setNewId(replacementId);
						targetCustom.put(replacementId, sourceObject.getValue().clone());
					}
					break;
				case REPLACE:
					// final ObjectDataChangeEntry deleteObject = target.get(sourceObject.getKey());
					target.put(sourceObject.getKey(), sourceObject.getValue().clone());
					break;
				default:// merge
					final ObjectDataChangeEntry targetObject = target.get(sourceObject.getKey());
					for (final Map.Entry<War3ID, List<Change>> sourceUnitField : sourceObject.getValue().getChanges()) {
						for (final Change sourceChange : sourceUnitField.getValue()) {
							List<Change> targetChanges = targetObject.getChanges().get(sourceUnitField.getKey());
							if (targetChanges == null) {
								targetChanges = new ArrayList<>();
							}
							Change bestTargetChange = null;
							for (final Change targetChange : targetChanges) {
								if (targetChange.getLevel() == sourceChange.getLevel()) {
									bestTargetChange = targetChange;
									break;
								}
							}
							if (bestTargetChange != null) {
								bestTargetChange.copyFrom(sourceChange);
							}
							else {
								targetChanges.add(sourceChange.clone());
								if (targetChanges.size() == 1) {
									targetObject.getChanges().add(sourceUnitField.getKey(), targetChanges);
								}
							}
						}
					}
					break;
				}
			}
			else {
				targetCustom.put(sourceObject.getKey(), sourceObject.getValue().clone());
			}
		}
	}

	public static enum CollisionHandling {
		CREATE_NEW_ID, REPLACE, MERGE;
	}

	public void merge(final War3ObjectDataChangeset obj, final CollisionHandling collisionHandling) {
		mergetable(this.original, this.custom, obj.original, collisionHandling);
		mergetable(this.original, this.custom, obj.custom, collisionHandling);
	}

	/**
	 * A table up to the first place that does not read: nothing there tells where the next object starts.
	 */
	private void loadtable(final ObjectDataInput input, final ObjectMap map, final boolean isOriginal, final WTS wts,
			final boolean inlineWTS, final Map<War3ID, War3ID> ids) throws IOException {
		final Set<War3ID> repeated = new HashSet<>();
		final int count = input.readCount("objects");
		for (int i = 0; i < count; i++) {
			input.at(null);
			final War3ID origid = known(ids, input.readId("object"));
			final War3ID newid;
			if (isOriginal) {
				input.at(origid);
				newid = known(ids, new War3ID(input.readIdValue()));
			}
			else {
				newid = known(ids, input.readId("object made from " + origid));
				input.at(newid);
			}
			final War3ID key = isOriginal ? origid : newid;
			ObjectDataChangeEntry object = map.get(key);
			if (object == null) {
				object = new ObjectDataChangeEntry(origid, newid);
				map.put(key, object);
			}
			else {
				if (repeated.add(key)) {
					this.problems.add("object " + key + " is there more than once, its changes are joined");
				}
				// A table read later redefines the custom object on its own base object.
				object.setOldId(origid);
				object.setNewId(newid);
			}
			if (this.version >= 3) {
				final int sets = input.readCount("sets");
				for (int set = 0; set < sets; set++) {
					input.readInt();
				}
				if (sets > 1) {
					this.problems.add("object " + key + " has " + sets + " sets, read as one table of changes");
				}
			}
			// The World Editor keeps an entry with no changes for a standard object whose changes were undone.
			final int ccount = input.readCount("changes");
			for (int j = 0; j < ccount; j++) {
				readChange(input, object, wts, inlineWTS, ids);
			}
		}
	}

	private void readChange(final ObjectDataInput input, final ObjectDataChangeEntry object, final WTS wts,
			final boolean inlineWTS, final Map<War3ID, War3ID> ids) throws IOException {
		final War3ID chid = known(ids, input.readId("field"));
		if (!this.detected) {
			this.detected = detectKind(chid);
		}
		final Change change = new Change();
		change.setId(chid);
		change.setVartype(input.readInt());
		if (extended()) {
			change.setLevel(input.readInt());
			change.setDataptr(input.readInt());
		}
		final List<Change> changes = object.getChanges().getOrMake(chid);
		switch (change.getVartype()) {
		case VAR_TYPE_INT:
		case VAR_TYPE_BOOLEAN:
			change.setLongval(input.readInt());
			break;
		case VAR_TYPE_STRING:
			String value = input.readString(chid);
			if (inlineWTS && (value.length() > 8) && value.startsWith("TRIGSTR_")) {
				value = WTS.resolve(wts, value);
				if (value.length() > MAX_STR_LEN) {
					value = value.substring(0, MAX_STR_LEN - 1);
				}
			}
			// most levels of an ability repeat the targets and buffs of the one before
			final String before = changes.isEmpty() ? null : changes.get(changes.size() - 1).getStrval();
			change.setStrval(value.equals(before) ? before : value);
			break;
		case VAR_TYPE_REAL:
		case VAR_TYPE_UNREAL:
			change.setRealval(Float.intBitsToFloat(input.readInt()));
			break;
		default:
			throw input.damaged("field " + chid + " has the unknown type " + change.getVartype());
		}
		// the id that closes a change says nothing
		input.readInt();
		addChange(changes, change);
	}

	/** One instance of each id, as the same few hundred fields come again in every object. */
	private static War3ID known(final Map<War3ID, War3ID> ids, final War3ID id) {
		final War3ID known = ids.putIfAbsent(id, id);
		return known == null ? id : known;
	}

	/** Adds the change to those of its field; it takes the place of an earlier one of the same level and data pointer. */
	private static void addChange(final List<Change> changes, final Change change) {
		for (int i = 0, n = changes.size(); i < n; i++) {
			final Change known = changes.get(i);
			if ((known.getLevel() == change.getLevel()) && (known.getDataptr() == change.getDataptr())) {
				known.copyFrom(change);
				return;
			}
		}
		changes.add(change);
	}

	/**
	 * Adds the changes of a file to those read before it. A file that is cut or damaged gives what stands before the
	 * place that does not read; {@link #getProblems()} then names that place and its object.
	 *
	 * @return false for a version that is not known, of which nothing is read
	 */
	public boolean load(final InputStream stream, final WTS wts, final boolean inlineWTS) throws IOException {
		this.detected = false;
		this.problems.clear();
		this.damage = null;
		final ObjectDataInput input = new ObjectDataInput(stream);
		final ObjectMap readOriginal = new ObjectMap();
		final ObjectMap readCustom = new ObjectMap();
		final Map<War3ID, War3ID> ids = new HashMap<>();
		try {
			this.version = input.readInt();
			if ((this.version != 1) && (this.version != 2) && (this.version != 3)) {
				this.problems.add("unknown version " + this.version);
				return false;
			}
			loadtable(input, readOriginal, true, wts, inlineWTS, ids);
			loadtable(input, readCustom, false, wts, inlineWTS, ids);
		}
		catch (final ObjectDataInput.DamagedException e) {
			this.damage = e;
			this.problems.add(e.getMessage());
		}
		addRead(this.original, readOriginal);
		addRead(this.custom, readCustom);
		return true;
	}

	/** Why the file read last does not read to its end; null for one that does. */
	public IOException getDamage() {
		return this.damage;
	}

	/** What was wrong with the file read last, a line for each object it concerns; empty for a sound file. */
	public List<String> getProblems() {
		return this.problems;
	}

	/** Adds the tables of a file to those of the files before it, as if they were one file. */
	private static void addRead(final ObjectMap map, final ObjectMap read) {
		for (final Map.Entry<War3ID, ObjectDataChangeEntry> entry : read) {
			final ObjectDataChangeEntry object = entry.getValue();
			final ObjectDataChangeEntry known = map.get(entry.getKey());
			if (known == null) {
				map.put(entry.getKey(), object);
				continue;
			}
			known.setOldId(object.getOldId());
			known.setNewId(object.getNewId());
			for (final Map.Entry<War3ID, List<Change>> changes : object.getChanges()) {
				final List<Change> knownChanges = known.getChanges().getOrMake(changes.getKey());
				for (final Change change : changes.getValue()) {
					addChange(knownChanges, change);
				}
			}
		}
	}

	public boolean load(final File file, final WTS wts, final boolean inlineWTS) throws IOException {
		try (InputStream inputStream = new FileInputStream(file)) {
			final boolean result = load(inputStream, wts, inlineWTS);
			return result;
		}
	}

	public static void inlineWTSTable(final ObjectMap map, final WTS wts) {
		for (final Map.Entry<War3ID, ObjectDataChangeEntry> entry : map.entrySet()) {
			for (final Map.Entry<War3ID, List<Change>> changes : entry.getValue().getChanges()) {
				for (final Change change : changes.getValue()) {
					if ((change.getStrval().length() > 8) && "TRIGSTR_".equals(change.getStrval().substring(0, 8))) {
						change.setStrval(WTS.resolve(wts, change.getStrval()));
						if (change.getStrval().length() > MAX_STR_LEN) {
							change.setStrval(change.getStrval().substring(0, MAX_STR_LEN - 1));
						}
					}
				}
			}
		}
	}

	public void inlineWTS(final WTS wts) {
		inlineWTSTable(this.original, wts);
		inlineWTSTable(this.custom, wts);
	}

	public void reset() {
		reset('u');
	}

	public void reset(final char expectedkind) {
		this.detected = false;
		this.kind = 'u';
		this.lastused = War3ID.fromString("u~~~");
		this.expected = expectedkind;
		this.original.clear();
		this.custom.clear();
	}

	public boolean saveTable(final LittleEndianDataOutputStream outputStream, final ObjectMap map,
			final boolean isOriginal) throws IOException {
		final CharsetEncoder encoder = Charset.forName("utf-8").newEncoder().onMalformedInput(CodingErrorAction.REPLACE)
				.onUnmappableCharacter(CodingErrorAction.REPLACE);
		final CharBuffer charBuffer = CharBuffer.allocate(1024);
		final ByteBuffer byteBuffer = ByteBuffer.allocate(1024);
		final War3ID noid = new War3ID(0);
		int count;
		count = map.size();
		outputStream.writeInt(count);
		for (final Map.Entry<War3ID, ObjectDataChangeEntry> entry : map) {
			final ObjectDataChangeEntry cl = entry.getValue();
			int totalSize = 0;
			for (final Map.Entry<War3ID, List<Change>> changeEntry : cl.getChanges()) {
				totalSize += changeEntry.getValue().size();
			}
			if ((totalSize > 0) || !isOriginal) {
				ParseUtils.writeWar3ID(outputStream, cl.getOldId());
				ParseUtils.writeWar3ID(outputStream, cl.getNewId());
				if (this.version >= 3) {
					outputStream.writeInt(1);
					outputStream.writeInt(0);
				}
				count = totalSize;// cl.getChanges().size();
				outputStream.writeInt(count);
				for (final Map.Entry<War3ID, List<Change>> changes : entry.getValue().getChanges()) {
					for (final Change change : changes.getValue()) {
						ParseUtils.writeWar3ID(outputStream, change.getId());
						outputStream.writeInt(change.getVartype());
						if (extended()) {
							outputStream.writeInt(change.getLevel());
							outputStream.writeInt(change.getDataptr());
						}
						switch (change.getVartype()) {
						case 0:
							outputStream.writeInt(change.getLongval());
							break;
						case 3:
							charBuffer.clear();
							byteBuffer.clear();
							charBuffer.put(change.getStrval());
							charBuffer.flip();
							encoder.encode(charBuffer, byteBuffer, false);
							byteBuffer.flip();
							final byte[] stringBytes = new byte[byteBuffer.remaining() + 1];
							int i = 0;
							while (byteBuffer.hasRemaining()) {
								stringBytes[i++] = byteBuffer.get();
							}
							stringBytes[i] = 0;
							outputStream.write(stringBytes);
							break;
						case 4:
							outputStream.writeInt(change.isBoolval() ? 1 : 0);
							break;
						default:
							outputStream.writeFloat(change.getRealval());
							break;
						}
						ParseUtils.writeWar3ID(outputStream, noid);
					}
				}
			}
		}
		return true;
	}

	public boolean save(final LittleEndianDataOutputStream outputStream, final boolean generateWTS) throws IOException {
		if (generateWTS) {
			throw new UnsupportedOperationException("FAIL cannot generate WTS, needs more code");
		}
		this.version = 2;
		outputStream.writeInt(this.version);
		if (!saveTable(outputStream, this.original, true)) {
			throw new RuntimeException("Failed to save standard unit custom data");
		}
		if (!saveTable(outputStream, this.custom, false)) {
			throw new RuntimeException("Failed to save custom unit custom data");
		}
		return true;
	}

	public ObjectMap getOriginal() {
		return this.original;
	}

	public ObjectMap getCustom() {
		return this.custom;
	}
}
