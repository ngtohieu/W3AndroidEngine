package com.etheller.warsmash.movie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.launcher.DataManifest;

class MoviesTest {
	@TempDir
	Path folder;

	/** The data of 1.30.4 and 1.31.1 keeps one VP9 AVI without a width in its name, and MP3 sound. */
	@Test
	void theSingleMovieBeforeReforgedIsFound() throws IOException {
		write("Movies/HumanOp.avi", avi("VP90"));
		write("Movies/Audio/HumanOp.mp3", new byte[4]);
		final Movie movie = Movies.find(data(), "HumanOp", 1920);
		assertNotNull(movie);
		assertEquals("HumanOp.avi", movie.getVideo().getName());
		assertEquals("HumanOp.mp3", movie.getAudio().getName());
		assertFalse(Movies.needsNewerData(data(), "HumanOp"));
	}

	@Test
	void aCopyOfTheScreensWidthComesFirst() throws IOException {
		write("Movies/HumanOp.avi", avi("VP90"));
		write("Movies/HumanOp_640.avi", avi("VP90"));
		assertEquals("HumanOp_640.avi", Movies.find(data(), "HumanOp", 640).getVideo().getName());
	}

	@AfterEach
	void forgetTheOldVideoSupport() {
		Movies.setOldVideoSupport(null);
	}

	/** The old games name the movie .mpq and keep its sound inside. */
	@Test
	void theDivxMoviesPlayWhereThePlatformDecodesThem() throws IOException {
		write("Movies/HumanOp.avi", avi("BLZ0"));
		write("Movies/IntroX.mpq", avi("BLZ0"));
		Movies.setOldVideoSupport(() -> true);
		for (final String name : new String[] { "HumanOp", "IntroX" }) {
			final Movie movie = Movies.find(data(), name, 1920);
			assertNotNull(movie, name);
			assertEquals(movie.getVideo(), movie.getAudio(), name);
			assertFalse(Movies.needsNewerData(data(), name), name);
		}
	}

	@Test
	void theDivxMoviesAreLeftOutWithoutADecoder() throws IOException {
		write("Movies/HumanOp.avi", avi("BLZ0"));
		write("Movies/IntroX.mpq", avi("BLZ0"));
		for (final String name : new String[] { "HumanOp", "IntroX" }) {
			assertNull(Movies.find(data(), name, 1920), name);
			assertTrue(Movies.needsNewerData(data(), name), name);
		}
		assertFalse(Movies.needsNewerData(data(), "NeverMade"));
	}

	@Test
	void aPackageOfAnOldGameHoldsNoMovies() throws IOException {
		write(DataManifest.MANIFEST, "format=2\nsource=mpq\n".getBytes(StandardCharsets.UTF_8));
		assertTrue(Movies.needsNewerData(data(), "HumanOp"));
	}

	@Test
	void aPackageOfANewerGameWithoutMoviesIsNotCalledOld() throws IOException {
		write(DataManifest.MANIFEST, "format=2\nsource=casc\n".getBytes(StandardCharsets.UTF_8));
		assertFalse(Movies.needsNewerData(data(), "HumanOp"));
	}

	private DataSource data() {
		return new FolderDataSource(this.folder);
	}

	private void write(final String path, final byte[] bytes) throws IOException {
		final File file = this.folder.resolve(path).toFile();
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), bytes);
	}

	/** An AVI with a video stream of the codec and no frames. */
	private static byte[] avi(final String codec) {
		final ByteBuffer strh = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
		strh.put(ascii("vids"));
		strh.putInt(20, 1).putInt(24, 24);
		final ByteBuffer strf = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN);
		strf.putInt(0, 40).putInt(4, 800).putInt(8, 368);
		strf.position(16);
		strf.put(ascii(codec));
		final byte[] strl = list("strl", chunk("strh", strh.array()), chunk("strf", strf.array()));
		final byte[] body = join(list("hdrl", strl), list("movi"));
		return join(ascii("RIFF"), size(body.length + 4), ascii("AVI "), body);
	}

	private static byte[] list(final String type, final byte[]... parts) {
		return chunk("LIST", join(ascii(type), join(parts)));
	}

	private static byte[] chunk(final String id, final byte[] data) {
		return join(ascii(id), size(data.length), data);
	}

	private static byte[] size(final int value) {
		return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
	}

	private static byte[] ascii(final String text) {
		return text.getBytes(StandardCharsets.US_ASCII);
	}

	private static byte[] join(final byte[]... parts) {
		int length = 0;
		for (final byte[] part : parts) {
			length += part.length;
		}
		final ByteBuffer all = ByteBuffer.allocate(length);
		for (final byte[] part : parts) {
			all.put(part);
		}
		return all.array();
	}
}
