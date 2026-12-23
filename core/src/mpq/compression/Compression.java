package mpq.compression;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;

import mpq.compression.adpcm.ADPCM;
import mpq.compression.huffman.Huffman;
import mpq.compression.pkware.PKException;
import mpq.compression.pkware.PKExploder;

import com.etheller.warsmash.util.Log;

public class Compression {

	private PKExploder pkexploderDecompress = new PKExploder();
	private Huffman huffmanDecompress = new Huffman();
	private ADPCM adpcmDecompress = new ADPCM(2);
	
	// an array used to cache buffers of various regular sizes to reduce allocation overhead
	private final ByteBuffer[] bufferCache = new ByteBuffer[22];
	
	/*
	 * Compression Masks
	 */
	/* Masks for Compression Type 2 */
	private static final byte FLAG_HUFFMAN = 0x01;
	private static final byte FLAG_DEFLATE = 0x02;
	// 0x04 is unknown
	private static final byte FLAG_IMPLODE = 0x08;
	private static final byte FLAG_BZIP2   = 0x10; // introduced in version 1
	private static final byte FLAG_SPARSE  = 0x20; // introduced in version 2
	private static final byte FLAG_ADPCM1C = 0x40;
	private static final byte FLAG_ADPCM2C =-0x80;
	/* Masks for Compresion Type 3 */
	private static final byte FLAG_LZMA    = 0x12;
	private static final byte FLAG_SPARSE_DEFLATE = FLAG_SPARSE  | FLAG_DEFLATE;
	private static final byte FLAG_SPARSE_BZIP2   = FLAG_SPARSE  | FLAG_BZIP2  ;
	
	/** Deflate makes no more than this many bytes of one. */
	public static final int HIGHEST_RATIO = 1032;
	
	// the order in which the compressions of a sector are undone
	private static final byte[] STEPS = { FLAG_BZIP2, FLAG_IMPLODE, FLAG_DEFLATE, FLAG_HUFFMAN, FLAG_ADPCM2C, FLAG_ADPCM1C };
	private static final int KNOWN_FLAGS = FLAG_BZIP2 | FLAG_IMPLODE | FLAG_DEFLATE | FLAG_HUFFMAN | FLAG_ADPCM2C | FLAG_ADPCM1C;
	
	// Keeps the buffer a sector was stored in for the next one. At the end of an archive it is only as large as the
	// bytes left there, and would cut the next sector off.
	private void keepBuffer(ByteBuffer buffer, int size){
		if( size >= 0 ) bufferCache[size] = buffer.capacity() == 512 << size ? buffer : null;
	}
	
	private ByteBuffer fetchBuffer(int size){
		ByteBuffer out;
		if( size >= 0 ){
			out = bufferCache[size];
			if( out == null ){
				out = ByteBuffer.allocate(512 << size);
				bufferCache[size] = out;
			}
		}else out = ByteBuffer.allocate(-size);
		return out;
	}
	
	/**
	 * Decompresses a sector following compression specification 3 used in version 2 and later MPQs.
	 * 
	 * A lookup table is used to resolve compression.
	 * 
	 * @param in buffer with compressed sector
	 * @param size sector size as bit shift or negative for sectors of irregular size
	 * @return buffer with decompressed sector
	 * @throws DecompressionException when decompression fails
	 */
	public ByteBuffer blockDecompress3(ByteBuffer in, int size) throws DecompressionException{
		byte mask = in.get();
		
		ByteBuffer out = fetchBuffer(size);
		boolean flip = true;
		
		// lookup table for valid compression types
		switch( mask ) {
		case FLAG_DEFLATE:
			sectorInflate(in, out);
			break;
		case FLAG_IMPLODE:
			sectorExplode(in, out);
			break;
		case FLAG_BZIP2:
			sectorBzip2(in, out);
			break;
		case FLAG_SPARSE:
			// TODO add support
			throw new DecompressionException(in, "unsupported compression type: SPARSE");
		case FLAG_LZMA:
			// TODO add support
			throw new DecompressionException(in, "unsupported compression type: LZMA");
		case FLAG_SPARSE_DEFLATE:
			// TODO add support
			throw new DecompressionException(in, "unsupported compression type: SPARSE");
		case FLAG_SPARSE_BZIP2:
			// TODO add support
			throw new DecompressionException(in, "unsupported compression type: SPARSE");
		default:
			throw new DecompressionException(in, "sector has unknown compression");
		}
		
		if( size >= 0 )
			if( flip ){
				in.clear();
				keepBuffer(in, size);
			}else{
				out.clear();
				out = in;
			}
		else
			if( !flip ) out = in;
		
		return out;
	}
	
