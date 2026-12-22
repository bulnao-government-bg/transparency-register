package bg.bulnao.trbg.m06.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m06.domain.ContentPage;

/** Редакция на информационна страница от back-office (само ADMINISTRATOR — виж SecurityConfig). */
public interface EditContentPage {

    /**
     * Презаписва заглавието и съдържанието на съществуваща страница. Наборът страници е
     * фиксиран — непознат {@code slug} се отхвърля, не се създава нова страница.
     */
    ContentPage edit(String slug, String title, String bodyMarkdown, Actor actor);
}
