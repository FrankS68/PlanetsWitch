package de.witchcafe.account;

import java.io.IOException;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import de.witchcafe.auth.planets.PlanetsLoginController;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Closes the form /login/planets while the login with planets.nu is off: without this it would still
 * accept names and passwords from everyone who knows the address. Goes by the controller, not by the path.
 */
@Configuration
public class PlanetsLoginGuard implements WebMvcConfigurer, HandlerInterceptor {

    private final PlanetsLoginSwitch planetsLogin;

    public PlanetsLoginGuard(PlanetsLoginSwitch planetsLogin) {
        this.planetsLogin = planetsLogin;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (handler instanceof HandlerMethod method
                && PlanetsLoginController.class.isAssignableFrom(method.getBeanType()) && !planetsLogin.isOn()) {
            response.sendRedirect(request.getContextPath() + "/login");
            return false;
        }
        return true;
    }
}
