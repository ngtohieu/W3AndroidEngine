package mpq;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.util.Arrays;

import mpq.compression.Compression;
import mpq.util.Cryption;

import com.etheller.warsmash.util.Log;

public class ArchivedFileExtractor {
	/** Protectors set sectors of up to 16 MB; a larger one needs the stored bytes that can unpack to it. */
	private static final int TRUSTED_SECTOR = 16 << 20;
	
	private Compression decompress = new Compression();
	
	/**
	 * @param blockSize the bytes of a whole sector; the buffer may be smaller when the file is smaller than one
	 */
	public ByteBuffer readBlock(ByteBuffer bufferold, SeekableByteChannel in, ArchivedFile file, int block, int blockSize) throws IOException, MPQException{
		// *** calculate the current block size
		int currentSize;
		if( file.fileSize < (long) (block + 1) * blockSize )
			currentSize = file.fileSize % blockSize;
		else
			currentSize = blockSize;
		
		// *** read block
		if( file.compression > 0 ){
			// use block offset table
			if( !file.ready ){
				file.loadOffsets(in);
			}
			if( block < 0 || block + 1 >= file.blockOffsets.length ) throw new MPQException("block sector outside the sector table");
			final long position = file.fileOffset + file.blockOffsets[block];
			// a decoy block of one unit names more bytes than the archive holds; a sector table was checked when loaded
			long storedBytes = (long) file.blockOffsets[block+1] - file.blockOffsets[block];
			if( file.isSingleUnit() ) storedBytes = Math.max(0, Math.min(storedBytes, in.size() - position));
			// Of a sector stored in no fewer bytes than it holds only its own are used, below. In a file of over 2 GB a table
			// can name sectors that far apart. Whole words, by which a sector is decrypted.
			final int stored = (int) Math.min(storedBytes, (long) currentSize + 3 & ~3L);
			if( stored > bufferold.capacity() ){
				// a buffer sized to a small file, and a sector stored in more bytes than it holds
				bufferold = ByteBuffer.allocate(stored);
			}
			bufferold.limit(stored);
			in.position(position);
		}else{
			if( currentSize > bufferold.capacity() ){
				// The buffer stops at the end of the archive. A sector cut short is filled with zeros like a small one;
				// one that is mostly missing has a damaged size, which must not reserve up to 2 GB.
				if( in.size() - file.fileOffset - (long) blockSize * block < currentSize / 2 ) throw new MPQException("block sector located outside channel");
				bufferold = ByteBuffer.allocate(currentSize);
			}
			// compute offset
			bufferold.limit(currentSize);
			in.position(file.fileOffset + (long) blockSize * block);
		}
		while( bufferold.hasRemaining() )
			if( in.read(bufferold) == -1 )
				break;
		// a file stored as it is has no sector table to check: a damaged size would go on as zeros up to 2 GB
		if( file.compression == 0 && bufferold.position() == 0 && currentSize > 0 )
			throw new MPQException("block sector located outside channel");
		bufferold.rewind();
		
		// *** decrypt if required
		if( file.key != 0 ){
			Cryption.decryptData(bufferold, bufferold, file.key + block);
		}
		
		// *** CRC check goes here
		if( file.blockChecksums != null ){
			// TODO add support for CRC
			Log.warn("block sector CRC validation currently not supported");
		}
				
		// *** decompress if required
		if( file.compression > 0 && bufferold.limit() >= currentSize ){
			// stored in as many bytes as it holds, or more: not compressed data, and only the bytes of the file are its own
			bufferold.limit(currentSize);
		}
		if( file.compression > 0 ){
			// only decompress if block is compressed
			if( bufferold.limit() < currentSize ){				
				// decompress block; a part of a sector takes a buffer of its own size, not a cached sector-sized one
				// shifts that give sectors too big to keep around are allocated at the size they are used
				if( bufferold.limit() == 0 || currentSize > TRUSTED_SECTOR && currentSize / Compression.HIGHEST_RATIO > bufferold.limit() )
					throw new MPQException("block sector of " + bufferold.limit() + " bytes cannot hold " + currentSize);
				final int size = currentSize == blockSize && file.blockShift >= 0 && file.blockShift <= 16 ? file.blockShift : -currentSize;
				if( file.compression >= 3 ){
					bufferold = decompress.blockDecompress3(bufferold, size);
				}else if( file.compression == 2 ){
					bufferold = decompress.blockDecompress2(bufferold, size);
				}else{
					bufferold = decompress.blockDecompress1(bufferold, size);
				}
				fill(bufferold, currentSize);
			}
		}
		return bufferold;
	}
	
	/**
	 * A file that names more bytes than its sectors unpack to is filled with zeros, as one stored as it is: a sector
	 * that ends early would be read again from its start, and one without a byte for ever.
	 */
	private static void fill(ByteBuffer sector, int size) throws MPQException{
		int length = sector.limit();
		if( length == 0 ) throw new MPQException("block sector unpacks to nothing");
		if( length < size ) Arrays.fill(sector.array(), length, size, (byte) 0);
		sector.limit(size);
	}
}
