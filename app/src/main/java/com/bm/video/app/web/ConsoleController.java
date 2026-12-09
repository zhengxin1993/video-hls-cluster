package com.bm.video.app.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 根路径转发到单页控制台。 */
@Controller
public class ConsoleController {

    @GetMapping("/")
    public String index() {
        return "forward:/console.html";
    }
}
