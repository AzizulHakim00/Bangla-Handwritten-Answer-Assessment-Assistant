package com.assessment.controller;

import com.assessment.config.PilotMfa;
import com.assessment.config.LocalDemoLogin;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {
    private final PilotMfa mfa;
    private final LocalDemoLogin localDemoLogin;

    public PageController(PilotMfa mfa, LocalDemoLogin localDemoLogin) {
        this.mfa = mfa;
        this.localDemoLogin = localDemoLogin;
    }

    @org.springframework.web.bind.annotation.PostMapping("/login/demo-preference")
    public org.springframework.http.ResponseEntity<Void> preference(HttpServletRequest request,
        @org.springframework.web.bind.annotation.RequestParam boolean enabled) {
        if (!localDemoLogin.eligible(request)) return org.springframework.http.ResponseEntity.notFound().build();
        request.getSession().setAttribute("demoLogin", enabled);
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    @GetMapping({"/login", "/review"})
    public String loginOrReview(Model model, HttpServletRequest request) {
        model.addAttribute("authenticatorEnabled", mfa.hasConfiguredAccounts());
        model.addAttribute("demoEligible", localDemoLogin.eligible(request));
        model.addAttribute("localDemoEnabled", localDemoLogin.available(request));
        model.addAttribute("isolatedDemoWorkspace", localDemoLogin.isolatedWorkspace(request));
        return "app";
    }

    @GetMapping({"/", "/dashboard", "/exams", "/rubrics", "/scripts", "/upload", "/moderation", "/reports", "/audit", "/profile", "/verify"})
    public String page() { return "app"; }
}