	/**
	 * Decompresses a sector following compression specification 2 used in version 0 and 1 MPQs.
	 * 
	 * Masks are evaluated in order to undo compression.
	 * 
	 * @param in buffer with compressed sector
	 * @param size sector size as bit shift or negative for sectors of irregular size
	 * @return buffer with decompressed sector
	 * @throws DecompressionException when decompression fails
	 */
	public ByteBuffer blockDecompress2(ByteBuffer in, int size) throws DecompressionException{
		byte mask = in.get();
		if( (mask & KNOWN_FLAGS) == 0 ) throw new DecompressionException(in, "sector has unknown compression");
		
		// The steps pass the data from one buffer to the other. The first is only as large as the stored bytes at the end
		// of an archive, and a later step needs the room of the sector.
		ByteBuffer from = in;
		ByteBuffer to = fetchBuffer(size);
		int room = to.capacity();
		for( byte step : STEPS ){
			if( (mask & step) == 0 ) continue;
			if( to.capacity() < room ) to = ByteBuffer.allocate(room);
			switch( step ){
			case FLAG_BZIP2:
				sectorBzip2(from, to);
				break;
			case FLAG_IMPLODE:
				sectorExplode(from, to);
				break;
			case FLAG_DEFLATE:
				sectorInflate(from, to);
				break;
			case FLAG_HUFFMAN:
				sectorHuffmanExpand(from, to);
				break;
			case FLAG_ADPCM2C:
				sectorADPCMReconstruct(from, to, 2);
				break;
			default:
				sectorADPCMReconstruct(from, to, 1);
			}
			from.clear();
			ByteBuffer unpacked = to;
			to = from;
			from = unpacked;
		}
		if( (mask & FLAG_SPARSE) != 0 )	Log.warn("sparse compression flag present in mpq version that lacked support");
		
		keepBuffer(to, size);
		return from;
	}
	
	/**
	 * Decompresses a sector following compression specification 1 used by imploded blocks.
	 * 
	 * pkware explode is always used on the input. A buffer flip always occurs.
	 * 
	 * @param in buffer with compressed sector
	 * @param size sector size as bit shift or negative for sectors of irregular size
	 * @return buffer with decompressed sector
	 * @throws DecompressionException when decompression fails
	 */
	public ByteBuffer blockDecompress1(ByteBuffer in, int size) throws DecompressionException{
		ByteBuffer out = fetchBuffer(size);
		sectorExplode(in, out);
		in.clear();
		keepBuffer(in, size);
		return out;
	}
	
	private void sectorExplode(ByteBuffer in, ByteBuffer out) throws DecompressionException{
		try {
			pkexploderDecompress.explode(in, out);
		} catch (PKException e) {
			throw new DecompressionException(in, "sector explode exception", e);
		}
		
		out.flip();
	}
	
	private void bzip2Into(ByteBuffer in, ByteBuffer out) throws DecompressionException{
		try (BZip2CompressorInputStream stream = new BZip2CompressorInputStream(
				new ByteArrayInputStream(in.array(), in.position(), in.remaining()))) {
			final byte[] target = out.array();
			int length = 0;
			while( length < target.length ){
				final int read = stream.read(target, length, target.length - length);
				if( read < 0 ) break;
				length+= read;
			}
			out.position(length);
		} catch ( IOException e ) {
			throw new DecompressionException(in, "failed BZIP2 decompression", e);
		}
	}
	
	private void sectorBzip2(ByteBuffer in, ByteBuffer out) throws DecompressionException{
		bzip2Into(in, out);
		out.flip();
	}
	
	private void sectorInflate(ByteBuffer in, ByteBuffer out) throws DecompressionException{
		try {
			// a new inflater is needed for each sector as they cannot be recycled
			Inflater zlibInflater = new Inflater();
			try {
				zlibInflater.setInput(in.array(), in.position(), in.remaining());
				out.position(zlibInflater.inflate(out.array()));
			} finally {
				// releases native zlib memory now instead of whenever the finalizer runs
				zlibInflater.end();
			}
		} catch ( DataFormatException e ) {
			throw new DecompressionException(in, "sector deflae exception", e);
		}
		
		out.flip();
	}
	
	private void sectorHuffmanExpand(ByteBuffer in, ByteBuffer out) throws DecompressionException{
		try {
			huffmanDecompress.Decompress(in, out);
		} catch ( Exception e ) {
			throw new DecompressionException(in, "sector huffman expand exception", e);
		}
		
		out.flip();
	}
	
	private void sectorADPCMReconstruct(ByteBuffer in, ByteBuffer out, int channeln) throws DecompressionException{
		try {
			adpcmDecompress.decompress(in, out, channeln);
		} catch ( Exception e ) {
			throw new DecompressionException(in, "sector adpcm reconstruction exception", e);
		}
		
		out.flip();
	}
	
	/*private static class WritableByteBuffer implements WritableByteChannel{
		public ByteBuffer dst;

		@Override
		public void close() throws IOException {
			// nothing to close
		}

		@Override
		public boolean isOpen() {
			// always open
			return true;
		}

		@Override
		public int write(ByteBuffer src) throws IOException {
			int size = src.remaining();
			dst.put(src);
			return size;
		}
		
	}*/
}
