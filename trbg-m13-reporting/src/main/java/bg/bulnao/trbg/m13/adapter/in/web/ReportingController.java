package bg.bulnao.trbg.m13.adapter.in.web;

import bg.bulnao.trbg.m13.domain.*;
import bg.bulnao.trbg.m13.port.in.GenerateControlReports;
import bg.bulnao.trbg.m13.port.in.GenerateStatisticsReport;
import bg.bulnao.trbg.m13.port.in.MonitorDeadlines;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Служебен интерфейс за ръководните длъжностни лица на СП (чл. 3 от Наредбата). */
@RestController
@RequestMapping("/api/v1/reporting")
class ReportingController {

    private final GenerateStatisticsReport generateStatisticsReport;
    private final MonitorDeadlines monitorDeadlines;
    private final GenerateControlReports generateControlReports;

    ReportingController(GenerateStatisticsReport generateStatisticsReport, MonitorDeadlines monitorDeadlines,
                         GenerateControlReports generateControlReports) {
        this.generateStatisticsReport = generateStatisticsReport;
        this.monitorDeadlines = monitorDeadlines;
        this.generateControlReports = generateControlReports;
    }

    @GetMapping("/statistics")
    StatisticsReport statistics(@RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        return generateStatisticsReport.generate(from, to);
    }

    @GetMapping("/deadlines/review-queue")
    List<DeadlineAlert> reviewDeadlines() {
        return monitorDeadlines.reviewDeadlines();
    }

    @GetMapping("/deadlines/late-meetings")
    List<LateMeetingReport> lateMeetings() {
        return monitorDeadlines.lateMeetings();
    }

    @GetMapping("/control/contact-counts")
    List<ContactCountReport> contactCounts(@RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate from,
                                           @RequestParam @DateTimeFormat(iso = ISO.DATE) LocalDate to) {
        return generateControlReports.contactCounts(from, to);
    }

    @GetMapping("/control/attendees-without-registration-number")
    List<AttendeeWithoutRegistrationNumber> attendeesWithoutRegistrationNumber() {
        return generateControlReports.attendeesWithoutRegistrationNumber();
    }
}
