package com.societyos;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void openApiDocs_isGeneratedAndSavedToContracts() throws Exception {
        var result = mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn();

        String json = result.getResponse().getContentAsString();
        assertNotNull(json);
        assertTrue(json.contains("Society OS API"));
        assertTrue(json.contains("/api/v1/public/societies"));

        // Save authoritative contract into contracts/openapi/openapi.json
        Path contractsDir = Paths.get("../../contracts/openapi");
        if (Files.exists(contractsDir.getParent())) {
            Files.createDirectories(contractsDir);
            Files.writeString(contractsDir.resolve("openapi.json"), json);
        }
    }
}
