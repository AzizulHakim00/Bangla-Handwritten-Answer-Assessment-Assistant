package com.assessment.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

public class InstitutionAccounts {
    static final List<String> ROLES = List.of("TEACHER", "MARKER", "MODERATOR");

    public record Member(String email, String tenant, String role, boolean active, String passwordHash) {}

    // The prefix is outside the namespace of configurable institutional tenants.
    static final String DEMO_TENANT = "_assessment_demo";
    private final List<Member> members;
    private final Map<String, String> demoPasswords;

    public InstitutionAccounts(Environment env) throws IOException {
        String configured = env.getProperty("ASSESSMENT_ACCOUNTS_JSON", "");
        List<Member> accounts;
        boolean publicDemo = env.acceptsProfiles(Profiles.of("public-demo"));
        if (publicDemo) {
            accounts = List.of();
        } else if (!configured.isBlank()) {
            accounts = List.copyOf(new ObjectMapper().readValue(configured, new TypeReference<List<Member>>() {}));
        } else {
            var encoder = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
            var local = new ArrayList<Member>();
            var passwords = new HashSet<String>();
            for (String role : ROLES) {
                String password = env.getProperty(role + "_PASSWORD");
                if (password == null || password.length() < 12 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
                    throw new IllegalStateException("Set " + role + "_PASSWORD to at least 12 characters");
                if (!passwords.add(password)) throw new IllegalStateException("Use distinct role passwords");
                local.add(new Member(defaultEmail(role, "school"), "school", role, true, encoder.encode(password)));
            }
            accounts = local;
        }
        var emails = new HashSet<String>();
        for (var member : accounts) {
            if (member.email() == null || !member.email().matches("[a-z0-9._%+\\-]+@[a-z0-9.\\-]+")
                || member.tenant() == null || !member.tenant().matches("[a-z0-9][a-z0-9-]{0,62}")
                || !ROLES.contains(member.role())
                || member.passwordHash() == null || !member.passwordHash().matches("\\$2[aby]\\$[0-9]{2}\\$[./A-Za-z0-9]{53}")
                || !emails.add(member.email())) {
                throw new IllegalStateException("Invalid or duplicate institutional account");
            }
        }
        var demo = new HashMap<String, String>();
        var combined = new ArrayList<>(accounts);
        if (publicDemo || (env.getProperty("ASSESSMENT_DEMO_WORKSPACE", Boolean.class, false)
            && configured.isBlank()
            && !env.getProperty("ASSESSMENT_PILOT", Boolean.class, false)
            && env.getProperty("ASSESSMENT_MFA_SECRETS_JSON", "").isBlank())) {
            var encoder = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
            for (String role : ROLES) {
                String password = UUID.randomUUID().toString();
                combined.add(new Member(defaultEmail(role, "demo"), DEMO_TENANT, role, true, encoder.encode(password)));
                demo.put(role, password);
            }
        }
        members = List.copyOf(combined);
        demoPasswords = Map.copyOf(demo);
    }

    public List<Member> members() { return members; }
    boolean hasDemoWorkspace() { return !demoPasswords.isEmpty(); }
    String demoPassword(String role) { return demoPasswords.get(role); }

    public static String defaultEmail(String role, String tenant) {
        return role.toLowerCase(Locale.ROOT) + "@" + tenant + ".local";
    }
}
