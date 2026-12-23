package com.etheller.warsmash.movie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.parsers.fdf.BoxFont;

/** The letters of a movie's captions are drawn before the first caption, and not by the thread that shows the movie. */
class MovieCaptionFontTest {
	private static final int SIZE = 20;

	@TempDir
	Path folder;
	private final AtomicInteger glCalls = new AtomicInteger();
	private Application app;
	private com.badlogic.gdx.Files files;
	private Graphics graphics;
	private Input input;
	private GL20 gl;
	private GL20 gl20;

	@BeforeEach
	void open() {
		this.app = Gdx.app;
		this.files = Gdx.files;
		this.graphics = Gdx.graphics;
		this.input = Gdx.input;
		this.gl = Gdx.gl;
		this.gl20 = Gdx.gl20;
		GdxNativesLoader.load();
		final InvocationHandler nothing = (proxy, method, arguments) -> {
			final Class<?> type = method.getReturnType();
			return type == int.class ? (Object) 480 : type == boolean.class ? (Object) false
					: type == float.class ? (Object) 0f : null;
		};
		Gdx.gl20 = stub(GL20.class, (proxy, method, arguments) -> {
			this.glCalls.incrementAndGet();
			if (method.getName().equals("glGetShaderiv") || method.getName().equals("glGetProgramiv")) {
				final int asked = (Integer) arguments[1];
				((IntBuffer) arguments[2]).put(0,
						(asked == GL20.GL_COMPILE_STATUS) || (asked == GL20.GL_LINK_STATUS) ? 1 : 0);
			}
			return nothing.invoke(proxy, method, arguments);
		});
		Gdx.gl = Gdx.gl20;
		Gdx.graphics = stub(Graphics.class, nothing);
		Gdx.input = stub(Input.class, nothing);
		Gdx.files = stub(com.badlogic.gdx.Files.class,
				(proxy, method, arguments) -> method.getName().equals("absolute")
						? BoxFont.handle(new File((String) arguments[0]))
						: method.getReturnType() == FileHandle.class
								? new FileHandle(this.folder.resolve((String) arguments[0]).toFile())
								: nothing.invoke(proxy, method, arguments));
		Gdx.app = stub(Application.class, (proxy, method, arguments) -> {
			if (method.getName().equals("postRunnable")) {
				((Runnable) arguments[0]).run();
				return null;
			}
			return method.getName().equals("getType") ? Application.ApplicationType.HeadlessDesktop
					: nothing.invoke(proxy, method, arguments);
		});
	}

	@AfterEach
	void close() {
		Gdx.app = this.app;
		Gdx.files = this.files;
		Gdx.graphics = this.graphics;
		Gdx.input = this.input;
		Gdx.gl = this.gl;
		Gdx.gl20 = this.gl20;
	}

	private static <T> T stub(final Class<T> type, final InvocationHandler handler) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler));
	}

	private File font(final String name, final char... letters) throws IOException {
		final int[][] metrics = new int[letters.length][];
		Arrays.fill(metrics, new int[] { 80, 300, 460 });
		final Path file = this.folder.resolve(name);
		Files.write(file, new BoxFont(letters, metrics).bytes());
		return file.toFile();
	}

	private File captions(final String text) throws IOException {
		final Path file = this.folder.resolve("movie.srt");
		Files.write(file, ("1\n00:00:00,100 --> 00:00:09,000\n" + text + "\n").getBytes(StandardCharsets.UTF_8));
		return file.toFile();
	}

	@Test
	void theLettersNeedNoGraphicsContext() throws IOException {
		final List<File> fonts = Arrays.asList(font("latin.ttf", ' ', 'a'), font("both.ttf", ' ', 'a', '\u4e00'));
		final CaptionFont letters = CaptionFont.of(fonts, MovieCaptions.read(captions("a \u4e00")), SIZE);
		assertEquals(0, this.glCalls.get());

		final BitmapFont font = letters.toBitmapFont();
		assertNotNull(font.getData().getGlyph('\u4e00'));
		assertTrue(font.getData().getGlyph('a').width > 0);
		assertEquals(1, font.getRegions().size);
		font.dispose();
	}

	@Test
	void theFontIsChosenAsTheMovieStartsAndOnAnotherThread() throws Exception {
		final File font = font("latin.ttf", ' ', 'a');
		final CompletableFuture<Thread> chooser = new CompletableFuture<>();
		final GdxMoviePlayer player = new GdxMoviePlayer(new MovieDecoders() {
			@Override
			public VideoDecoder openVideo(final String codec, final int width, final int height) {
				return new VideoDecoder() {
					@Override
					public void send(final ByteBuffer data, final long frame) {
					}

					@Override
					public int receive(final MoviePicture into) {
						return NOT_YET;
					}

					@Override
					public void close() {
					}
				};
			}

			@Override
			public SoundDecoder openSound(final File file) {
				return null;
			}
		});
		player.play(Collections.singletonList(new Movie("movie", movie(), null, captions("aa"), () -> {
			chooser.complete(Thread.currentThread());
			return Collections.singletonList(font);
		})), () -> {
		});
		try {
			player.render();
			// no picture was decoded, so no caption has been asked for yet
			assertNotSame(Thread.currentThread(), chooser.get(10, TimeUnit.SECONDS));
		}
		finally {
			player.dispose();
		}
	}

	private static byte[] chunk(final String id, final byte[]... parts) {
		int size = 0;
		for (final byte[] part : parts) {
			size += part.length;
		}
		final ByteBuffer chunk = ByteBuffer.allocate(8 + size).order(ByteOrder.LITTLE_ENDIAN);
		chunk.put(id.getBytes(StandardCharsets.US_ASCII)).putInt(size);
		for (final byte[] part : parts) {
			chunk.put(part);
		}
		return chunk.array();
	}

	private static byte[] name(final String name) {
		return name.getBytes(StandardCharsets.US_ASCII);
	}

	/** A movie of a second whose frames are empty. */
	private File movie() throws IOException {
		final ByteBuffer header = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
		header.put(name("vidsVP90")).putInt(20, 1).putInt(24, 24).putInt(32, 24);
		final ByteBuffer format = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN);
		format.putInt(40).putInt(16).putInt(16).putInt(0x180001).put(name("VP90"));
		final ByteArrayOutputStream frames = new ByteArrayOutputStream();
		for (int i = 0; i < 24; i++) {
			frames.write(chunk("00dc", new byte[4]));
		}
		final Path file = this.folder.resolve("movie.avi");
		Files.write(file, chunk("RIFF", name("AVI "),
				chunk("LIST", name("hdrl"),
						chunk("LIST", name("strl"), chunk("strh", header.array()), chunk("strf", format.array()))),
				chunk("LIST", name("movi"), frames.toByteArray())));
		return file.toFile();
	}
}
