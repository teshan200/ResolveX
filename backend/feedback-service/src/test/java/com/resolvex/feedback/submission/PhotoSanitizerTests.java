package com.resolvex.feedback.submission;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.resolvex.feedback.submission.PhotoSanitizer.Clean;
import com.resolvex.feedback.submission.PhotoSanitizer.Rejected;

class PhotoSanitizerTests {

	private static BufferedImage decode(byte[] bytes) throws IOException {
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
		assertNotNull(image, "the cleaned file must still be a picture");
		return image;
	}

	private static String rejection(byte[] bytes) {
		return assertThrows(Rejected.class, () -> PhotoSanitizer.clean(bytes)).getMessage();
	}

	// ---- good photos ----

	@Test
	void aPlainJpegPassesAndStillDecodes() throws Exception {
		Clean clean = PhotoSanitizer.clean(TestImages.jpeg(64, 48));

		assertEquals("image/jpeg", clean.contentType());
		assertEquals("jpg", clean.extension());
		BufferedImage image = decode(clean.bytes());
		assertEquals(64, image.getWidth());
		assertEquals(48, image.getHeight());
	}

	@Test
	void aProgressiveJpegWithSeveralScansPasses() throws Exception {
		byte[] progressive = TestImages.progressiveJpeg(120, 90);
		Clean clean = PhotoSanitizer.clean(progressive);

		BufferedImage image = decode(clean.bytes());
		assertEquals(120, image.getWidth());
		assertEquals(90, image.getHeight());
	}

	@Test
	void aPlainPngPassesAndStillDecodes() throws Exception {
		Clean clean = PhotoSanitizer.clean(TestImages.png(50, 40));

		assertEquals("image/png", clean.contentType());
		assertEquals("png", clean.extension());
		BufferedImage image = decode(clean.bytes());
		assertEquals(50, image.getWidth());
		assertEquals(40, image.getHeight());
	}

	@Test
	void thePictureItselfIsNotChanged() throws Exception {
		byte[] png = TestImages.png(30, 30);
		BufferedImage before = decode(png);
		BufferedImage after = decode(PhotoSanitizer.clean(png).bytes());
		for (int x = 0; x < 30; x++) {
			for (int y = 0; y < 30; y++) {
				assertEquals(before.getRGB(x, y), after.getRGB(x, y));
			}
		}
	}

	// ---- removing what is not the picture ----

	@Test
	void locationAndCommentsAreRemovedFromAJpeg() throws Exception {
		byte[] original = TestImages.jpegWithCameraData(TestImages.jpeg(64, 48), 1, true);
		assertTrue(TestImages.contains(original, TestImages.GPS_SECRET));
		assertTrue(TestImages.contains(original, TestImages.COMMENT_SECRET));

		Clean clean = PhotoSanitizer.clean(original);

		assertFalse(TestImages.contains(clean.bytes(), TestImages.GPS_SECRET));
		assertFalse(TestImages.contains(clean.bytes(), TestImages.COMMENT_SECRET));
		assertFalse(TestImages.contains(clean.bytes(), "Exif"), "no camera block is needed when the photo is upright");
		assertEquals(64, decode(clean.bytes()).getWidth());
	}

	@Test
	void theOrientationOfAPhoneJpegIsKeptAndNothingElseFromTheCamera() throws Exception {
		for (boolean little : new boolean[] { true, false }) {
			byte[] original = TestImages.jpegWithCameraData(TestImages.jpeg(64, 48), 6, little);
			byte[] clean = PhotoSanitizer.clean(original).bytes();

			// SOI, then a 34-byte EXIF block with the orientation at a known place, and no location or comment.
			assertEquals((byte) 0xFF, clean[2]);
			assertEquals((byte) 0xE1, clean[3]);
			assertEquals(0x22, clean[5]);
			assertEquals("Exif", new String(clean, 6, 4, StandardCharsets.ISO_8859_1));
			assertEquals(6, clean[31], "orientation, read from a " + (little ? "little" : "big") + "-endian block");
			assertFalse(TestImages.contains(clean, TestImages.GPS_SECRET));
			assertFalse(TestImages.contains(clean, TestImages.COMMENT_SECRET));
			assertEquals(64, decode(clean).getWidth());
		}
	}

