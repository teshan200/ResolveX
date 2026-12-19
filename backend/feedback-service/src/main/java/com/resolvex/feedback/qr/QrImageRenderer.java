package com.resolvex.feedback.qr;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

/** Draws the QR code for a web address, as a PNG or as an SVG. */
@Component
class QrImageRenderer {

	/** The quiet border around the code, in modules (the QR standard asks for four; three scans fine on screens). */
	private static final int MARGIN = 3;

	byte[] png(String text, int size) {
		BitMatrix matrix = encode(text);
		int scale = Math.max(1, size / matrix.getWidth());
		int pixels = matrix.getWidth() * scale;
		BufferedImage image = new BufferedImage(pixels, pixels, BufferedImage.TYPE_INT_RGB);
		int black = Color.BLACK.getRGB();
		int white = Color.WHITE.getRGB();
		for (int y = 0; y < pixels; y++) {
			for (int x = 0; x < pixels; x++) {
				image.setRGB(x, y, matrix.get(x / scale, y / scale) ? black : white);
			}
		}
		try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			javax.imageio.ImageIO.write(image, "png", out);
			return out.toByteArray();
		}
		catch (IOException ex) {
			throw new IllegalStateException("Could not draw the QR code", ex);
		}
	}

	/** Only numbers and fixed text are written, so the result holds nothing a caller could have injected. */
	String svg(String text) {
		BitMatrix matrix = encode(text);
		int size = matrix.getWidth();
		StringBuilder path = new StringBuilder();
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				if (matrix.get(x, y)) {
					path.append('M').append(x).append(' ').append(y).append("h1v1h-1z");
				}
			}
		}
		return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + size + " " + size
				+ "\" shape-rendering=\"crispEdges\"><rect width=\"" + size + "\" height=\"" + size
				+ "\" fill=\"#fff\"/><path d=\"" + path + "\" fill=\"#000\"/></svg>";
	}

	private BitMatrix encode(String text) {
		Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
		hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
		hints.put(EncodeHintType.MARGIN, MARGIN);
		hints.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
		try {
			return new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints);
		}
		catch (WriterException ex) {
			throw new IllegalStateException("Could not draw the QR code", ex);
		}
	}

}
