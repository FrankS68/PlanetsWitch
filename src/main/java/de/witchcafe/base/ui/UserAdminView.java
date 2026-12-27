package de.witchcafe.base.ui;

import de.witchcafe.i18n.Texts;
import de.witchcafe.i18n.TranslatedTitle;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.Route;

import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.domain.UserManagementService;
import de.witchcafe.auth.ui.UserAdminPanel;
import jakarta.annotation.security.RolesAllowed;

/** Users who may log in: admit planets names, change role, block. */
@Route("admin/benutzer")
@Menu(order = 90, icon = "vaadin:users", title = "Benutzer")
@RolesAllowed(AppRoles.ADMIN)
public class UserAdminView extends VerticalLayout implements TranslatedTitle {

	public UserAdminView(UserManagementService userManagementService) {
		setSizeFull();
		add(new UserAdminPanel(userManagementService, Texts.locale()).withPlanetsAdmission());
	}
}
