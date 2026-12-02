package org.yamcs.jsle.provider;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.Test;
import org.yamcs.jsle.Constants.UnbindReason;
import org.yamcs.jsle.test.Associations;
import org.yamcs.jsle.test.Loopback;
import org.yamcs.jsle.user.AbstractServiceUserHandler;

import ccsds.sle.transfer.service.common.pdus.SleScheduleStatusReportReturn;
import ccsds.sle.transfer.service.raf.outgoing.pdus.RafProviderToUserPdu;

/**
 * SCHEDULE-STATUS-REPORT on the provider side, for RAF and CLTU in the versions the provider accepts (2 to 4).
 */
public class ScheduleStatusReportTest {
    // tags of the provider-to-user PDUs
    private static final int RETURN = 5;
    private static final int RAF_REPORT = 9;
    private static final int CLTU_REPORT = 13;

    /**
     * J3: an immediate report got no return; the result CHOICE was never set and the return could not be encoded.
     */
    @Test
    public void anImmediateReportFollowsItsPositiveReturn() {
        for (int version = 2; version <= 4; version++) {
            Associations<?, ?> raf = Associations.raf().bind(version);
            raf.loop.toUser.clear();
            raf.loop.complete(raf.user.requestStatusReport());
            assertEquals(List.of(RETURN, RAF_REPORT), tags(raf.loop.toUser));

            Associations<?, ?> cltu = Associations.cltu().bind(version);
            cltu.loop.toUser.clear();
            cltu.loop.complete(cltu.user.requestStatusReport());
            assertEquals(List.of(RETURN, CLTU_REPORT), tags(cltu.loop.toUser));

            // one report only
            raf.loop.advance(10, TimeUnit.MINUTES);
            assertEquals(2, raf.loop.toUser.size());
        }
    }

    @Test
    public void periodicReportsComeEveryCycleUntilStopped() {
        Associations<?, ?> raf = Associations.raf().bind(4);
        raf.loop.toUser.clear();
        raf.loop.complete(raf.user.schedulePeriodicStatusReport(5));
        assertEquals(List.of(RETURN, RAF_REPORT), tags(raf.loop.toUser));
        assertEquals(5, raf.provider.getReportingCycle());

        raf.loop.advance(5, TimeUnit.SECONDS);
        raf.loop.advance(5, TimeUnit.SECONDS);
        assertEquals(List.of(RETURN, RAF_REPORT, RAF_REPORT, RAF_REPORT), tags(raf.loop.toUser));

        // a new cycle replaces the old one
        raf.loop.toUser.clear();
        raf.loop.complete(raf.user.schedulePeriodicStatusReport(20));
        raf.loop.advance(10, TimeUnit.SECONDS);
        assertEquals(List.of(RETURN, RAF_REPORT), tags(raf.loop.toUser));
        raf.loop.advance(10, TimeUnit.SECONDS);
        assertEquals(List.of(RETURN, RAF_REPORT, RAF_REPORT), tags(raf.loop.toUser));

        raf.loop.toUser.clear();
        raf.loop.complete(raf.user.stopPeriodicStatusReport());
        raf.loop.advance(10, TimeUnit.MINUTES);
        assertEquals(List.of(RETURN), tags(raf.loop.toUser));
        assertEquals(0, raf.provider.getReportingCycle());
    }

    @Test
    public void aReportingCycleOutsideTheLimitsIsRejected() {
        Associations<?, ?> raf = Associations.raf();
        raf.provider.setMinReportingCycle(10);
        raf.bind(4);
        for (int cycle : new int[] { 9, 601 }) {
            raf.loop.toUser.clear();
            raf.loop.failure(raf.user.schedulePeriodicStatusReport(cycle));
            assertEquals(List.of(RETURN), tags(raf.loop.toUser));
            assertEquals(2, specificDiagnostic(raf.loop.lastToUser())); // invalid reporting cycle
        }
        raf.loop.complete(raf.user.schedulePeriodicStatusReport(10));
        raf.loop.complete(raf.user.schedulePeriodicStatusReport(600));
    }

    @Test
    public void stoppingReportsThatAreNotRunningIsRejected() {
        Associations<?, ?> cltu = Associations.cltu().bind(2);
        cltu.loop.failure(cltu.user.stopPeriodicStatusReport());
        assertEquals(1, specificDiagnostic(cltu.loop.lastToUser())); // already stopped

        cltu.loop.complete(cltu.user.schedulePeriodicStatusReport(10));
        cltu.loop.complete(cltu.user.stopPeriodicStatusReport());
        cltu.loop.failure(cltu.user.stopPeriodicStatusReport());
    }

    @Test
    public void reportsEndWithTheAssociation() {
        Associations<?, ?> raf = Associations.raf().bind(3);
        raf.loop.complete(raf.user.schedulePeriodicStatusReport(10));
        AbstractServiceUserHandler user = raf.user;
        raf.loop.complete(user.unbind(UnbindReason.END));
        raf.loop.toUser.clear();
        raf.loop.advance(10, TimeUnit.MINUTES);
        assertTrue(raf.loop.toUser.isEmpty());
    }

    private static List<Integer> tags(List<byte[]> pdus) {
        return pdus.stream().map(p -> Loopback.tag(p).tagNumber).collect(Collectors.toList());
    }

    private static int specificDiagnostic(byte[] pdu) {
        SleScheduleStatusReportReturn r = Loopback.decode(pdu, new RafProviderToUserPdu())
                .getRafScheduleStatusReportReturn();
        assertNotNull(r);
        return r.getResult().getNegativeResult().getSpecific().intValue();
    }
}
