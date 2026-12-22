package bg.bulnao.trbg.m13.port.in;

import bg.bulnao.trbg.m13.domain.DeadlineAlert;
import bg.bulnao.trbg.m13.domain.LateMeetingReport;

import java.util.List;

/** Оперативен мониторинг на сроковете (раздел 4.13 от архитектурния документ). */
public interface MonitorDeadlines {

    /** Обединен изглед на работния списък на М03 (чл. 7, ал. 1-2 от Наредбата). */
    List<DeadlineAlert> reviewDeadlines();

    /** Срещи, вписани извън 3-дневния срок от провеждането им (чл. 9, ал. 1 от Наредбата). */
    List<LateMeetingReport> lateMeetings();
}
