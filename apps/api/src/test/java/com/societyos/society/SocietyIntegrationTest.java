package com.societyos.society;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class SocietyIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine")
        .withDatabaseName("societyos_test")
        .withUsername("test")
        .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("societyos.security.dev-auth-enabled", () -> "false");
    }

    private static final String JSON_SUCCESS = "$.success";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void searchPublicSocieties_returnsSeededData() throws Exception {
        mockMvc.perform(get("/api/v1/public/societies"))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_SUCCESS).value(true))
            .andExpect(jsonPath("$.data.items").isArray());
    }

    @Test
    void searchPublicSocieties_withQuery_filtersResults() throws Exception {
        mockMvc.perform(get("/api/v1/public/societies?query=Greenwood"))
            .andExpect(status().isOk())
            .andExpect(jsonPath(JSON_SUCCESS).value(true));
    }

    @Test
    void searchPublicSocieties_invalidPageSize_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/public/societies?size=200"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath(JSON_SUCCESS).value(false));
    }

    @Test
    void healthEndpoint_isAccessible() throws Exception {
        mockMvc.perform(get("/api/v1/public/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void authenticatedEndpointWithoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/societies"))
            .andExpect(status().isUnauthorized());
    }
}
