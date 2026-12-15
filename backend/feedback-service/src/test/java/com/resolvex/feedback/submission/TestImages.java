package com.resolvex.feedback.submission;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Real small pictures for the photo tests, with the camera data a phone would add put in by hand. */
final class TestImages {

	static final String GPS_SECRET = "GPS-LATITUDE-6.9271-LONGITUDE-79.8612";

	static final String COMMENT_SECRET = "comment-with-the-owner-name";

	private TestImages() {
	}

	private static BufferedImage picture(int width, int height) {
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		for (int x = 0; x < width; x++) {
			for (int y = 0; y < height; y++) {
				image.setRGB(x, y, (x * 7 + y * 13) * 4099);
			}
		}
		return image;
	}

	static byte[] jpeg(int width, int height) {
		return write(picture(width, height), "jpg", false);
	}

	/** A progressive JPEG has several scans, which is the harder case for finding where the picture ends. */
	static byte[] progressiveJpeg(int width, int height) {
		return write(picture(width, height), "jpg", true);
	}

	static byte[] png(int width, int height) {
		return write(picture(width, height), "png", false);
	}

	private static byte[] write(BufferedImage image, String format, boolean progressive) {
		try {
			ImageWriter writer = ImageIO.getImageWritersByFormatName(format).next();
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			try (MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
				writer.setOutput(stream);
				ImageWriteParam param = writer.getDefaultWriteParam();
				if (progressive) {
					param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
				}
				writer.write(null, new IIOImage(image, null, null), param);
			}
			writer.dispose();
			return out.toByteArray();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	/**
	 * The JPEG with what a phone adds: an EXIF block that holds the orientation and a location, and a text comment.
	 * Both are put right after the start marker.
	 */
	static byte[] jpegWithCameraData(byte[] jpeg, int orientation, boolean littleEndian) {
		byte[] secret = GPS_SECRET.getBytes(StandardCharsets.ISO_8859_1);
		ByteArrayOutputStream tiff = new ByteArrayOutputStream();
		if (littleEndian) {
			tiff.writeBytes(new byte[] { 'I', 'I', 0x2A, 0x00, 0x08, 0x00, 0x00, 0x00, 0x01, 0x00 });
			tiff.writeBytes(new byte[] { 0x12, 0x01, 0x03, 0x00, 0x01, 0x00, 0x00, 0x00, (byte) orientation, 0x00, 0x00, 0x00 });
		}
		else {
			tiff.writeBytes(new byte[] { 'M', 'M', 0x00, 0x2A, 0x00, 0x00, 0x00, 0x08, 0x00, 0x01 });
			tiff.writeBytes(new byte[] { 0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, (byte) orientation, 0x00, 0x00 });
		}
		tiff.writeBytes(new byte[] { 0x00, 0x00, 0x00, 0x00 }); // no second directory
		tiff.writeBytes(secret);

		ByteArrayOutputStream exif = new ByteArrayOutputStream();
		exif.writeBytes("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1));
		exif.writeBytes(tiff.toByteArray());

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(0xFF);
		out.write(0xD8);
		segment(out, 0xE1, exif.toByteArray());
		segment(out, 0xFE, COMMENT_SECRET.getBytes(StandardCharsets.ISO_8859_1));
		out.write(jpeg, 2, jpeg.length - 2);
		return out.toByteArray();
	}

	private static void segment(ByteArrayOutputStream out, int marker, byte[] data) {
		out.write(0xFF);
		out.write(marker);
		out.write((data.length + 2) >> 8);
		out.write((data.length + 2) & 0xFF);
		out.writeBytes(data);
	}

	/** A text chunk with a secret in it, put right after the header chunk, and some bytes after the end chunk. */
	static byte[] pngWithTextAndTrailingData(byte[] png) {
		int afterHeader = 8 + 12 + 13;
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(png, 0, afterHeader);
		out.writeBytes(pngChunk("tEXt", ("Comment\0" + COMMENT_SECRET).getBytes(StandardCharsets.ISO_8859_1)));
		out.write(png, afterHeader, png.length - afterHeader);
		out.writeBytes(GPS_SECRET.getBytes(StandardCharsets.ISO_8859_1));
		return out.toByteArray();
	}

	/** The same PNG, but claiming to be this many pixels wide and high (the chunk's checksum is made again). */
	static byte[] pngClaimingSize(byte[] png, long width, long height) {
		byte[] copy = png.clone();
		putInt(copy, 16, width);
		putInt(copy, 20, height);
		CRC32 crc = new CRC32();
		crc.update(copy, 12, 4 + 13);
		putInt(copy, 29, crc.getValue());
		return copy;
	}

	/** The same JPEG, but claiming to be this many pixels wide and high. */
	static byte[] jpegClaimingSize(byte[] jpeg, int width, int height) {
		byte[] copy = jpeg.clone();
		for (int i = 2; i < copy.length - 9; i++) {
			if ((copy[i] & 0xFF) == 0xFF && (copy[i + 1] & 0xFF) == 0xC0) {
				copy[i + 5] = (byte) (height >> 8);
				copy[i + 6] = (byte) height;
				copy[i + 7] = (byte) (width >> 8);
				copy[i + 8] = (byte) width;
				return copy;
			}
		}
		throw new IllegalStateException("no frame header");
	}

	static byte[] pngChunk(String type, byte[] data) {
		byte[] typeBytes = type.getBytes(StandardCharsets.ISO_8859_1);
		CRC32 crc = new CRC32();
		crc.update(typeBytes);
		crc.update(data);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] number = new byte[4];
		putInt(number, 0, data.length);
		out.writeBytes(number);
		out.writeBytes(typeBytes);
		out.writeBytes(data);
		putInt(number, 0, crc.getValue());
		out.writeBytes(number);
		return out.toByteArray();
	}

	private static void putInt(byte[] target, int at, long value) {
		target[at] = (byte) (value >> 24);
		target[at + 1] = (byte) (value >> 16);
		target[at + 2] = (byte) (value >> 8);
		target[at + 3] = (byte) value;
	}

	static boolean contains(byte[] data, String text) {
		return indexOf(data, text.getBytes(StandardCharsets.ISO_8859_1)) >= 0;
	}

	static int indexOf(byte[] data, byte[] wanted) {
		for (int i = 0; i + wanted.length <= data.length; i++) {
			int j = 0;
			while (j < wanted.length && data[i + j] == wanted[j]) {
				j++;
			}
			if (j == wanted.length) {
				return i;
			}
		}
		return -1;
	}

}
