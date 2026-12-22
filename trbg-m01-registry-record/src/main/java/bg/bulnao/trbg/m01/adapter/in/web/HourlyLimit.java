package bg.bulnao.trbg.m01.adapter.in.web;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Най-много {@code max} действия на акаунт за последния час (плъзгащ се прозорец).
 * ponytail: в паметта на една инстанция — нулира се при рестарт и не се споделя; при втора инстанция
 * или траен лимит — таблица в базата.
 */
final class HourlyLimit {

    private final int max;
    private final Map<UUID, Deque<Instant>> uses = new ConcurrentHashMap<>();

    HourlyLimit(int max) {
        this.max = max;
    }

    boolean tryAcquire(UUID accountId, Instant now) {
        boolean[] acquired = {false};
        uses.compute(accountId, (id, existing) -> {
            Deque<Instant> recent = existing == null ? new ArrayDeque<>() : existing;
            Instant cutoff = now.minus(Duration.ofHours(1));
            while (!recent.isEmpty() && !recent.peekFirst().isAfter(cutoff)) {
                recent.removeFirst();
            }
            if (recent.size() < max) {
                recent.addLast(now);
                acquired[0] = true;
            }
            return recent;
        });
        return acquired[0];
    }
}
