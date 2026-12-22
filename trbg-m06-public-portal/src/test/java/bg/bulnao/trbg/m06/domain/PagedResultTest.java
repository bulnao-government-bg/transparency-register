package bg.bulnao.trbg.m06.domain;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class PagedResultTest {

    private static final List<Integer> N = IntStream.range(0, 25).boxed().toList();

    @Test
    void slices_the_requested_page() {
        PagedResult<Integer> p = PagedResult.of(N, 1, 10);
        assertThat(p.content()).containsExactly(10, 11, 12, 13, 14, 15, 16, 17, 18, 19);
        assertThat(p.totalElements()).isEqualTo(25);
        assertThat(p.page()).isEqualTo(1);
        assertThat(p.size()).isEqualTo(10);
    }

    @Test
    void last_partial_page() {
        assertThat(PagedResult.of(N, 2, 10).content()).containsExactly(20, 21, 22, 23, 24);
    }

    @Test
    void page_past_the_end_is_empty_not_error() {
        PagedResult<Integer> p = PagedResult.of(N, 99, 10);
        assertThat(p.content()).isEmpty();
        assertThat(p.totalElements()).isEqualTo(25);
    }

    @Test
    void clamps_negative_page_and_out_of_range_size() {
        assertThat(PagedResult.of(N, -3, 10).page()).isZero();
        assertThat(PagedResult.of(N, 0, 0).size()).isEqualTo(1);
        assertThat(PagedResult.of(N, 0, 9999).size()).isEqualTo(100);
    }
}
