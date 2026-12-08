package com.assessment.controller;

import com.assessment.config.PilotMfa;
import com.assessment.config.LocalDemoLogin;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {
    private final PilotMfa mfa;
    private final LocalDemoLogin localDemoLogin;
    private final boolean publicDemo;

    public PageController(PilotMfa mfa, LocalDemoLogin localDemoLogin, Environment env) {
        this.mfa = mfa;
        this.localDemoLogin = localDemoLogin;
        this.publicDemo = env.acceptsProfiles(Profiles.of("public-demo"));
    }

    @ModelAttribute("publicDemo")
    public boolean publicDemo() { return publicDemo; }

    @GetMapping("/dataset")
    public String dataset() { return "dataset"; }

    @GetMapping({"/login", "/review"})
    public String loginOrReview(Model model, HttpServletRequest request) {
        model.addAttribute("authenticatorEnabled", mfa.hasConfiguredAccounts());
        model.addAttribute("localDemoEnabled", localDemoLogin.available(request));
        model.addAttribute("isolatedDemoWorkspace", localDemoLogin.isolatedWorkspace(request));
        return "app";
    }

    @GetMapping({"/", "/dashboard", "/practice-packs", "/exams", "/rubrics", "/scripts", "/upload", "/moderation", "/reports", "/audit", "/profile", "/verify"})
    public String page() { return "app"; }
}
