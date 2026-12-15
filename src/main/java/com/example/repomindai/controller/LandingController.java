package com.example.repomindai.controller;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the public landing page at "/". The application itself is unchanged and is still served at /index.html.
 * The page file lives outside "static" so it is reachable only through this route.
 */
@Controller
public class LandingController {
    private static final MediaType HTML = MediaType.parseMediaType("text/html;charset=UTF-8");
    private static final Resource PAGE = new ClassPathResource("landing/index.html");

    @GetMapping("/")
    public ResponseEntity<Resource> landing() {
        return ResponseEntity.ok()
                .contentType(HTML)
                .cacheControl(CacheControl.noCache())
                .body(PAGE);
    }
}
