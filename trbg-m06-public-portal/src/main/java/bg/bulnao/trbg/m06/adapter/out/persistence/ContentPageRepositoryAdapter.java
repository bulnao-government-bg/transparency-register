package bg.bulnao.trbg.m06.adapter.out.persistence;

import bg.bulnao.trbg.m06.domain.ContentPage;
import bg.bulnao.trbg.m06.port.out.ContentPageRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class ContentPageRepositoryAdapter implements ContentPageRepository {

    private final ContentPageJpaRepository jpaRepository;

    ContentPageRepositoryAdapter(ContentPageJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Optional<ContentPage> findBySlug(String slug) {
        return jpaRepository.findById(slug).map(ContentPageRepositoryAdapter::toDomain);
    }

    @Override
    public List<ContentPage> findAll() {
        return jpaRepository.findAll(Sort.by("title")).stream().map(ContentPageRepositoryAdapter::toDomain).toList();
    }

    @Override
    public ContentPage save(ContentPage page) {
        ContentPageEntity saved = jpaRepository.save(new ContentPageEntity(
                page.slug(), page.title(), page.bodyMarkdown(), page.updatedAt(), page.updatedBy()));
        return toDomain(saved);
    }

    private static ContentPage toDomain(ContentPageEntity e) {
        return new ContentPage(e.getSlug(), e.getTitle(), e.getBodyMarkdown(), e.getUpdatedAt(), e.getUpdatedBy());
    }
}
