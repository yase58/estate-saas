package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import tr.com.yavuzduran.support.IntegrationTest;

/**
 * Writes the OpenAPI document to {@code frontend/openapi.json} on every backend test run; the frontend generates
 * its API types from it ({@code npm run api:types}, part of {@code make frontend-check}).
 */
@IntegrationTest
class OpenApiExportTest {

	private static final Path TARGET = Path.of("..", "frontend", "openapi.json");

	@Autowired
	MockMvc mvc;

	@Test
	void exportOpenApiDocument() throws Exception {
		String json = mvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		assertThat(json).contains("/customers/{id}").contains("/auth/login");
		// the server URL depends on how the test was called; the frontend always uses relative /api URLs
		json = json.replaceAll("\"servers\"\\s*:\\s*\\[[^\\]]*\\],?\\s*", "");
		if (Files.isDirectory(TARGET.getParent())) {
			Files.writeString(TARGET, json.strip() + "\n", StandardCharsets.UTF_8);
		}
	}

}
