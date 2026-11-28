package tr.com.yavuzduran.common;

import java.util.ArrayList;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI document at {@code /api/v3/api-docs}; the frontend's TypeScript types are generated from it. */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

	@Bean
	OpenAPI estateOpenApi() {
		return new OpenAPI().info(new Info().title("Estate SaaS API").version("v1"));
	}

	/**
	 * Response records always serialize every component, so all their properties are required; components that
	 * may be null are marked with {@code @Schema(nullable = true)} on the record.
	 */
	@Bean
	OpenApiCustomizer requiredResponseProperties() {
		return openApi -> {
			if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
				return;
			}
			openApi.getComponents().getSchemas().forEach((name, schema) -> {
				if (name.endsWith("Response") && schema.getProperties() != null) {
					schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
				}
			});
		};
	}

}
