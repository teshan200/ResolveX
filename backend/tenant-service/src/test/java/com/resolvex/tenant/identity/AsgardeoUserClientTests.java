package com.resolvex.tenant.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AsgardeoUserClientTests {

	private static final String BASE_URL = "https://asgardeo.test/t/org";

	private final UUID tenantId = UUID.randomUUID();

	private final AsgardeoTokenProvider tokens = mock(AsgardeoTokenProvider.class);

	private final RestClient.Builder builder = RestClient.builder();

	private final MockRestServiceServer server = MockRestServiceServer.bindTo(this.builder).build();

	private final AsgardeoUserClient client = new AsgardeoUserClient(
			new AsgardeoApiProperties(BASE_URL, "id", "secret", List.of("internal_user_mgt_create"), "DEFAULT"),
			this.builder, this.tokens);

	AsgardeoUserClientTests() {
		when(this.tokens.accessToken()).thenReturn("machine-token");
	}

	@Test
	void createsAUserWithTheScimPayloadAndReturnsTheirId() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer machine-token"))
			.andExpect(jsonPath("$.userName").value("DEFAULT/marcus@spicegarden.lk"))
			.andExpect(jsonPath("$.password").value("Str0ngPass"))
			.andExpect(jsonPath("$.name.givenName").value("Marcus"))
			.andExpect(jsonPath("$.name.familyName").value("Vance"))
			.andExpect(jsonPath("$.emails[0].value").value("marcus@spicegarden.lk"))
			.andExpect(jsonPath("$.emails[0].primary").value(true))
			.andExpect(jsonPath("$.phoneNumbers[0].value").value("+94771234567"))
			.andExpect(jsonPath("$['urn:scim:schemas:extension:custom:User'].tenant_id")
				.value(this.tenantId.toString()))
			.andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
				.body("{\"id\":\"asgardeo-user-1\"}"));

		String id = this.client.createUser(newUser());

		assertThat(id).isEqualTo("asgardeo-user-1");
		this.server.verify();
	}

	@Test
	void theUserNameCarriesTheUserStoreDomainBecauseAsgardeoRefusesAPlainOne() {
		// Found with a real call: a plain user name is answered with "User store is read only".
		this.server.expect(requestTo(BASE_URL + "/scim2/Users"))
			.andExpect(jsonPath("$.userName").value("DEFAULT/plain@example.com"))
			.andExpect(jsonPath("$.emails[0].value").value("plain@example.com"))
			.andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
				.body("{\"id\":\"asgardeo-user-3\"}"));

		this.client.createUser(
				new NewIdentityUser("plain@example.com", "Str0ngPass", "Plain", null, null, this.tenantId));

		this.server.verify();
	}

	@Test
	void aBlankUserStoreDomainLeavesTheUserNameAlone() {
		RestClient.Builder otherBuilder = RestClient.builder();
		MockRestServiceServer otherServer = MockRestServiceServer.bindTo(otherBuilder).build();
		AsgardeoUserClient withoutDomain = new AsgardeoUserClient(
				new AsgardeoApiProperties(BASE_URL, "id", "secret", List.of(), ""), otherBuilder, this.tokens);
		otherServer.expect(requestTo(BASE_URL + "/scim2/Users"))
			.andExpect(jsonPath("$.userName").value("plain@example.com"))
			.andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
				.body("{\"id\":\"asgardeo-user-4\"}"));

		withoutDomain.createUser(
				new NewIdentityUser("plain@example.com", "Str0ngPass", "Plain", null, null, this.tenantId));

		otherServer.verify();
	}

	@Test
	void leavesOutTheFamilyNameAndPhoneWhenThereAreNone() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users"))
			.andExpect(jsonPath("$.name.familyName").doesNotExist())
			.andExpect(jsonPath("$.phoneNumbers").doesNotExist())
			.andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
				.body("{\"id\":\"asgardeo-user-2\"}"));

		this.client.createUser(
				new NewIdentityUser("solo@example.com", "Str0ngPass", "Solo", null, null, this.tenantId));

		this.server.verify();
	}

	@Test
	void aDuplicateEmailIsReportedAsAlreadyExisting() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users")).andRespond(withStatus(HttpStatus.CONFLICT)
			.contentType(MediaType.APPLICATION_JSON).body("{\"detail\":\"User name is already taken\"}"));

		assertThatThrownBy(() -> this.client.createUser(newUser())).isInstanceOf(IdentityUserAlreadyExistsException.class);
	}

	@Test
	void aRefusalCarriesTheProvidersExplanation() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users")).andRespond(withStatus(HttpStatus.BAD_REQUEST)
			.contentType(MediaType.APPLICATION_JSON).body("{\"detail\":\"Password pattern policy violated\"}"));

		assertThatThrownBy(() -> this.client.createUser(newUser())).isInstanceOf(IdentityRejectedException.class)
			.extracting((ex) -> ((IdentityRejectedException) ex).detail())
			.isEqualTo("Password pattern policy violated");
	}

	@Test
	void aProviderErrorIsReportedAsUnavailable() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users")).andRespond(withServerError());

		assertThatThrownBy(() -> this.client.createUser(newUser()))
			.isInstanceOf(IdentityProviderUnavailableException.class);
	}

	@Test
	void missingPermissionsAreOurConfigurationProblemNotTheUsers() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users")).andRespond(withStatus(HttpStatus.FORBIDDEN));

		assertThatThrownBy(() -> this.client.createUser(newUser()))
			.isInstanceOf(IdentityProviderUnavailableException.class);
	}

	@Test
	void aResponseWithoutAnIdIsNotAccepted() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users"))
			.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> this.client.createUser(newUser()))
			.isInstanceOf(IdentityProviderUnavailableException.class);
	}

	@Test
	void deletesAUser() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users/asgardeo-user-1"))
			.andExpect(method(HttpMethod.DELETE))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer machine-token"))
			.andRespond(withNoContent());

		this.client.deleteUser("asgardeo-user-1");

		this.server.verify();
	}

	@Test
	void deletingAUserThatIsAlreadyGoneIsNotAnError() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users/gone")).andRespond(withResourceNotFound());

		assertThatCode(() -> this.client.deleteUser("gone")).doesNotThrowAnyException();
	}

	@Test
	void setsAPasswordWithAScimPatch() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users/asgardeo-user-1"))
			.andExpect(method(HttpMethod.PATCH))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer machine-token"))
			.andExpect(jsonPath("$.schemas[0]").value("urn:ietf:params:scim:api:messages:2.0:PatchOp"))
			.andExpect(jsonPath("$.Operations[0].op").value("replace"))
			.andExpect(jsonPath("$.Operations[0].value.password").value("NewStr0ngPass"))
			.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		this.client.setPassword("asgardeo-user-1", "NewStr0ngPass");

		this.server.verify();
	}

	@Test
	void aRefusedPasswordCarriesTheProvidersExplanation() {
		this.server.expect(requestTo(BASE_URL + "/scim2/Users/asgardeo-user-1"))
			.andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
				.body("{\"detail\":\"Password pattern policy violated\"}"));

		assertThatThrownBy(() -> this.client.setPassword("asgardeo-user-1", "weak"))
			.isInstanceOf(IdentityRejectedException.class);
	}

	private NewIdentityUser newUser() {
		return new NewIdentityUser("marcus@spicegarden.lk", "Str0ngPass", "Marcus", "Vance", "+94771234567",
				this.tenantId);
	}

}
