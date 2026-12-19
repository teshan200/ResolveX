package com.resolvex.feedback.qr;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.feedback.qr.QrResponses.PublicQr;

/** The customer side: opening a QR code. No sign-in (see SecurityConfig); the long random code is the permission. */
@RestController
@RequestMapping("/public/v1/qr")
class PublicQrController {

	private final QrService service;

	PublicQrController(QrService service) {
		this.service = service;
	}

	@GetMapping("/{code}")
	PublicQr open(@PathVariable String code) {
		return this.service.resolve(code);
	}

}
