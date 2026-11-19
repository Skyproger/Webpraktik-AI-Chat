package ru.webpraktik.assistant;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final Settings settings;

    public WebConfig(Settings settings) {
        this.settings = settings;
    }

    /** The interface on another origin sends the session cookie, so origins are listed explicitly. */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (!settings.corsOrigins.isEmpty()) {
            registry.addMapping("/api/**")
                    .allowedOrigins(settings.corsOrigins.toArray(String[]::new))
                    .allowedMethods("GET", "POST")
                    .allowedHeaders("Content-Type", "Authorization")
                    .allowCredentials(true);
        }
    }

    /** Files of the built interface (JS, CSS). They contain no documents; index.html is served by PageController. */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        if (!settings.frontendDist.isEmpty()) {
            registry.addResourceHandler("/assets/**")
                    .addResourceLocations(Path.of(settings.frontendDist).toAbsolutePath().resolve("assets").toUri().toString() + "/");
        }
    }

    /** Answers and documents depend on the user, so nothing is cached by the browser or a proxy. */
    @Bean
    OncePerRequestFilter noStoreFilter() {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                            FilterChain chain) throws ServletException, IOException {
                response.setHeader("Cache-Control", "no-store");
                chain.doFilter(request, response);
            }
        };
    }
}
