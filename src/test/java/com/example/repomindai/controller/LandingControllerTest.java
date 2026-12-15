package com.example.repomindai.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LandingControllerTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new LandingController()).build();

    @Test
    void theRootPathServesTheLandingPageAndLinksToTheExistingSignInAndRegistration() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("Navigate complexity with clarity.")))
                .andExpect(content().string(containsString("/index.html#/login")))
                .andExpect(content().string(containsString("/index.html#/register")));
    }
}