	@Test
	void textChunksAndBytesAfterTheEndAreRemovedFromAPng() throws Exception {
		byte[] original = TestImages.pngWithTextAndTrailingData(TestImages.png(40, 30));
		assertTrue(TestImages.contains(original, TestImages.COMMENT_SECRET));
		assertTrue(TestImages.contains(original, TestImages.GPS_SECRET));

		Clean clean = PhotoSanitizer.clean(original);

		assertFalse(TestImages.contains(clean.bytes(), TestImages.COMMENT_SECRET));
		assertFalse(TestImages.contains(clean.bytes(), "tEXt"));
		assertFalse(TestImages.contains(clean.bytes(), TestImages.GPS_SECRET));
		assertEquals(40, decode(clean.bytes()).getWidth());
	}

	@Test
	void bytesAfterTheEndOfAJpegAreRemoved() throws Exception {
		byte[] jpeg = TestImages.jpeg(32, 32);
		byte[] withTrailer = Arrays.copyOf(jpeg, jpeg.length + TestImages.GPS_SECRET.length());
		byte[] secret = TestImages.GPS_SECRET.getBytes(StandardCharsets.ISO_8859_1);
		System.arraycopy(secret, 0, withTrailer, jpeg.length, secret.length);

		Clean clean = PhotoSanitizer.clean(withTrailer);

		assertFalse(TestImages.contains(clean.bytes(), TestImages.GPS_SECRET));
		assertEquals(32, decode(clean.bytes()).getWidth());
	}

	// ---- what is refused ----

	@Test
	void emptyAndOversizedFilesAreRefused() {
		assertEquals("The photo is empty", rejection(new byte[0]));
		assertEquals("The photo is too large. Use a file up to 10 MB.", rejection(new byte[PhotoSanitizer.MAX_BYTES + 1]));
	}

	@Test
	void onlyJpegAndPngAreAccepted() {
		String hint = PhotoSanitizer.TYPE_HINT;
		assertEquals(hint, rejection("GIF89a....".getBytes(StandardCharsets.ISO_8859_1)));
		assertEquals(hint, rejection("%PDF-1.7 fake".getBytes(StandardCharsets.ISO_8859_1)));
		assertEquals(hint, rejection("<?php echo 'hi'; ?>".getBytes(StandardCharsets.ISO_8859_1)));
		assertEquals(hint, rejection("RIFF....WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1)));
		assertEquals(hint, rejection(new byte[] { 1, 2, 3, 4, 5, 6, 7, 8, 9 }));
	}

	@Test
	void aTruncatedPictureIsRefused() {
		byte[] jpeg = TestImages.jpeg(64, 48);
		byte[] png = TestImages.png(64, 48);
		assertTrue(rejection(Arrays.copyOf(jpeg, jpeg.length / 2)).contains("damaged"));
		assertTrue(rejection(Arrays.copyOf(png, png.length / 2)).contains("damaged"));
		assertTrue(rejection(Arrays.copyOf(png, png.length - 12)).contains("damaged"), "a PNG without its end chunk");
	}

	@Test
	void aPngWithACorruptedChunkIsRefused() {
		byte[] png = TestImages.png(64, 48);
		png[png.length / 2] ^= 0x55;
		assertTrue(rejection(png).contains("damaged"));
	}

	@Test
	void aFileThatOnlyStartsLikeAPictureIsRefused() {
		byte[] fake = new byte[200];
		fake[0] = (byte) 0xFF;
		fake[1] = (byte) 0xD8;
		fake[2] = (byte) 0xFF;
		fake[3] = (byte) 0xE0;
		assertTrue(rejection(fake).contains("damaged"));

		byte[] pngStart = new byte[100];
		System.arraycopy(TestImages.png(8, 8), 0, pngStart, 0, 8);
		assertTrue(rejection(pngStart).contains("damaged"));
	}

	@Test
	void aPictureClaimingAbsurdSizesIsRefused() {
		assertEquals("This photo is too large. Try a smaller one.",
				rejection(TestImages.jpegClaimingSize(TestImages.jpeg(16, 16), 60000, 60000)));
		assertEquals("This photo is too large. Try a smaller one.",
				rejection(TestImages.pngClaimingSize(TestImages.png(16, 16), 100000, 100000)));
		assertTrue(rejection(TestImages.pngClaimingSize(TestImages.png(16, 16), 0, 10)).contains("damaged"));
	}

	@Test
	void theResultNeverHasMoreBytesThanTheOriginalPlusTheOrientationBlock() {
		byte[] original = TestImages.jpegWithCameraData(TestImages.jpeg(64, 48), 8, true);
		assertTrue(PhotoSanitizer.clean(original).bytes().length <= original.length + 40);
		assertArrayEquals(new byte[] { (byte) 0xFF, (byte) 0xD8 }, Arrays.copyOf(PhotoSanitizer.clean(original).bytes(), 2));
	}

}
