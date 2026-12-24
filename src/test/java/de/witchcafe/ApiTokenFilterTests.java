package de.witchcafe;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class ApiTokenFilterTests {

	@AfterEach
	void clear() {
		SecurityContextHolder.clearContext();
	}

	private boolean accepted(String configured, String header) throws Exception {
		SecurityContextHolder.clearContext();
		var request = new MockHttpServletRequest("GET", "/api/topofficers/load");
		if (header != null) {
			request.addHeader("Authorization", header);
		}
		new ApiTokenFilter(configured).doFilter(request, new MockHttpServletResponse(), (req, res) -> { });
		return SecurityContextHolder.getContext().getAuthentication() != null;
	}

	@Test
	void onlyTheConfiguredTokenIsAccepted() throws Exception {
		assertEquals(true, accepted("secret", "Bearer secret"));
		assertEquals(false, accepted("secret", "Bearer other"));
		assertEquals(false, accepted("secret", "secret"));
		assertEquals(false, accepted("secret", null));
	}

	@Test
	void withoutConfiguredTokenNothingIsAccepted() throws Exception {
		assertEquals(false, accepted("", "Bearer "));
		assertEquals(false, accepted(" ", "Bearer  "));
	}
}
