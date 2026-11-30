package br.com.clinics.common;

import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** {@code /docs} leva à documentação da API e {@code /files/avatars/} serve as fotos de perfil. */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    public static final String AVATARS_PREFIX = "/files/avatars/";

    private final Path avatarsDir;

    public WebConfig(@Value("${app.storage.avatars-dir:./data/avatars}") Path avatarsDir) {
        this.avatarsDir = avatarsDir.toAbsolutePath().normalize();
    }

    /** Fuso do negócio: "aberta agora" e "nascimento no futuro" usam o horário de Recife. */
    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("America/Recife"));
    }

    @Bean
    Path avatarsDir() {
        return avatarsDir;
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/docs", "/swagger-ui/index.html");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler(AVATARS_PREFIX + "**").addResourceLocations(avatarsDir.toUri().toString());
    }
}
