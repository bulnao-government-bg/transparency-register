package bg.bulnao.trbg;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Входна точка на модулния монолит „Регистър за прозрачност“.
 *
 * <p>Нарочно е в корневия пакет {@code bg.bulnao.trbg}, за да покрие
 * стандартното component-scan поведение на Spring Boot всички модули
 * (kernel, m01, m11, m12, ...) без ръчно изброяване на base-packages.
 *
 * <p>{@code @EnableScheduling} захранва планираните задачи на М01 (нощно заличаване на
 * недовършени DRAFT партиди) и М03 (служебно заличаване при просрочени указания —
 * чл. 7, ал. 3 от Наредбата).
 *
 * <p>{@code @EnableAsync} захранва асинхронната доставка на е-писма след commit
 * ({@code NotificationDeliveryService}, М10) — през автоконфигурирания
 * {@code applicationTaskExecutor} на Spring Boot.
 */
@SpringBootApplication
@EnableScheduling
@EnableAsync
public class TrbgApplication {

    public static void main(String[] args) {
        SpringApplication.run(TrbgApplication.class, args);
    }
}
