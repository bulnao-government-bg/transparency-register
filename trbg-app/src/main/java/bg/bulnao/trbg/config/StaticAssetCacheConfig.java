package bg.bulnao.trbg.config;

import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Дългоживущо кеширане за версионираните статични ресурси на публичния фронтенд
 * (`trbg-web-public`, вграден в тази jar — виж {@link SpaController}). Spring
 * Security добавя {@code Cache-Control: no-store} по подразбиране на ВСЕКИ
 * отговор, освен ако по-рано в обработката вече не е зададен Cache-Control
 * хедър — точно това правят регистрираните тук resource handler-и.
 *
 * <p>Само {@code /assets/**} (Vite build с хеш в името — safe за immutable) и
 * {@code /fonts/**} (самостоятелно хостваният Source Serif 4, обновен дизайн
 * 01.09.2026) — НЕ {@code index.html}/{@code "/"}, който трябва да остане
 * no-cache, за да поемат клиентите нов деплой веднага. Без това шрифтът се
 * тегли наново при всяко зареждане на страница и {@code font-display: swap}
 * показва Georgia за ~200ms преди да пренареди на Source Serif 4 — на живо
 * изглежда като "грешен шрифт" (виж docs/PROJECT_STATUS.md, 2026-09-01).
 */
@Configuration
class StaticAssetCacheConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        CacheControl oneYearImmutable = CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable();
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(oneYearImmutable);
        registry.addResourceHandler("/fonts/**")
                .addResourceLocations("classpath:/static/fonts/")
                .setCacheControl(oneYearImmutable);
    }
}
