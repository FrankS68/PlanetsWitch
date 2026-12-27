package de.witchcafe.feedback;

import de.witchcafe.i18n.TranslatedTitle;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.Menu;
import com.vaadin.flow.router.Route;

import de.witchcafe.auth.AppRoles;
import jakarta.annotation.security.RolesAllowed;

/** The Vikunja project that gets the wishes of the users. */
@Route("admin/wuensche")
@Menu(order = 92, icon = "vaadin:lightbulb", title = "Wünsche (Vikunja)")
@RolesAllowed(AppRoles.ADMIN)
public class WishSettingsView extends VerticalLayout implements TranslatedTitle {

    public WishSettingsView(WishService wishService) {
        add(new VikunjaPanel(wishService));
    }
}
