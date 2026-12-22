package bg.bulnao.trbg.m09.port.out;

import bg.bulnao.trbg.m09.domain.RegixCallLogEntry;

/** Технически лог на RegiX извикванията (не се бърка с М12 правния журнал). */
public interface RegixCallLogPort {

    void record(RegixCallLogEntry entry);
}
