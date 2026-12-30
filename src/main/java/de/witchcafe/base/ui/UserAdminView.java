package de.witchcafe.base.ui;

import de.witchcafe.i18n.Texts;
import de.witchcafe.i18n.TranslatedTitle;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.Route;

import de.witchcafe.account.AiGrantPanel;
import de.witchcafe.account.AiGrantService;
import de.witchcafe.account.PlanetsLoginSwitch;
import de.witchcafe.account.PlayerLinkPanel;
import de.witchcafe.account.PlayerLinkService;
import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.domain.UserManagementService;
import de.witchcafe.auth.ui.UserAdminPanel;
import jakarta.annotation.security.RolesAllowed;

/** Users who may log in: admit planets names, change role, block, link with players, allow AI analyses. */
@Route("admin/benutzer")
@Menu(order = 90, icon = "vaadin:users", title = "Benutzer")
@RolesAllowed(AppRoles.ADMIN)
public class UserAdminView extends VerticalLayout implements TranslatedTitle {

	public UserAdminView(UserManagementService userManagementService, PlayerLinkService playerLinkService,
			PlanetsLoginSwitch planetsLogin, AiGrantService aiGrants) {
		setSizeFull();
		UserAdminPanel users = new UserAdminPanel(userManagementService, Texts.locale()).withStatusFilter();
		// admitting a planets.nu name makes no sense while nobody can log in with it
		add(planetsLogin.isOn() ? users.withPlanetsAdmission() : users,
				new PlayerLinkPanel(userManagementService, playerLinkService),
				new AiGrantPanel(userManagementService, aiGrants));
	}
}
