package com.resolvex.feedback.form;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.resolvex.feedback.form.FormResponses.PublicForm;

/** The customer side: anyone with the form link may read its live version. No sign-in (see SecurityConfig). */
@RestController
@RequestMapping("/public/v1/forms")
class PublicFormController {

	private final FormService service;

	PublicFormController(FormService service) {
		this.service = service;
	}

	@GetMapping("/{id}")
	PublicForm get(@PathVariable String id) {
		return this.service.publicForm(id);
	}

}
