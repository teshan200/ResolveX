package com.resolvex.feedback.captcha;

/** Checks the "I am not a robot" answer the customer's browser got from the CAPTCHA widget. */
public interface CaptchaVerifier {

	/**
	 * @param token the one-time answer from the widget; may be null or blank when the browser sent none
	 * @param clientAddress the customer's address, which the CAPTCHA provider may use to judge the token
	 * @return true when the provider confirms the token is genuine and not used before
	 * @throws com.resolvex.feedback.common.ApiException with 503 when the provider cannot be reached (the customer
	 * can try again; a submission is never accepted unchecked while a CAPTCHA is set up)
	 */
	boolean verify(String token, String clientAddress);

}
