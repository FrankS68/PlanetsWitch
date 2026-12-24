package de.witchcafe.base.ui;

import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.ui.ProviderCredentialsPanel;
import jakarta.annotation.security.RolesAllowed;

/** Client id and secret of Discord and the other login providers, and the buttons of the login page. */
@Route("admin/anmeldung")
@PageTitle("Anmeldung")
@Menu(order = 91, icon = "vaadin:key", title = "Anmeldung")
@RolesAllowed(AppRoles.ADMIN)
public class LoginProvidersView extends VerticalLayout {

	public LoginProvidersView(ClientRegistrationRepository clientRegistrationRepository) {
		setSizeFull();
		add(new ProviderCredentialsPanel(clientRegistrationRepository));
	}
}
