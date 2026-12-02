package org.yamcs.jsle.provider;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.yamcs.jsle.CcsdsTime;
import org.yamcs.jsle.Constants.FrameQuality;
import org.yamcs.jsle.Constants.RequestedFrameQuality;
import org.yamcs.jsle.GVCID;
import org.yamcs.jsle.test.Associations;
import org.yamcs.jsle.test.Loopback;
import org.yamcs.jsle.user.RafServiceUserHandler;
import org.yamcs.jsle.user.RcfServiceUserHandler;

import ccsds.sle.transfer.service.raf.outgoing.pdus.RafProviderToUserPdu;
import ccsds.sle.transfer.service.raf.outgoing.pdus.RafStatusReportInvocation;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfProviderToUserPdu;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfStatusReportInvocation;

/**
 * J8: the RAF and RCF status reports said 0 frames delivered, whatever was sent; the counters were never increased.
 */
public class StatusReportTest {
    private static final byte[] FRAME = new byte[] { 1, 2, 3, 4 };

    @Test
    public void rafReportsCountTheFramesDeliveredSinceBind() {
        Associations<RafServiceUserHandler, RafServiceProvider> raf = Associations.raf().bind(2);
        raf.user.setRequestedFrameQuality(RequestedFrameQuality.allFrames);
        raf.loop.complete(raf.user.start());
        for (FrameQuality q : new FrameQuality[] { FrameQuality.good, FrameQuality.erred, FrameQuality.good }) {
            raf.service.sendFrame(CcsdsTime.now(), q, 0, FRAME, 0, FRAME.length);
        }
        raf.loop.complete(raf.user.requestStatusReport());

        RafStatusReportInvocation report = Loopback.decode(raf.loop.lastToUser(), new RafProviderToUserPdu())
                .getRafStatusReportInvocation();
        assertEquals(3, report.getDeliveredFrameNumber().intValue());
        assertEquals(2, report.getErrorFreeFrameNumber().intValue());
    }

    @Test
    public void rcfReportsCountTheFramesDeliveredSinceBind() {
        Associations<RcfServiceUserHandler, RcfServiceProvider> rcf = Associations.rcf().bind(4);
        rcf.loop.complete(rcf.user.start(new GVCID(0, 100, 1)));
        rcf.service.sendFrame(CcsdsTime.now(), FrameQuality.good, 0, FRAME, 0, FRAME.length);
        rcf.service.sendFrame(CcsdsTime.now(), FrameQuality.good, 0, FRAME, 0, FRAME.length);
        rcf.loop.complete(rcf.user.requestStatusReport());

        RcfStatusReportInvocation report = Loopback.decode(rcf.loop.lastToUser(), new RcfProviderToUserPdu())
                .getRcfStatusReportInvocation();
        assertEquals(2, report.getDeliveredFrameNumber().intValue());
    }
}
