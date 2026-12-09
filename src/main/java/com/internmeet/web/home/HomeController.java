package com.internmeet.web.home;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    static final String APP_NAME = "InternMeet";

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("appName", APP_NAME);
        return "index";
    }
}
