package bg.bulnao.trbg.m12.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class HashChainTest {

    @Test
    void produces_deterministic_hash_for_same_input() {
        Instant timestamp = Instant.parse("2026-08-04T10:00:00Z");

        String hash1 = HashChain.computeHash(null, "agg-1", "RegistryRecordSubmitted", "{}", timestamp);
        String hash2 = HashChain.computeHash(null, "agg-1", "RegistryRecordSubmitted", "{}", timestamp);

        assertThat(hash1).isEqualTo(hash2);
        assertThat(hash1).hasSize(64); // SHA-256 hex
    }

    @Test
    void different_previousHash_yields_different_chain() {
        Instant timestamp = Instant.parse("2026-08-04T10:00:00Z");

        String hashA = HashChain.computeHash("aaa", "agg-1", "RegistryRecordRegistered", "{}", timestamp);
        String hashB = HashChain.computeHash("bbb", "agg-1", "RegistryRecordRegistered", "{}", timestamp);

        assertThat(hashA).isNotEqualTo(hashB);
    }

    @Test
    void payload_change_alters_hash_even_with_same_previousHash() {
        Instant timestamp = Instant.parse("2026-08-04T10:00:00Z");

        String hash1 = HashChain.computeHash("prev", "agg-1", "ParticularsChanged", "{\"name\":\"Иван\"}", timestamp);
        String hash2 = HashChain.computeHash("prev", "agg-1", "ParticularsChanged", "{\"name\":\"Петър\"}", timestamp);

        assertThat(hash1).isNotEqualTo(hash2);
    }
}
