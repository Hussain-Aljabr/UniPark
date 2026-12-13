package com.campus.parking.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Short URLs for the front-end pages in static/. "/" serves index.html
 * (the driver map); /admin, /login and /designer serve their pages without
 * changing the address bar. Old /prototype/*.html links redirect here.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
        registry.addViewController("/admin").setViewName("forward:/admin.html");
        registry.addViewController("/login").setViewName("forward:/admin-login.html");
        registry.addViewController("/designer").setViewName("forward:/designer.html");

        registry.addRedirectViewController("/prototype", "/");
        registry.addRedirectViewController("/prototype/", "/");
        registry.addRedirectViewController("/prototype/index.html", "/");
        registry.addRedirectViewController("/prototype/admin.html", "/admin");
        registry.addRedirectViewController("/prototype/admin-login.html", "/login");
        registry.addRedirectViewController("/prototype/designer.html", "/designer")
                .setKeepQueryParams(true);
    }
}
