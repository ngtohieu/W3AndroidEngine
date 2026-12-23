package com.etheller.warsmash.launcher;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * The text of a CustomKeys.txt, line by line, so that a key can be changed in it while everything else keeps its bytes:
 * the file is often another tool's, with notes, button positions and tips of its own.
 */
final class CustomKeysText {
	private static final String NOTE = "//";
	private static final String NEW_LINE = "\r\n";
	private static final char MARK = '\uFEFF';

	/** What is told of each key the text holds, in the order of the lines: a later one takes the place of an earlier. */
	interface Keys {
		void key(String section, String field, String key);
	}

	private static final class Line {
		/** With its line end. */
		private String text;
		/** The name of the section it opens or stands in; null before the first. */
		private String section;
		private boolean header;
		/** Hotkey, Researchhotkey or Unhotkey; null for any other line. */
		private String field;
		/** Where the value starts in the text and where the note behind it, or the line end, does. */
		private int valueStart;
		private int valueEnd;
	}

	private final List<Line> lines = new ArrayList<>();
	/** UTF-16 when the byte order mark says so; else a character for each byte, whatever character set it is. */
	private final Charset charset;
	private final String newLine;

	CustomKeysText(final byte[] bytes) {
		this.charset = charsetOf(bytes);
		final String text = new String(bytes, this.charset);
		String end = null;
		String section = null;
		for (int start = 0; start < text.length();) {
			int stop = start;
			while ((stop < text.length()) && (text.charAt(stop) != '\n') && (text.charAt(stop) != '\r')) {
				stop++;
			}
			int next = Math.min(stop + 1, text.length());
			if (text.startsWith(NEW_LINE, stop)) {
				next++;
			}
			if ((end == null) && (next > stop)) {
				end = text.substring(stop, next);
			}
			final Line line = parse(text.substring(start, next), section);
			section = line.section;
			this.lines.add(line);
			start = next;
		}
		this.newLine = end == null ? NEW_LINE : end;
	}

	private static Charset charsetOf(final byte[] bytes) {
		if (bytes.length >= 2) {
			final int mark = ((bytes[0] & 0xFF) << 8) | (bytes[1] & 0xFF);
			if (mark == 0xFFFE) {
				return StandardCharsets.UTF_16LE;
			}
			if (mark == 0xFEFF) {
				return StandardCharsets.UTF_16BE;
			}
		}
		return StandardCharsets.ISO_8859_1;
	}

	private Line parse(final String text, final String section) {
		final Line line = new Line();
		line.text = text;
		line.section = section;
		final int note = text.indexOf(NOTE);
		final int end = note < 0 ? withoutLineEnd(text) : note;
		final String content = plain(text.substring(0, end));
		if (content.startsWith("[") && content.endsWith("]")) {
			line.header = true;
			line.section = content.substring(1, content.length() - 1).trim();
			return line;
		}
		final int equals = text.indexOf('=');
		if ((section != null) && (equals > 0) && (equals < end)) {
			line.field = keyField(plain(text.substring(0, equals)));
			line.valueStart = equals + 1;
			line.valueEnd = end;
		}
		return line;
	}

	private static int withoutLineEnd(final String text) {
		int end = text.length();
		while ((end > 0) && ((text.charAt(end - 1) == '\n') || (text.charAt(end - 1) == '\r'))) {
			end--;
		}
		return end;
	}

	private static String keyField(final String name) {
		for (final String field : Arrays.asList(CustomKeys.HOTKEY, CustomKeys.RESEARCH, CustomKeys.OFF)) {
			if (field.equalsIgnoreCase(name)) {
				return field;
			}
		}
		return null;
	}

	/** A part of the text as it is read. */
	private String plain(final String part) {
		final String decoded = this.charset == StandardCharsets.ISO_8859_1
				? new String(part.getBytes(this.charset), StandardCharsets.UTF_8)
				: part;
		return decoded.replace(String.valueOf(MARK), "").trim();
	}

	/** The other way round; throws for what cannot be written, for which getBytes puts a "?". */
	private String raw(final String plain) throws CharacterCodingException {
		final boolean bytes = this.charset == StandardCharsets.ISO_8859_1;
		final ByteBuffer written = (bytes ? StandardCharsets.UTF_8 : this.charset).newEncoder()
				.encode(CharBuffer.wrap(plain));
		return bytes ? this.charset.decode(written).toString() : plain;
	}

	void read(final Keys keys) {
		for (final Line line : this.lines) {
			if (line.field != null) {
				final String value = plain(line.text.substring(line.valueStart, line.valueEnd));
				final int comma = value.indexOf(',');
				keys.key(line.section, line.field, (comma >= 0 ? value.substring(0, comma) : value).trim());
			}
		}
	}

	/** Gives a command its key: in the line that counts, else in a new one of its section, else in a new section. */
	void set(final String section, final String field, final String key) throws CharacterCodingException {
		int sectionLine = -1;
		for (int i = this.lines.size() - 1; i >= 0; i--) {
			final Line line = this.lines.get(i);
			if (!section.equalsIgnoreCase(line.section)) {
				continue;
			}
			if (field.equals(line.field)) {
				setValue(line, key);
				return;
			}
			// The first found from the end: the notes after it often belong to the section that follows.
			if ((sectionLine < 0) && (line.header || isField(line))) {
				sectionLine = i;
			}
		}
		if (sectionLine < 0) {
			endLastLine();
			if (!this.lines.isEmpty() && !isBlank(this.lines.get(this.lines.size() - 1))) {
				add(this.lines.size(), this.newLine, null);
			}
			sectionLine = this.lines.size();
			add(sectionLine, "[" + raw(section) + "]" + this.newLine, null);
			add(sectionLine + 1, this.newLine, section);
		}
		else if (sectionLine == (this.lines.size() - 1)) {
			endLastLine();
		}
		add(sectionLine + 1, field + "=" + raw(key) + this.newLine, section);
	}

