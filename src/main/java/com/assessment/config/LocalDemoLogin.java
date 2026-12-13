package com.assessment.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import static org.springframework.http.HttpMethod.POST;

public final class LocalDemoLogin {
    private static final String REVIEW_SCRIPT = LocalDemoLogin.class.getName() + ".reviewScript";
    private static final List<String> PROXY_HEADERS = List.of(
        "Forwarded", "X-Forwarded-For", "X-Forwarded-Host", "X-Forwarded-Proto", "X-Assessment-Proxy");
    private final Environment env;
    private final InstitutionAccounts accounts;
    private final boolean localEnabled;
    private final boolean secureCookies;
    private final boolean nativeForwarding;

    LocalDemoLogin(Environment env, PilotMfa mfa, InstitutionAccounts accounts) {
        this.env = env;
        this.accounts = accounts;
        secureCookies = env.getProperty("ASSESSMENT_SECURE_COOKIES", Boolean.class, false);
        String forwarding = env.getProperty("ASSESSMENT_FORWARD_HEADERS", "none");
        nativeForwarding = "native".equalsIgnoreCase(forwarding);
        localEnabled = env.getProperty("ASSESSMENT_LOCAL_DEMO", Boolean.class, false)
            && !accounts.hasDemoWorkspace()
            && env.getProperty("ASSESSMENT_ACCOUNTS_JSON", "").isBlank()
            && !env.getProperty("ASSESSMENT_PILOT", Boolean.class, false)
            && !secureCookies
            && "none".equalsIgnoreCase(forwarding)
            && !mfa.hasConfiguredAccounts();
    }

    public boolean available(HttpServletRequest request) {
        var session = request.getSession(false);
        return eligible(request) && (session == null || !Boolean.FALSE.equals(session.getAttribute("demoLogin")));
    }

    public boolean eligible(HttpServletRequest request) {
        return !env.getProperty("ASSESSMENT_DISABLE_DEMO", Boolean.class, false)
            && (isolatedWorkspace(request) || (localEnabled && loopback(request)));
    }

    public boolean isolatedWorkspace(HttpServletRequest request) {
        if (!accounts.hasDemoWorkspace()) return false;
        // Tomcat's native forwarding reports HTTPS to both the application and the session cookie issuer.
        return request.isSecure() ? secureCookies || nativeForwarding : !secureCookies && loopback(request);
    }

    private static boolean loopback(HttpServletRequest request) {
        String host = request.getServerName();
        return !request.isSecure()
            && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host))
            && PROXY_HEADERS.stream().noneMatch(header -> request.getHeader(header) != null);
    }

    OncePerRequestFilter roleLoginFilter() {
        var login = PathPatternRequestMatcher.withDefaults().matcher(POST, "/login");
        return new OncePerRequestFilter() {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                return !login.matches(request) || request.getParameter("demoRole") == null;
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws IOException, ServletException {
                if (!available(request)) {
                    response.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }
                String role = request.getParameter("demoRole");
                if (!InstitutionAccounts.ROLES.contains(role)) {
                    response.sendError(HttpServletResponse.SC_BAD_REQUEST);
                    return;
                }
                String reviewScript = request.getParameter("reviewScript");
                if ("MARKER".equals(role) && reviewScript != null && reviewScript.matches("SCR-[A-Za-z0-9_-]{1,80}")) {
                    request.setAttribute(REVIEW_SCRIPT, reviewScript);
                }
                // Keep the role password on the server and use the standard sign-in filter and session handling.
                boolean isolated = isolatedWorkspace(request);
                String username = InstitutionAccounts.defaultEmail(role, isolated ? "demo" : "school");
                String password = isolated ? accounts.demoPassword(role) : env.getRequiredProperty(role + "_PASSWORD");
                chain.doFilter(new HttpServletRequestWrapper(request) {
                    @Override
                    public String getParameter(String name) {
                        return switch (name) {
                            case "username" -> username;
                            case "password" -> password;
                            default -> super.getParameter(name);
                        };
                    }
                }, response);
            }
        };
    }

    AuthenticationSuccessHandler successHandler() {
        var handler = new SavedRequestAwareAuthenticationSuccessHandler() {
            @Override
            protected String determineTargetUrl(HttpServletRequest request, HttpServletResponse response,
                Authentication authentication) {
                if (request.getAttribute(REVIEW_SCRIPT) instanceof String script) return "/review?script=" + script;
                return super.determineTargetUrl(request, response, authentication);
            }
        };
        handler.setDefaultTargetUrl("/dashboard");
        handler.setAlwaysUseDefaultTargetUrl(true);
        return handler;
    }
}
