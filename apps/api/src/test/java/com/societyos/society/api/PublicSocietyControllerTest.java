package com.societyos.society.api;

import com.societyos.shared.api.PageResponse;
import com.societyos.society.api.response.PublicSocietyResponse;
import com.societyos.society.application.SocietyService;
import com.societyos.shared.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PublicSocietyController.class)
@Import(SecurityConfig.class)
class PublicSocietyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SocietyService societyService;

    @Test
    void searchSocieties_returnsOkWithResults() throws Exception {
        var society = new PublicSocietyResponse("id-1", "Greenwood Heights", "Pune", "Maharashtra",
            "Residential Community", 180, null, true);
        var page = new PageResponse<>(List.of(society), 0, 20, 1L, 1, false, false);
        when(societyService.searchPublicSocieties(any(), anyInt(), anyInt())).thenReturn(page);

        mockMvc.perform(get("/api/v1/public/societies?query=green&page=0&size=20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.items[0].name").value("Greenwood Heights"))
            .andExpect(jsonPath("$.data.items[0].isVerified").value(true));
    }

    @Test
    void searchSocieties_withInvalidPageSize_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/public/societies?size=200"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void searchSocieties_withNegativePage_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/public/societies?page=-1"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void searchSocieties_withQueryTooLong_returnsBadRequest() throws Exception {
        String longQuery = "a".repeat(101);
        mockMvc.perform(get("/api/v1/public/societies?query=" + longQuery))
            .andExpect(status().isBadRequest());
    }
}