	private void add(final int at, final String text, final String section) {
		this.lines.add(at, parse(text, section));
	}

	private void endLastLine() {
		if (!this.lines.isEmpty()) {
			final Line last = this.lines.get(this.lines.size() - 1);
			if (withoutLineEnd(last.text) == last.text.length()) {
				last.text += this.newLine;
			}
		}
	}

	private boolean isField(final Line line) {
		final int equals = line.text.indexOf('=');
		final int note = line.text.indexOf(NOTE);
		return (equals > 0) && ((note < 0) || (equals < note));
	}

	private boolean isBlank(final Line line) {
		return plain(line.text).isEmpty();
	}

	/** An ability's value can name a key for each level; they all get the new one. */
	private void setValue(final Line line, final String key) throws CharacterCodingException {
		final String value = line.text.substring(line.valueStart, line.valueEnd);
		int from = 0;
		while ((from < value.length()) && (value.charAt(from) <= ' ')) {
			from++;
		}
		int to = value.length();
		while ((to > from) && (value.charAt(to - 1) <= ' ')) {
			to--;
		}
		final StringBuilder keys = new StringBuilder(raw(key));
		for (int i = from; i < to; i++) {
			if (value.charAt(i) == ',') {
				keys.append(',').append(raw(key));
			}
		}
		String rest = value.substring(to) + line.text.substring(line.valueEnd);
		if (rest.startsWith("/") && key.endsWith("/")) {
			// The key itself would begin the note.
			rest = " " + rest;
		}
		final Line changed = parse(line.text.substring(0, line.valueStart) + value.substring(0, from) + keys + rest,
				line.section);
		line.text = changed.text;
		line.valueEnd = changed.valueEnd;
	}

	/** Takes a command's key away wherever the text names one. */
	void remove(final String section, final String field) {
		for (int i = this.lines.size() - 1; i >= 0; i--) {
			final Line line = this.lines.get(i);
			if (field.equals(line.field) && section.equalsIgnoreCase(line.section)) {
				removeKey(i);
				i = Math.min(i, this.lines.size());
			}
		}
	}

	void removeAll() {
		for (int i = this.lines.size() - 1; i >= 0; i--) {
			if (this.lines.get(i).field != null) {
				removeKey(i);
				i = Math.min(i, this.lines.size());
			}
		}
	}

	/** The note behind the key stays in its place; a section that held nothing else goes with it. */
	private void removeKey(final int at) {
		final Line line = this.lines.get(at);
		if (line.valueEnd < withoutLineEnd(line.text)) {
			this.lines.set(at, parse(line.text.substring(line.valueEnd), line.section));
			return;
		}
		this.lines.remove(at);
		int first = at - 1;
		while (isBlank(this.lines.get(first))) {
			first--;
		}
		int end = at;
		while ((end < this.lines.size()) && isBlank(this.lines.get(end))) {
			end++;
		}
		final Line header = this.lines.get(first);
		if (header.header && !header.text.contains(NOTE)
				&& ((end == this.lines.size()) || this.lines.get(end).header)) {
			this.lines.subList(first, end).clear();
			final String mark = this.charset == StandardCharsets.ISO_8859_1 ? "\u00ef\u00bb\u00bf" : String.valueOf(MARK);
			if (header.text.startsWith(mark) && !this.lines.isEmpty()) {
				this.lines.get(0).text = mark + this.lines.get(0).text;
			}
		}
	}

	/** Takes this line out wherever it stands but at the top, where the byte order mark may be. */
	void removeLine(final String content) {
		if ((this.lines.size() == 1) && this.lines.get(0).text.trim().equals(content)) {
			this.lines.clear();
			return;
		}
		for (int i = this.lines.size() - 1; i > 0; i--) {
			if (plain(this.lines.get(i).text).equals(content)) {
				this.lines.remove(i);
			}
		}
	}

	void addLine(final String content) throws CharacterCodingException {
		endLastLine();
		add(this.lines.size(), raw(content) + this.newLine, null);
	}

	/** Whether nothing but space is left. */
	boolean isEmpty() {
		for (final Line line : this.lines) {
			if (!isBlank(line)) {
				return false;
			}
		}
		return true;
	}

	byte[] bytes() {
		final StringBuilder text = new StringBuilder();
		for (final Line line : this.lines) {
			text.append(line.text);
		}
		return text.toString().getBytes(this.charset);
	}

	/** Changes the keys named, a null one is taken away. */
	void apply(final Map<String, Map<String, String>> changes) throws CharacterCodingException {
		for (final Map.Entry<String, Map<String, String>> section : changes.entrySet()) {
			for (final Map.Entry<String, String> field : section.getValue().entrySet()) {
				if (field.getValue() == null) {
					remove(section.getKey(), field.getKey());
				}
				else {
					set(section.getKey(), field.getKey(), field.getValue());
				}
			}
		}
	}
}
