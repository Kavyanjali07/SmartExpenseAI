package com.kavyanjali.smartexpense.config;

import com.kavyanjali.smartexpense.model.Role;
import com.kavyanjali.smartexpense.model.User;
import com.kavyanjali.smartexpense.repository.UserRepository;
import com.kavyanjali.smartexpense.service.CustomUserDetailsService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SecurityPropertiesAndRoleTest {

    private final YamlPropertySourceLoader loader = new YamlPropertySourceLoader();

    @Test
    void applicationYml_resolvesJwtSecretFromEnvironment() throws IOException {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("JWT_SECRET", "env-provided-test-secret");
        addYaml(env, "application.yml");

        assertEquals("env-provided-test-secret", env.getProperty("jwt.secret"));
    }

    @Test
    void applicationMysqlYml_resolvesDbCredentialsFromEnvironment() throws IOException {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("DB_USERNAME", "env_user");
        env.setProperty("DB_PASSWORD", "env_pass");
        addYaml(env, "application-mysql.yml");

        assertEquals("env_user", env.getProperty("spring.datasource.username"));
        assertEquals("env_pass", env.getProperty("spring.datasource.password"));
        assertEquals("jdbc:mysql://localhost:3306/smart_expense_db", env.getProperty("spring.datasource.url"));
    }

    @Test
    void applicationMysqlYml_failsFastWhenDbPasswordUnset() throws IOException {
        MockEnvironment env = new MockEnvironment();
        addYaml(env, "application-mysql.yml");

        assertThrows(IllegalArgumentException.class, () -> env.getRequiredProperty("spring.datasource.password"));
        assertThrows(IllegalArgumentException.class, () -> env.getRequiredProperty("spring.datasource.username"));
    }

    @Test
    void applicationDevYml_providesDevFallbackAndSupportsOverride() throws IOException {
        MockEnvironment defaultDevEnv = new MockEnvironment();
        addYaml(defaultDevEnv, "application-dev.yml");
        assertNotNull(defaultDevEnv.getProperty("jwt.secret"));
        assertFalse(defaultDevEnv.getProperty("jwt.secret").isBlank());

        MockEnvironment overrideDevEnv = new MockEnvironment();
        overrideDevEnv.setProperty("JWT_SECRET", "custom-dev-secret");
        addYaml(overrideDevEnv, "application-dev.yml");
        assertEquals("custom-dev-secret", overrideDevEnv.getProperty("jwt.secret"));
    }

    @Test
    void customUserDetailsService_defaultsNullRoleToUserAndNeverAdmin() {
        UserRepository userRepository = mock(UserRepository.class);
        CustomUserDetailsService service = new CustomUserDetailsService(userRepository);

        User legacyUser = new User("legacy", "legacy@example.com", "hashed", "Legacy User");
        legacyUser.setRole(null);
        when(userRepository.findByUsername("legacy")).thenReturn(Optional.of(legacyUser));

        UserDetails legacyDetails = service.loadUserByUsername("legacy");
        assertTrue(legacyDetails.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_USER")));
        assertFalse(legacyDetails.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));

        User adminUser = new User("admin", "admin@example.com", "hashed", "Admin User");
        adminUser.setRole(Role.ADMIN);
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(adminUser));

        UserDetails adminDetails = service.loadUserByUsername("admin");
        assertTrue(adminDetails.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
    }

    private void addYaml(MockEnvironment env, String resourceName) throws IOException {
        List<PropertySource<?>> sources = loader.load(resourceName, new ClassPathResource(resourceName));
        for (PropertySource<?> source : sources) {
            env.getPropertySources().addLast(source);
        }
    }
}

