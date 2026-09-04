package com.audiosync.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves HTML pages.
 * Mirrors the Express routes:
 *   app.get("/")    → signup.html
 *   app.get("/app") → index.html  (the audio player)
 */
@Controller
public class PageController {

    @GetMapping("/")
    public String home() {
        return "forward:/signup.html";
    }

    @GetMapping("/app")
    public String app() {
        return "forward:/index.html";
    }
}
