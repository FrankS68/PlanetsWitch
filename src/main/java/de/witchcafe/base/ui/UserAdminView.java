package de.witchcafe.base.ui;

import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

import de.witchcafe.auth.AppRoles;
import de.witchcafe.auth.domain.UserManagementService;
import de.witchcafe.auth.ui.UserAdminPanel;
import jakarta.annotation.security.RolesAllowed;

/** Users who have logged in so far: change role, block. */
@Route("admin/benutzer")
@PageTitle("Benutzer")
@Menu(order = 90, icon = "vaadin:users", title = "Benutzer")
@RolesAllowed(AppRoles.ADMIN)
public class UserAdminView extends VerticalLayout {

	public UserAdminView(UserManagementService userManagementService) {
		setSizeFull();
		add(new UserAdminPanel(userManagementService));
	}
}
