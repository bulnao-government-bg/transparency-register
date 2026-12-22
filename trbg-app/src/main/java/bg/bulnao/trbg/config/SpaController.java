package bg.bulnao.trbg.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Fallback за client-side routing на публичния React фронтенд
 * (trbg-web-public, вграден като статични ресурси в тази jar — виж
 * scripts/build-frontend.sh и trbg-app/Dockerfile). Spring Boot вече
 * сервира {@code classpath:/static/} на {@code "/"} автоматично; тук само
 * препращаме дълбоки връзки (напр. {@code /account/meetings} при директно
 * презареждане на страницата) към {@code index.html}, за да поеме React
 * Router-ът клиентски маршрута.
 *
 * <p>Не засяга {@code /api/**} (обслужва се от съответните
 * {@code @RestController}-и, чиито статични сегменти са по-специфични и
 * печелят пред тези pattern-и) нито {@code /actuator/**}. Пътищата с точка
 * (напр. {@code /assets/app.js}) вече са хванати от статичния resource
 * handler преди да стигнат дотук.
 *
 * <p>Всичко под {@code /account} се препраща на всякаква дълбочина — там са дълбоките
 * маршрути (напр. {@code /account/meetings/:id/edit}). За публичните страници
 * дълбочината е изредена изрично (до 3 сегмента), защото Spring 6.1+
 * PathPattern parser-ът (по подразбиране в Spring Boot) забранява
 * pattern сегмент след {@code **}/{@code {*...}}: старият pattern
 * {@code "/**\/{path:[^.]*}"} хвърля {@code IllegalArgumentException} при
 * стартиране ("No more pattern data allowed after ... ** pattern element").
 * При добавяне на по-дълбок публичен маршрут (извън {@code /account}) — добавете го тук.
 */
@Controller
class SpaController {

    @GetMapping({
        "/",
        "/{p1:[^.]*}",
        "/{p1:[^.]*}/{p2:[^.]*}",
        "/{p1:[^.]*}/{p2:[^.]*}/{p3:[^.]*}",
        "/account/**"
    })
    String index() {
        return "forward:/index.html";
    }
}
