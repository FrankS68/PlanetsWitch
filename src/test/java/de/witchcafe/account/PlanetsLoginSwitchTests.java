package de.witchcafe.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.domain.AppUser;
import de.witchcafe.auth.domain.UserManagementService;
import de.witchcafe.auth.oauth2.OAuthCredentialsFile;
import de.witchcafe.auth.oauth2.ReloadableClientRegistrationRepository;
import de.witchcafe.auth.planets.PlanetsLoginController;
import de.witchcafe.i18n.TextException;

class PlanetsLoginSwitchTests {

    private static final String DISCORD = "spring.security.oauth2.client.registration.discord.";
    private static final String DISCORD_PROVIDER = "spring.security.oauth2.client.provider.discord.";

    @TempDir
    Path dir;

    private final MockEnvironment environment = new MockEnvironment().withProperty("witch-auth.planets.enabled", "true")
            .withProperty("witch-auth.bluesky.enabled", "false");
    private final List<AppUser> users = new ArrayList<>();
    private final UserManagementService userManagement = mock(UserManagementService.class);
    private Path file;

    @BeforeEach
    void planetsAdmin() {
        file = dir.resolve("oauth.properties");
        when(userManagement.findAllUsers()).thenReturn(users);
        users.add(user("planets", AppRoles.ADMIN));
    }

    private static AppUser user(String provider, String role) {
        AppUser user = new AppUser(provider + ":1", "Morgana", null, null, provider);
        user.setRole(role);
        user.setLastLoginAt(Instant.now());
        return user;
    }

    private void configureDiscord() {
        environment.withProperty(DISCORD + "client-id", "id").withProperty(DISCORD + "client-secret", "x")
                .withProperty(DISCORD + "authorization-grant-type", "authorization_code")
                .withProperty(DISCORD + "redirect-uri", "{baseUrl}/login/oauth2/code/discord")
                .withProperty(DISCORD_PROVIDER + "authorization-uri", "https://discord.test/a")
                .withProperty(DISCORD_PROVIDER + "token-uri", "https://discord.test/t");
    }

    private PlanetsLoginSwitch create() {
        return new PlanetsLoginSwitch(
                new ReloadableClientRegistrationRepository(environment, new OAuthCredentialsFile(file)), userManagement);
    }

    private void assertStaysOn() {
        PlanetsLoginSwitch planetsLogin = create();
        assertThrows(TextException.class, planetsLogin::turnOff);
        assertTrue(planetsLogin.isOn());
    }

    @Test
    void turnsOffAndOnAndKeepsOtherSettings() throws Exception {
        configureDiscord();
        users.add(user("discord", AppRoles.ADMIN));
        Files.writeString(file, "other=1\n");
        PlanetsLoginSwitch planetsLogin = create();
        assertTrue(planetsLogin.isOn());

        planetsLogin.turnOff();
        assertFalse(planetsLogin.isOn());
        assertFalse(create().isOn(), "after a restart");

        planetsLogin.turnOn();
        assertTrue(planetsLogin.isOn());
        assertTrue(Files.readString(file).contains("other=1"));
    }

    @Test
    void staysOnWithoutAnAdminOfAnotherProvider() {
        configureDiscord();
        assertStaysOn();
        users.add(user("discord", AppRoles.USER));
        assertStaysOn();
    }

    @Test
    void staysOnWhenTheOtherAdminCannotLogIn() {
        AppUser admin = user("discord", AppRoles.ADMIN);
        users.add(admin);
        assertStaysOn(); // Discord is not configured

        configureDiscord();
        admin.setBlocked(true);
        assertStaysOn();
        admin.setBlocked(false);
        admin.setPending(true);
        assertStaysOn();
        admin.setPending(false);
        admin.setLastLoginAt(null);
        assertStaysOn();
        admin.setLastLoginAt(Instant.now());
        assertEquals(List.of(admin), create().otherAdmins());
    }

    @Test
    void guardClosesOnlyThePlanetsForm() throws Exception {
        configureDiscord();
        users.add(user("discord", AppRoles.ADMIN));
        PlanetsLoginSwitch planetsLogin = create();
        PlanetsLoginGuard guard = new PlanetsLoginGuard(planetsLogin);
        PlanetsLoginController controller = mock(PlanetsLoginController.class);
        HandlerMethod form = new HandlerMethod(controller, PlanetsLoginController.class.getMethod("form",
                jakarta.servlet.http.HttpServletRequest.class, jakarta.servlet.http.HttpServletResponse.class));
        HandlerMethod other = new HandlerMethod(this, "toString");

        assertTrue(guard.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), form));
        planetsLogin.turnOff();
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(guard.preHandle(new MockHttpServletRequest(), response, form));
        assertEquals("/login", response.getRedirectedUrl());
        assertTrue(guard.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), other));
    }
}
