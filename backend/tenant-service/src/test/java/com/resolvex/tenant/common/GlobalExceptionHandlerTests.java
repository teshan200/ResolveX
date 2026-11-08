package com.resolvex.tenant.common;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

class GlobalExceptionHandlerTests {

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		this.mockMvc = MockMvcBuilders.standaloneSetup(new SampleController())
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
	}

	@Test
	void invalidFieldsReturn400WithFieldErrors() throws Exception {
		this.mockMvc.perform(post("/sample").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"\",\"email\":\"not-an-email\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message").value("Validation failed"))
				.andExpect(jsonPath("$.errors.name").exists())
				.andExpect(jsonPath("$.errors.email").exists());
	}

	@Test
	void validRequestPasses() throws Exception {
		this.mockMvc.perform(post("/sample").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Spice Garden\",\"email\":\"owner@example.com\"}"))
				.andExpect(status().isOk());
	}

	@Test
	void malformedJsonReturn400() throws Exception {
		this.mockMvc.perform(post("/sample").contentType(MediaType.APPLICATION_JSON).content("{not json"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Malformed request body"));
	}

	@Test
	void unexpectedErrorsReturn500WithoutLeakingTheCause() throws Exception {
		this.mockMvc.perform(get("/boom"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.status").value(500))
				.andExpect(jsonPath("$.message").value("Something went wrong"))
				.andExpect(content().string(not(containsString("database password"))));
	}

	@Test
	void springWebErrorsKeepTheirOwnStatus() throws Exception {
		this.mockMvc.perform(get("/sample"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.status").value(405));
	}

	record SampleRequest(@NotBlank @Size(max = 200) String name, @NotBlank @Email String email) {
	}

	@RestController
	static class SampleController {

		@PostMapping("/sample")
		String create(@Valid @RequestBody SampleRequest request) {
			return "ok";
		}

		@GetMapping("/boom")
		String boom() {
			throw new IllegalStateException("database password is hunter2");
		}

	}

}
