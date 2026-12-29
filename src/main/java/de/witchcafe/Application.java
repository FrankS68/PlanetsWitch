package de.witchcafe;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.component.dependency.NpmPackage;
import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.ColorScheme;
import com.vaadin.flow.component.page.Push;
import com.vaadin.flow.theme.lumo.Lumo;

@SpringBootApplication
@StyleSheet(Lumo.STYLESHEET)
@StyleSheet(Lumo.COMPACT_STYLESHEET)
@StyleSheet("responsive.css")
@ColorScheme(ColorScheme.Value.DARK)
// @NpmPackage(value = "apexcharts", version = "3.45.2")
// @JsModule("apexcharts") // Vite weiß automatisch, wo in node_modules die main-Datei liegt
// @JsModule("@appreciated/apexcharts-flow/apexcharts-wrapper.ts")
// @NpmPackage(value = "@webcomponents/shadycss", version = "1.11.2")
// planets data lives in Neo4j (see Neo4jConfig), JPA/H2 only holds the users of witch-auth, their wishes and their links to players
@EnableJpaRepositories(basePackages = { "de.witchcafe.auth.domain", "de.witchcafe.feedback", "de.witchcafe.account" })
@EntityScan(basePackages = { "de.witchcafe.planets", "de.witchcafe.auth.domain", "de.witchcafe.feedback", "de.witchcafe.account" })
@EnableScheduling
public class Application implements AppShellConfigurator {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }

}
