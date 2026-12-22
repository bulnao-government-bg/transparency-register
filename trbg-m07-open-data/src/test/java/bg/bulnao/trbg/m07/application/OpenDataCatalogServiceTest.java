package bg.bulnao.trbg.m07.application;

import bg.bulnao.trbg.m07.domain.DatasetDescriptor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OpenDataCatalogServiceTest {

    @Test
    void catalog_lists_the_datasets_with_both_formats_under_cc0() {
        List<DatasetDescriptor> catalog = new OpenDataCatalogService().catalog();

        assertThat(catalog).extracting(DatasetDescriptor::code)
                .containsExactlyInAnyOrder("registry-entries", "meetings");
        assertThat(catalog).allSatisfy(d -> {
            assertThat(d.formats()).hasSize(2);
            assertThat(d.downloadPaths()).hasSize(2);
            assertThat(d.licenseCode()).isEqualTo("CC0 1.0");
        });
    }
}
