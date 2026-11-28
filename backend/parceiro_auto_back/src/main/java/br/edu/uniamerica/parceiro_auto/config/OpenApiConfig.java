package br.edu.uniamerica.parceiro_auto.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

// Documentacao da API no Swagger. O esquema "bearerAuth" cria o botao "Authorize":
// cole o token devolvido pelo login e o Swagger envia "Authorization: Bearer <token>" nas requisicoes.
@Configuration
@OpenAPIDefinition(info = @Info(
        title = "ParceiroAuto API",
        version = "v1",
        description = "API de empresas, contas bancárias, movimentações financeiras e usuários."
), security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
@SecurityScheme(name = OpenApiConfig.BEARER_AUTH, type = SecuritySchemeType.HTTP,
        scheme = "bearer", bearerFormat = "JWT")
public class OpenApiConfig {
    public static final String BEARER_AUTH = "bearerAuth";
}
