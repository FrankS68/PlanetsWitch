package de.witchcafe.account;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.domain.AppUser;
import de.witchcafe.auth.domain.UserManagementService;
import de.witchcafe.auth.oauth2.LoginProviders;
import de.witchcafe.auth.oauth2.LoginProviders.LoginOption;
import de.witchcafe.auth.oauth2.ReloadableClientRegistrationRepository;
import de.witchcafe.i18n.TextException;

/**
 * Turns the login with planets.nu name and password on and off while the app runs. The setting is kept in
 * the credentials file of witch-auth, whose login page reads it on every call; {@link PlanetsLoginGuard}
 * closes the login form itself.
 */
@Service
public class PlanetsLoginSwitch {

    private final ReloadableClientRegistrationRepository providers;
    private final UserManagementService users;

    public PlanetsLoginSwitch(ReloadableClientRegistrationRepository providers, UserManagementService users) {
        this.providers = providers;
        this.users = users;
    }

    public boolean isOn() {
        return LoginProviders.planetsEnabled(providers, null);
    }

    /** the admins who can still log in without planets.nu; without any the login must stay on */
    public List<AppUser> otherAdmins() {
        Set<String> usable = LoginProviders.available(providers, LoginProviders.blueskyEnabled(providers, null), false)
                .stream().map(LoginOption::id).collect(Collectors.toSet());
        return users.findAllUsers().stream()
                .filter(user -> AppRoles.ADMIN.equals(user.getRole()) && !user.isBlocked() && !user.isPending())
                // proves that the login with this provider works
                .filter(user -> user.getLastLoginAt() != null)
                .filter(user -> usable.contains(user.getProvider()))
                .toList();
    }

    public void turnOn() {
        save(true);
    }

    /** @throws TextException when nobody could administrate the app any more */
    public void turnOff() {
        if (otherAdmins().isEmpty()) {
            throw new TextException("planetsLogin.noOtherAdmin");
        }
        save(false);
    }

    private void save(boolean on) {
        try {
            providers.credentialsFile().saveProperty(LoginProviders.PLANETS_ENABLED_KEY, String.valueOf(on));
        } catch (RuntimeException e) {
            throw new TextException("planetsLogin.saveFailed", e.getMessage());
        }
    }
}
