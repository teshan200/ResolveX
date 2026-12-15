package com.resolvex.feedback.submission;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.zip.CRC32;

/**
 * Checks an uploaded photo and removes everything from it that is not the picture.
 *
 * <p>
 * What the browser says about the file (its name, its content type) is ignored. The kind of file is decided from its
 * own bytes, and only JPEG and PNG are accepted. The file is then taken apart segment by segment and put back together
 * without the parts that are not needed to show the picture: camera and location data (EXIF, including GPS), text
 * comments, embedded thumbnails and anything unknown, plus any bytes after the end of the picture. The picture itself is
 * never decoded or re-compressed, so its quality is untouched and a very large photo cannot use up the server's memory.
 *
 * <p>
 * One piece of the camera data is kept on purpose: a phone stores a portrait photo as a sideways picture plus an
 * "orientation" note. Without that note the photo would show up rotated, so a new, minimal EXIF block holding only the
 * orientation is written.
 */
final class PhotoSanitizer {

	static final int MAX_BYTES = 10 * 1024 * 1024;

	/** About 100 megapixels, far more than any phone camera, but a limit against absurd pictures. */
	static final long MAX_PIXELS = 100_000_000L;

	static final String TYPE_HINT = "Upload a JPG or PNG photo";

	/** A photo that was cleaned: the bytes to store and what they are. */
	record Clean(byte[] bytes, String contentType, String extension) {
	}

	/** The photo cannot be accepted. The message is written for the customer. */
	static final class Rejected extends RuntimeException {

		Rejected(String message) {
			super(message);
		}

	}

	private PhotoSanitizer() {
	}

	static Clean clean(byte[] input) {
		if (input == null || input.length == 0) {
			throw new Rejected("The photo is empty");
		}
		if (input.length > MAX_BYTES) {
			throw new Rejected("The photo is too large. Use a file up to 10 MB.");
		}
		if (isJpeg(input)) {
			return new Clean(cleanJpeg(input), "image/jpeg", "jpg");
		}
		if (isPng(input)) {
			return new Clean(cleanPng(input), "image/png", "png");
		}
		throw new Rejected(TYPE_HINT);
	}

	private static Rejected damaged() {
		return new Rejected("This photo looks damaged. Try another one.");
	}

	private static Rejected tooBig() {
		return new Rejected("This photo is too large. Try a smaller one.");
	}

	// ------------------------------------------------------------------------------------------------ JPEG

	private static boolean isJpeg(byte[] in) {
		return in.length >= 4 && (in[0] & 0xFF) == 0xFF && (in[1] & 0xFF) == 0xD8 && (in[2] & 0xFF) == 0xFF;
	}

