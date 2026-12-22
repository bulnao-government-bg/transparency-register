package bg.bulnao.trbg.m06.port.out;

import bg.bulnao.trbg.m06.domain.ContentPage;

import java.util.List;
import java.util.Optional;

public interface ContentPageRepository {

    Optional<ContentPage> findBySlug(String slug);

    List<ContentPage> findAll();

    ContentPage save(ContentPage page);
}
