package com.etheller.warsmash.units.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.util.DataErrors;

/** The texts of a string table: which numbers have one, and which text it is. */
class WTSFileTextsTest {
	private static WTSFile parse(final String text) throws IOException {
		return new WTSFile(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void aMissingNumberIsAnEmptyTextAndOneThatIsThereTwiceTheFirst() throws IOException {
		final WTSFile strings = parse("STRING 1\n{\nOne\n}\nSTRING 3\n{\nThree\n}\nSTRING 1\n{\nAgain\n}\n");
		assertEquals("One", WTS.resolve(strings, "TRIGSTR_001"));
		assertEquals("", WTS.resolve(strings, "TRIGSTR_002"));
		assertEquals("Three", WTS.resolve(strings, "TRIGSTR_003"));
	}

	/** A text that names a string is that text, so that strings naming each other do not go round. */
	@Test
	void aTextThatNamesAnotherStringStaysAsItIs() throws IOException {
		final WTSFile strings = parse("STRING 1\n{\nTRIGSTR_002\n}\nSTRING 2\n{\nTRIGSTR_001\n}\n");
		assertEquals("TRIGSTR_002", WTS.resolve(strings, "TRIGSTR_001"));
		assertEquals("TRIGSTR_001", WTS.resolve(strings, "TRIGSTR_002"));
	}

	@Test
	void aVeryLongTextIsReadWhole() throws IOException {
		final char[] letters = new char[3_000_000];
		Arrays.fill(letters, '\u00e9');
		final String text = new String(letters);
		final StringBuilder lines = new StringBuilder("line");
		for (int i = 0; i < 20_000; i++) {
			lines.append("\nline ").append(i);
		}
		final WTSFile strings = parse("STRING 1\n{\n" + text + "\n}\nSTRING 2\n{\n" + lines + "\n}\n");
		assertEquals(text, strings.get(1));
		assertEquals(lines.toString(), strings.get(2));
	}

	/** A big map's table has millions of letters, and is read several times on the way into the game. */
	@Test
	void theTableIsReadInBlocks() throws IOException {
		final StringBuilder table = new StringBuilder();
		for (int i = 0; i < 2000; i++) {
			table.append("STRING ").append(i).append("\r\n{\r\nText ").append(i).append("\r\nmore\r\n}\r\n\r\n");
		}
		final AtomicInteger reads = new AtomicInteger();
		final WTSFile strings = new WTSFile(new StringReader(table.toString()) {
			@Override
			public int read() throws IOException {
				reads.incrementAndGet();
				return super.read();
			}

			@Override
			public int read(final char[] into, final int offset, final int length) throws IOException {
				reads.incrementAndGet();
				return super.read(into, offset, length);
			}
		});
		// wherever a block ends, inside a text or between the two letters of a line end
		for (int i = 0; i < 2000; i++) {
			assertEquals("Text " + i + "\r\nmore", strings.get(i));
		}
		assertTrue(reads.get() < 20, reads + " reads");
	}

	@Test
	void aTableEndsWithOrWithoutALineEnd() throws IOException {
		for (final String end : new String[] { "", "\n", "\r", "\r\n", "\n\n" }) {
			assertEquals("One", parse("STRING 1\n{\nOne\n}" + end).get(1));
		}
		for (final String empty : new String[] { "", "\uFEFF", "\n" }) {
			assertNull(parse(empty).get(1));
		}
	}

	@Test
	void lineEndsOfAnyKindAndAByteOrderMarkMakeNoDifference() throws IOException {
		final String table = "STRING 0\n{\nFirst\n}\n\nSTRING 1\n// a remark\n{\nTwo\n\nlines\n}\n";
		for (final String mark : new String[] { "", "\uFEFF" }) {
			for (final String end : new String[] { "\n", "\r\n", "\r" }) {
				final WTSFile strings = parse(mark + table.replace("\n", end));
				assertEquals("First", strings.get(0));
				assertEquals("Two\n\nlines".replace("\n", end), strings.get(1));
			}
		}
	}

	/** The next text ends an unclosed one; the last has no end and is left out, which the log says once. */
	@Test
	void aTextThatIsNotClosedIsNamedInTheLog(@TempDir final Path folder) throws IOException {
		final String table = "STRING 1\n{\nOne\n}\nSTRING 2\n{\nTwo\nSTRING 3\n{\nThree\n}\nSTRING 4\n{\nFour\n";
		Files.write(folder.resolve("war3map.wts"), table.getBytes(StandardCharsets.UTF_8));
		Files.write(folder.resolve("war3campaign.wts"), "STRING 1\n{\nOne\n}\n".getBytes(StandardCharsets.UTF_8));
		final FolderDataSource source = new FolderDataSource(folder);
		DataErrors.clear();
		final WTS strings = WTSFile.read(source, "war3map.wts");
		assertEquals("[bad data entry: war3map.wts]", DataErrors.entries().toString());
		assertEquals("One", strings.get(1));
		assertEquals("Two\nSTRING 3\n{\nThree", strings.get(2));
		assertNull(strings.get(3));
		assertNull(strings.get(4));
		DataErrors.clear();
		assertEquals("One", WTSFile.read(source, "war3campaign.wts").get(1));
		assertSame(WTS.DO_NOTHING, WTSFile.read(source, "none.wts"));
		assertEquals(0, DataErrors.size());
	}

	/** Cut anywhere, a table has the texts that stand whole before the cut, and no other. */
	@Test
	void aCutTableKeepsTheTextsBeforeTheCut() throws IOException {
		final byte[] file = "\uFEFFSTRING 1\r\n{\r\nOne\r\n}\r\nSTRING 2\r\n{\r\nTw\u00f6\r\n}\r\nSTRING 3\r\n{\r\nThree\r\n}\r\n"
				.getBytes(StandardCharsets.UTF_8);
		int closed = 0;
		for (int length = 0; length <= file.length; length++) {
			if ((length > 0) && (file[length - 1] == '}')) {
				closed++;
			}
			final WTSFile strings = new WTSFile(new ByteArrayInputStream(file, 0, length));
			assertEquals(closed >= 1 ? "One" : null, strings.get(1), "cut to " + length);
			assertEquals(closed >= 2 ? "Tw\u00f6" : null, strings.get(2), "cut to " + length);
			assertEquals(closed >= 3 ? "Three" : null, strings.get(3), "cut to " + length);
		}
	}
}
