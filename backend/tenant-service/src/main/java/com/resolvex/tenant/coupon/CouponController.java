package com.resolvex.tenant.coupon;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Super admins only; see SecurityConfig. */
@RestController
@RequestMapping("/api/v1/platform/coupons")
class CouponController {

	private final CouponService coupons;

	CouponController(CouponService coupons) {
		this.coupons = coupons;
	}

	@GetMapping
	List<CouponView> list() {
		return this.coupons.list();
	}

	@GetMapping("/{id}")
	CouponView get(@PathVariable UUID id) {
		return this.coupons.get(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	CouponView create(@Valid @RequestBody CouponRequest request) {
		return this.coupons.create(request.details());
	}

	@PutMapping("/{id}")
	CouponView update(@PathVariable UUID id, @Valid @RequestBody CouponRequest request) {
		return this.coupons.update(id, request.details());
	}

	@PostMapping("/{id}/pause")
	CouponView pause(@PathVariable UUID id) {
		return this.coupons.setPaused(id, true);
	}

	@PostMapping("/{id}/resume")
	CouponView resume(@PathVariable UUID id) {
		return this.coupons.setPaused(id, false);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable UUID id) {
		this.coupons.delete(id);
	}

	record CouponRequest(
			@NotBlank @Pattern(regexp = "\\s*[A-Za-z0-9-]{3,30}\\s*",
					message = "Use 3 to 30 letters, numbers or hyphens") String code,
			@Size(max = 200) String description, @NotNull DiscountType discountType,
			@Min(1) @Max(1_000_000) int value, @NotNull CouponAudience audience, LocalDate expiresOn,
			@Min(1) Integer maxTenants) {

		CouponDetails details() {
			return new CouponDetails(this.code.strip().toUpperCase(Locale.ROOT),
					this.description == null ? "" : this.description.strip(), this.discountType, this.value,
					this.audience, this.expiresOn, this.maxTenants);
		}

	}

}
