package com.resolvex.tenant.invitation;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.tenant.invitation.InvitationService.AcceptedInvitation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Public: the invited person is not signed in yet. The token in the link is the proof. */
@RestController
@RequestMapping("/api/v1/invitations")
class InvitationController {

	private final InvitationService invitations;

	InvitationController(InvitationService invitations) {
		this.invitations = invitations;
	}

	@PostMapping("/accept")
	AcceptedInvitation accept(@Valid @RequestBody AcceptRequest request) {
		return this.invitations.accept(request.token(), request.password());
	}

	record AcceptRequest(@NotBlank(message = "The invitation link is incomplete") String token,
			@NotBlank(message = "Enter a password") @Size(max = 128, message = "The password is too long") String password) {

		@Override
		public String toString() {
			return "AcceptRequest[token=<hidden>, password=<hidden>]";
		}

	}

}
