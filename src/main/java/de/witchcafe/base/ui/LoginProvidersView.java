package de.witchcafe.base.ui;

import de.witchcafe.i18n.Texts;
import de.witchcafe.i18n.TranslatedTitle;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.Route;

import de.witchcafe.account.PlanetsLoginPanel;
import de.witchcafe.account.PlanetsLoginSwitch;
import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.ui.ProviderCredentialsPanel;
import jakarta.annotation.security.RolesAllowed;

/** Client id and secret of Discord and the other login providers, the buttons of the login page, planets.nu on or off. */
@Route("admin/anmeldung")
@Menu(order = 91, icon = "vaadin:key", title = "Anmeldung")
@RolesAllowed(AppRoles.ADMIN)
public class LoginProvidersView extends VerticalLayout implements TranslatedTitle {

	public LoginProvidersView(ClientRegistrationRepository clientRegistrationRepository, PlanetsLoginSwitch planetsLogin) {
		setSizeFull();
		add(new PlanetsLoginPanel(planetsLogin), new ProviderCredentialsPanel(clientRegistrationRepository, Texts.locale()));
	}
}
