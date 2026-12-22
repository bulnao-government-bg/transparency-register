package bg.bulnao.trbg.m06.port.in;

import bg.bulnao.trbg.m06.domain.ContentPage;

import java.util.List;
import java.util.Optional;

/** Четене на информационните страници — публично (по slug) и за списъка в back-office. */
public interface ReadContentPage {

    Optional<ContentPage> bySlug(String slug);

    List<ContentPage> listAll();
}
