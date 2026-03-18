package com.datasten.cornelln.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    // Forward all Angular client-side routes to index.html
    // Regex [^.]* excludes paths with dots (static files like .js, .css handled directly)
    @GetMapping(value = {"/{path:[^.]*}", "/{path:[^.]*}/**"})
    public String spa() {
        return "forward:/index.html";
    }
}
