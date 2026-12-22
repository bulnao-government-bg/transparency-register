package bg.bulnao.trbg.m13.adapter.in.web;

import bg.bulnao.trbg.m13.port.in.GenerateControlReports;
import bg.bulnao.trbg.m13.port.in.GenerateStatisticsReport;
import bg.bulnao.trbg.m13.port.in.MonitorDeadlines;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReportingControllerTest {

    @Test
    void the_period_is_sent_as_plain_iso_dates() throws Exception {
        GenerateStatisticsReport statistics = mock(GenerateStatisticsReport.class);
        GenerateControlReports control = mock(GenerateControlReports.class);
        MockMvc mvc = MockMvcBuilders
                .standaloneSetup(new ReportingController(statistics, mock(MonitorDeadlines.class), control)).build();

        mvc.perform(get("/api/v1/reporting/statistics?from=2026-07-01&to=2026-07-05")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/reporting/control/contact-counts?from=2026-07-01&to=2026-07-05"))
                .andExpect(status().isOk());

        verify(statistics).generate(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 5));
        verify(control).contactCounts(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 5));
    }
}
