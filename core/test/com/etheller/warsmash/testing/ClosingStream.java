package com.etheller.warsmash.testing;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;

import com.etheller.warsmash.datasources.DataSource;

/** The stream of a file, which tells whether its reader closed it. */
public final class ClosingStream extends InputStream {
	private final InputStream file;
	private final boolean breaks;
	public boolean closed;

	private ClosingStream(final byte[] file, final boolean breaks) {
		this.file = new ByteArrayInputStream(file);
		this.breaks = breaks;
	}

	public static ClosingStream of(final byte[] file) {
		return new ClosingStream(file, false);
	}

	/** A stream whose reading fails after the bytes given. */
	public static ClosingStream breakingAfter(final byte[] file) {
		return new ClosingStream(file, true);
	}

	/** A 1x1 TGA image. */
	public static byte[] tga() {
		return new byte[] { 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 1, 0, 24, 0, 1, 2, 3 };
	}

	/** A data source in which this is every file. */
	public DataSource everyFile() {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "getResourceAsStream":
						return this;
					case "graphicsIndependent":
						return proxy;
					case "has":
						return true;
					default:
						return null;
					}
				});
	}

	@Override
	public int read() throws IOException {
		final int read = this.file.read();
		if ((read < 0) && this.breaks) {
			throw new IOException("broken");
		}
		return read;
	}

	@Override
	public int read(final byte[] b, final int off, final int len) throws IOException {
		final int read = this.file.read(b, off, len);
		if ((read < 0) && this.breaks) {
			throw new IOException("broken");
		}
		return read;
	}

	@Override
	public int available() throws IOException {
		return this.file.available();
	}

	@Override
	public void close() {
		this.closed = true;
	}
}
