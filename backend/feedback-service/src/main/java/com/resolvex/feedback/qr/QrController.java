package com.resolvex.feedback.qr;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.feedback.identity.Caller;
import com.resolvex.feedback.qr.QrResponses.Filters;
import com.resolvex.feedback.qr.QrResponses.FormOptions;
import com.resolvex.feedback.qr.QrResponses.QrDetail;
import com.resolvex.feedback.qr.QrResponses.QrList;
import com.resolvex.feedback.qr.QrService.Image;
import com.resolvex.feedback.qr.QrService.Viewer;

/**
 * QR codes. Tenant administrators and branch managers reach this (see SecurityConfig); only a branch manager may
 * generate one, and a branch manager only sees the codes of their own branch.
 */
@RestController
@RequestMapping("/api/v1/qr-codes")
class QrController {

	private final QrService service;

	QrController(QrService service) {
		this.service = service;
	}

	@GetMapping
	QrList list(Authentication authentication, @RequestParam(required = false) String search,
			@RequestParam(required = false) String branchId, @RequestParam(required = false) String formId,
			@RequestParam(defaultValue = "All") String status, @RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "8") int pageSize) {
		return this.service.list(viewer(authentication), search, branchId, formId, status, page, pageSize);
	}

	@GetMapping("/filters")
	Filters filters(Authentication authentication) {
		return this.service.filters(viewer(authentication));
	}

	/** The published forms a code can be generated for. */
	@GetMapping("/form-options")
	FormOptions formOptions(Authentication authentication) {
		return this.service.formOptions(viewer(authentication).tenantId());
	}

	@GetMapping("/{id}")
	QrDetail get(Authentication authentication, @PathVariable String id) {
		return this.service.get(viewer(authentication), id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	QrDetail create(Authentication authentication, @RequestBody(required = false) QrRequests.Create request) {
		return this.service.create(viewer(authentication), request);
	}

	/** Enable or disable: {@code {"enabled": false}}. */
	@PutMapping("/{id}/status")
	QrDetail changeStatus(Authentication authentication, @PathVariable String id,
			@RequestBody(required = false) QrRequests.ChangeStatus request) {
		return this.service.changeStatus(viewer(authentication), id, request);
	}

	/** The picture to print or save: {@code ?format=png} (default) or {@code svg}. */
	@GetMapping("/{id}/image")
	ResponseEntity<byte[]> image(Authentication authentication, @PathVariable String id,
			@RequestParam(defaultValue = "png") String format, @RequestParam(defaultValue = "768") int size) {
		Image image = this.service.image(viewer(authentication), id, format, size);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(image.contentType()))
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(image.filename()).build().toString())
			.cacheControl(CacheControl.noStore())
			.body(image.bytes());
	}

	private static Viewer viewer(Authentication authentication) {
		Caller caller = (Caller) authentication.getPrincipal();
		String token = ((Jwt) authentication.getCredentials()).getTokenValue();
		return new Viewer(caller.tenantId(), caller.role(), caller.subject(),
				(caller.name() == null || caller.name().isBlank()) ? caller.email() : caller.name(), token);
	}

}
