package com.barnakdimon.ticketbooking.security;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Adds an "Authorize" button to Swagger, where the token from the login can be pasted. */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

	private static final String SCHEME = "token";

	@Bean
	OpenAPI openApi() {
		return new OpenAPI()
			.components(new Components().addSecuritySchemes(SCHEME,
					new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
			.addSecurityItem(new SecurityRequirement().addList(SCHEME));
	}

}
