package de.witchcafe;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Rules beside those of witch-auth (OAuthSecurityConfig: views, login, logout): /api/** needs a
 * bearer token (planetswitch.api.token), for the agents and scripts that cannot log in.
 */
@Configuration
public class PlanetsSecurityConfig {

	/** the graph library and the stylesheet, public files without any data; Vaadin's rules would refuse them */
	@Bean
	@Order(0)
	SecurityFilterChain staticFilesFilterChain(HttpSecurity http) throws Exception {
		http.securityMatcher("/neovis/**", "/responsive.css").authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
		return http.build();
	}

	@Bean
	@Order(1)
	SecurityFilterChain apiFilterChain(HttpSecurity http, @Value("${planetswitch.api.token:}") String token)
			throws Exception {
		http.securityMatcher("/api/**")
				.addFilterBefore(new ApiTokenFilter(token), UsernamePasswordAuthenticationFilter.class)
				.authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
				.exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.csrf(csrf -> csrf.disable());
		return http.build();
	}
}
