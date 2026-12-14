package com.mediconnect.spring;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

import org.springframework.context.annotation.Configuration;

/**
 * Adds the Authorize button to Swagger. Sign in, paste the token there, and Swagger sends it with every
 * request. It works for every module, so there is nothing to add in yours.
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "MediConnect", version = "1.0",
                description = "Sign in with /api/auth/sign-in, then paste the token under Authorize."),
        security = @SecurityRequirement(name = SwaggerConfig.TOKEN))
@SecurityScheme(name = SwaggerConfig.TOKEN, type = SecuritySchemeType.HTTP, scheme = "bearer")
class SwaggerConfig {

    static final String TOKEN = "token";
}
