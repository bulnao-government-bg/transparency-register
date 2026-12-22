package bg.bulnao.trbg.m03.adapter.in.scheduler;

import bg.bulnao.trbg.m03.port.in.ReconcileExternalRegistries;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class RegistrySubjectReconciliationSchedulerTest {

    private final ReconcileExternalRegistries port = mock(ReconcileExternalRegistries.class);

    @Test
    void disabled_flag_skips_run() {
        new RegistrySubjectReconciliationScheduler(port, false).run();
        verifyNoInteractions(port);
    }

    @Test
    void enabled_flag_runs() {
        new RegistrySubjectReconciliationScheduler(port, true).run();
        verify(port).runAutomatically();
    }
}
