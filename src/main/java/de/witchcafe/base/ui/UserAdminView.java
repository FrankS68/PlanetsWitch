package de.witchcafe.base.ui;

import static de.witchcafe.i18n.Texts.t;

import de.witchcafe.i18n.Texts;
import de.witchcafe.i18n.TranslatedTitle;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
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

/** Users who may log in: admit planets names, change role, block, link with players, allow AI analyses; one tab per table. */
@Route("admin/benutzer")
@Menu(order = 90, icon = "vaadin:users", title = "Benutzer")
@RolesAllowed(AppRoles.ADMIN)
public class UserAdminView extends VerticalLayout implements TranslatedTitle {

	public UserAdminView(UserManagementService userManagementService, PlayerLinkService playerLinkService,
			PlanetsLoginSwitch planetsLogin, AiGrantService aiGrants) {
		setSizeFull();
		UserAdminPanel users = new UserAdminPanel(userManagementService, Texts.locale()).withStatusFilter();
		// admitting a planets.nu name makes no sense while nobody can log in with it
		if (planetsLogin.isOn()) {
			users.withPlanetsAdmission();
		}
		PlayerLinkPanel links = new PlayerLinkPanel(userManagementService, playerLinkService);
		AiGrantPanel grants = new AiGrantPanel(userManagementService, aiGrants);
		TabSheet tabs = new TabSheet();
		tabs.setSizeFull();
		tabs.add(t("page.UserAdminView"), users);
		Tab linksTab = tabs.add(t("link.admin.title"), links);
		Tab grantsTab = tabs.add(t("grant.tab"), grants);
		// both list the users, who may have been admitted or blocked in the first tab
		tabs.addSelectedChangeListener(event -> {
			if (event.getSelectedTab() == linksTab) {
				links.refresh();
			}
			else if (event.getSelectedTab() == grantsTab) {
				grants.refresh();
			}
		});
		add(tabs);
	}
}