	private static byte[] cleanJpeg(byte[] in) {
		ByteArrayOutputStream kept = new ByteArrayOutputStream();
		int orientation = 1;
		boolean sawFrame = false;
		int pos = 2;
		while (true) {
			if (pos + 1 >= in.length || (in[pos] & 0xFF) != 0xFF) {
				throw damaged();
			}
			int marker = in[pos + 1] & 0xFF;
			if (marker == 0xFF) {
				pos++; // fill byte
				continue;
			}
			if (marker == 0x00 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD9)) {
				throw damaged(); // no picture data has started yet, so these cannot be here
			}
			if (pos + 3 >= in.length) {
				throw damaged();
			}
			int length = u16(in, pos + 2, false);
			if (length < 2 || pos + 2 + length > in.length) {
				throw damaged();
			}
			int dataStart = pos + 4;
			int dataLength = length - 2;

			if (marker == 0xDA) {
				if (!sawFrame) {
					throw damaged();
				}
				return assembleJpeg(in, pos, length, kept.toByteArray(), orientation);
			}
			if (marker == 0xE1 && startsWith(in, dataStart, dataLength, "Exif\0\0")) {
				orientation = readOrientation(in, dataStart + 6, dataLength - 6);
			}
			else if (isFrameMarker(marker)) {
				if (dataLength < 6) {
					throw damaged();
				}
				long height = u16(in, dataStart + 1, false);
				long width = u16(in, dataStart + 3, false);
				if (width == 0 || height == 0) {
					throw damaged();
				}
				if (width * height > MAX_PIXELS) {
					throw tooBig();
				}
				sawFrame = true;
				kept.write(in, pos, 2 + length);
			}
			else if (keepsJpegSegment(marker, in, dataStart, dataLength)) {
				kept.write(in, pos, 2 + length);
			}
			pos += 2 + length;
		}
	}

	/** SOI, the orientation note (if any), the kept segments, then the picture data up to its end marker. */
	private static byte[] assembleJpeg(byte[] in, int sosStart, int sosLength, byte[] kept, int orientation) {
		int end = endOfScanData(in, sosStart + 2 + sosLength);
		ByteArrayOutputStream out = new ByteArrayOutputStream(kept.length + (end - sosStart) + 40);
		out.write(0xFF);
		out.write(0xD8);
		if (orientation >= 2 && orientation <= 8) {
			writeOrientationOnly(out, orientation);
		}
		out.writeBytes(kept);
		out.write(in, sosStart, end - sosStart);
		return out.toByteArray();
	}

	/**
	 * Walks the compressed picture data to its end marker (FF D9). Inside the data, FF 00 and the restart markers are
	 * part of the data; any other marker (a progressive file has several scans) is a segment with a length. Bytes after
	 * the end marker are dropped.
	 */
	private static int endOfScanData(byte[] in, int from) {
		int p = from;
		while (p < in.length) {
			if ((in[p] & 0xFF) != 0xFF) {
				p++;
				continue;
			}
			if (p + 1 >= in.length) {
				break;
			}
			int m = in[p + 1] & 0xFF;
			if (m == 0x00 || (m >= 0xD0 && m <= 0xD7)) {
				p += 2;
			}
			else if (m == 0xFF) {
				p++;
			}
			else if (m == 0xD9) {
				return p + 2;
			}
			else {
				if (p + 3 >= in.length) {
					break;
				}
				int length = u16(in, p + 2, false);
				if (length < 2 || p + 2 + length > in.length) {
					break;
				}
				p += 2 + length;
			}
		}
		throw damaged(); // the picture data never ends: the file is cut short
	}

	/** Start of frame markers (C0 to CF), except the three that are not frames. */
	private static boolean isFrameMarker(int marker) {
		return marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
	}

	/** Only what a decoder needs: the tables, the restart interval, the colour profile and the Adobe colour flag. */
	private static boolean keepsJpegSegment(int marker, byte[] in, int dataStart, int dataLength) {
		return switch (marker) {
			case 0xC4, 0xCC, 0xDB, 0xDC, 0xDD -> true;
			case 0xE2 -> startsWith(in, dataStart, dataLength, "ICC_PROFILE\0");
			case 0xEE -> startsWith(in, dataStart, dataLength, "Adobe");
			default -> false;
		};
	}

	/** An EXIF block that holds only the orientation (2 to 8), big-endian, 34 bytes after the marker. */
	private static void writeOrientationOnly(ByteArrayOutputStream out, int orientation) {
		byte[] block = { (byte) 0xFF, (byte) 0xE1, 0x00, 0x22, 'E', 'x', 'i', 'f', 0x00, 0x00, // APP1, length 34, "Exif"
				'M', 'M', 0x00, 0x2A, 0x00, 0x00, 0x00, 0x08, // TIFF header: big-endian, first directory at 8
				0x00, 0x01, // one entry
				0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, (byte) orientation, 0x00, 0x00, // Orientation = n
				0x00, 0x00, 0x00, 0x00 }; // no next directory
		out.writeBytes(block);
	}

	/** The orientation (1 to 8) from the first directory of an EXIF block, or 1 when there is none or it is odd. */
	private static int readOrientation(byte[] d, int start, int length) {
		try {
			if (length < 12) {
				return 1;
			}
			boolean little;
			if (d[start] == 'I' && d[start + 1] == 'I') {
				little = true;
			}
			else if (d[start] == 'M' && d[start + 1] == 'M') {
				little = false;
			}
			else {
				return 1;
			}
			if (u16(d, start + 2, little) != 42) {
				return 1;
			}
			long first = u32(d, start + 4, little);
			if (first < 8 || first + 2 > length) {
				return 1;
			}
			int entries = u16(d, start + (int) first, little);
			for (int i = 0; i < entries && i < 64; i++) {
				int entry = start + (int) first + 2 + i * 12;
				if (entry + 12 > start + length) {
					return 1;
				}
				if (u16(d, entry, little) == 0x0112) {
					boolean oneShort = u16(d, entry + 2, little) == 3 && u32(d, entry + 4, little) == 1;
					int value = oneShort ? u16(d, entry + 8, little) : 1;
					return (value >= 1 && value <= 8) ? value : 1;
				}
			}
		}
		catch (RuntimeException ex) {
			// An odd EXIF block only means the orientation is not used.
		}
		return 1;
	}

	// ------------------------------------------------------------------------------------------------- PNG

	private static final byte[] PNG_SIGNATURE = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A };

	/** The chunks needed to draw the picture. Text, time, EXIF, animation frames and unknown chunks are left out. */
	private static final Set<String> PNG_KEPT = Set.of("IHDR", "PLTE", "IDAT", "IEND", "tRNS", "gAMA", "cHRM", "sRGB",
			"iCCP", "sBIT", "bKGD");

	private static boolean isPng(byte[] in) {
		if (in.length < PNG_SIGNATURE.length) {
			return false;
		}
		for (int i = 0; i < PNG_SIGNATURE.length; i++) {
			if (in[i] != PNG_SIGNATURE[i]) {
				return false;
			}
		}
		return true;
	}

	private static byte[] cleanPng(byte[] in) {
		ByteArrayOutputStream out = new ByteArrayOutputStream(in.length);
		out.write(in, 0, PNG_SIGNATURE.length);
		boolean sawHeader = false;
		boolean sawData = false;
		boolean sawEnd = false;
		int pos = PNG_SIGNATURE.length;
		while (pos + 12 <= in.length) {
			long length = u32(in, pos, false);
			if (length > in.length - pos - 12L) {
				throw damaged();
			}
			int dataLength = (int) length;
			String type = new String(in, pos + 4, 4, StandardCharsets.ISO_8859_1);
			CRC32 crc = new CRC32();
			crc.update(in, pos + 4, 4 + dataLength);
			if (crc.getValue() != u32(in, pos + 8 + dataLength, false)) {
				throw damaged();
			}
			if (!sawHeader) {
				if (!"IHDR".equals(type) || dataLength != 13) {
					throw damaged();
				}
				long width = u32(in, pos + 8, false);
				long height = u32(in, pos + 12, false);
				if (width == 0 || height == 0) {
					throw damaged();
				}
				if (width * height > MAX_PIXELS) {
					throw tooBig();
				}
				sawHeader = true;
			}
			if (PNG_KEPT.contains(type)) {
				out.write(in, pos, 12 + dataLength);
			}
			sawData |= "IDAT".equals(type);
			pos += 12 + dataLength;
			if ("IEND".equals(type)) {
				sawEnd = true;
				break; // anything after the end chunk is dropped
			}
		}
		if (!sawHeader || !sawData || !sawEnd) {
			throw damaged();
		}
		return out.toByteArray();
	}

	// ----------------------------------------------------------------------------------------- byte helpers

	private static boolean startsWith(byte[] data, int start, int length, String text) {
		byte[] wanted = text.getBytes(StandardCharsets.ISO_8859_1);
		if (length < wanted.length) {
			return false;
		}
		for (int i = 0; i < wanted.length; i++) {
			if (data[start + i] != wanted[i]) {
				return false;
			}
		}
		return true;
	}

	private static int u16(byte[] d, int at, boolean little) {
		int a = d[at] & 0xFF;
		int b = d[at + 1] & 0xFF;
		return little ? (b << 8) | a : (a << 8) | b;
	}

	private static long u32(byte[] d, int at, boolean little) {
		long a = u16(d, at, little);
		long b = u16(d, at + 2, little);
		return little ? (b << 16) | a : (a << 16) | b;
	}

}
