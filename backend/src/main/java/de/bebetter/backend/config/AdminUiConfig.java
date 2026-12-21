package de.bebetter.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Sprache der Thymeleaf-Adminseiten (messages/admin*.properties). */
@Configuration
public class AdminUiConfig implements WebMvcConfigurer {

    private final AdminAccessInterceptor accessInterceptor;

    public AdminUiConfig(AdminAccessInterceptor accessInterceptor) {
        this.accessInterceptor = accessInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(accessInterceptor).addPathPatterns("/admin/**")
                .excludePathPatterns("/admin/sso", "/admin/logout", "/admin/admin.css", "/admin/accounts/filter.js");
    }

    @Bean
    LocaleResolver localeResolver() {
        return new AdminLocaleResolver();
    }
}
