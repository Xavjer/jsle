package org.yamcs.jsle.provider;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.Test;
import org.yamcs.jsle.Constants.DeliveryMode;
import org.yamcs.jsle.GVCID;
import org.yamcs.jsle.ParameterName;
import org.yamcs.jsle.SleException;
import org.yamcs.jsle.SleParameter;
import org.yamcs.jsle.test.Associations;
import org.yamcs.jsle.test.Loopback;
import org.yamcs.jsle.user.RcfServiceUserHandler;

import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfGetParameterReturnPduV2To4;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfGetParameterReturnPduV6;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfProviderToUserPdu;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfStartReturn;
import ccsds.sle.transfer.service.rcf.structures.GvcId;
import ccsds.sle.transfer.service.rcf.structures.GvcIdSet;
import ccsds.sle.transfer.service.rcf.structures.GvcIdSetV1To4;
import ccsds.sle.transfer.service.rcf.structures.MasterChannelComposition;
import ccsds.sle.transfer.service.rcf.structures.RequestedGvcId;

/**
 * RCF GET-PARAMETER between a jsle user and a jsle provider, both checking ISP1 credentials.
 */
public class RcfGetParameterTest {

    /**
     * J1: the provider's return had no performer credentials and could not be encoded; the parameters had no values
     * either.
     */
    @Test
    public void everyParameterHasItsValue() {
        for (int version = 2; version <= 5; version++) {
            Associations<RcfServiceUserHandler, RcfServiceProvider> rcf = Associations.rcf().bind(version);

            assertEquals(1L, value(rcf, ParameterName.bufferSize));
            assertSame(DeliveryMode.rtnTimelyOnline, value(rcf, ParameterName.deliveryMode));
            assertEquals(1L, value(rcf, ParameterName.latencyLimit));
            assertNull(value(rcf, ParameterName.reportingCycle)); // periodic reporting off
            assertNotNull(((RequestedGvcId) value(rcf, ParameterName.requestedGvcid)).getUndefined());
            // J9: an empty set (any GVCID accepted) is no valid answer; the ESA SLE API aborted on it
            assertTrue(rcf.loop.failure(rcf.user.getParameter(ParameterName.permittedGvcidSet.id()))
                    .toString().contains("other reason"));
            assertEquals(30L, value(rcf, ParameterName.returnTimeoutPeriod));

            rcf.loop.complete(rcf.user.start(new GVCID(0, 100, 1)));
            rcf.loop.complete(rcf.user.schedulePeriodicStatusReport(15));
            assertEquals("0/100/1", gvcid(((RequestedGvcId) value(rcf, ParameterName.requestedGvcid)).getGvcid()));
            assertEquals(15L, value(rcf, ParameterName.reportingCycle));
        }
    }

    @Test
    public void onlyPermittedGvcidsCanBeRequested() {
        Associations<RcfServiceUserHandler, RcfServiceProvider> rcf = Associations.rcf();
        rcf.service.getParameters().addPermittedGvcid(new GVCID(0, 100, -1));
        rcf.service.getParameters().addPermittedGvcid(new GVCID(1, 200, 2));
        rcf.service.getParameters().addPermittedGvcid(new GVCID(1, 200, 5));
        rcf.bind(3);

        List<MasterChannelComposition> set = ((GvcIdSet) value(rcf, ParameterName.permittedGvcidSet))
                .getMasterChannelComposition();
        assertEquals(2, set.size());
        assertEquals(100, set.get(0).getSpacecraftId().intValue());
        assertNotNull(set.get(0).getMcOrVcList().getMasterChannel());
        assertEquals(200, set.get(1).getSpacecraftId().intValue());
        assertEquals(1, set.get(1).getVersionNumber().intValue());
        assertEquals(List.of(2, 5), set.get(1).getMcOrVcList().getVcList().getVcId().stream()
                .map(vc -> vc.intValue()).collect(Collectors.toList()));
        // J2 for RCF: versions 2 to 4 have SEQUENCE OF where version 5 has SET OF; the decoder checks the tags
        GvcIdSetV1To4 sent = Loopback.decode(rcf.loop.lastToUser(), new RcfGetParameterReturnPduV2To4()).getResult()
                .getPositiveResult().getParPermittedGvcidSet().getParameterValue();
        assertEquals(2, sent.getMasterChannelCompositionV1To4().size());

        // J7: the negative return lacked its invoke id and result and was dropped
        for (GVCID refused : new GVCID[] { new GVCID(1, 200, 3), new GVCID(0, 100, 1) }) {
            rcf.loop.failure(rcf.user.start(refused));
            RcfStartReturn ret = Loopback.decode(rcf.loop.lastToUser(), new RcfProviderToUserPdu())
                    .getRcfStartReturn();
            assertEquals(5, ret.getResult().getNegativeResult().getSpecific().intValue()); // invalid GVCID
        }
        rcf.loop.complete(rcf.user.start(new GVCID(1, 200, 5)));
        assertEquals("1/200/5", gvcid(((RequestedGvcId) value(rcf, ParameterName.requestedGvcid)).getGvcid()));
    }

    /**
     * J10: version 6 (CCSDS 911.2-B-4). The requested GVCID is a GvcId without 'undefined': before START the provider
     * reports the first permitted GVCID. USLP channels (frame version 12, 16-bit spacecraft id) can be permitted and
     * requested.
     */
    @Test
    public void versionSix() {
        Associations<RcfServiceUserHandler, RcfServiceProvider> rcf = Associations.rcf();
        rcf.service.getParameters().addPermittedGvcid(new GVCID(12, 40000, 1));
        rcf.service.getParameters().addPermittedGvcid(new GVCID(0, 100, 1));
        rcf.bind(6);

        assertEquals("12/40000/1", gvcid(((RequestedGvcId) value(rcf, ParameterName.requestedGvcid)).getGvcid()));
        // on the wire a plain GvcId, which the version 5 type (a CHOICE) cannot decode
        GvcId sent = Loopback.decode(rcf.loop.lastToUser(), new RcfGetParameterReturnPduV6()).getResult()
                .getPositiveResult().getParReqGvcId().getParameterValue();
        assertEquals(40000, sent.getSpacecraftId().intValue());
        assertEquals(12, sent.getVersionNumber().intValue());

        List<MasterChannelComposition> set = ((GvcIdSet) value(rcf, ParameterName.permittedGvcidSet))
                .getMasterChannelComposition();
        assertEquals(2, set.size());
        assertEquals(12, set.get(0).getVersionNumber().intValue());
        assertEquals(40000, set.get(0).getSpacecraftId().intValue());
        assertEquals(2L, value(rcf, ParameterName.minReportingCycle));

        rcf.loop.complete(rcf.user.start(new GVCID(0, 100, 1)));
        assertEquals("0/100/1", gvcid(((RequestedGvcId) value(rcf, ParameterName.requestedGvcid)).getGvcid()));
        rcf.loop.complete(rcf.user.stop());
        rcf.loop.complete(rcf.user.start(new GVCID(12, 40000, 1)));
        assertEquals("12/40000/1", gvcid(((RequestedGvcId) value(rcf, ParameterName.requestedGvcid)).getGvcid()));
    }

    /** J10: without permitted GVCIDs (any is accepted) version 6 has no requested GVCID to report before START. */
    @Test
    public void versionSixWithoutPermittedGvcids() {
        Associations<RcfServiceUserHandler, RcfServiceProvider> rcf = Associations.rcf().bind(6);
        assertTrue(rcf.loop.failure(rcf.user.getParameter(ParameterName.requestedGvcid.id())).toString()
                .contains("other reason"));
        rcf.loop.complete(rcf.user.start(new GVCID(12, 40000, 1)));
        assertEquals("12/40000/1", gvcid(((RequestedGvcId) value(rcf, ParameterName.requestedGvcid)).getGvcid()));
    }

    @Test
    public void parametersOfVersion5AndUnknownOnesAreRejected() {
        Associations<RcfServiceUserHandler, RcfServiceProvider> rcf = Associations.rcf().bind(4);
        for (int id : new int[] { ParameterName.minReportingCycle.id(), ParameterName.requestedFrameQuality.id(),
                9999 }) {
            Throwable e = rcf.loop.failure(rcf.user.getParameter(id));
            assertTrue(e.toString(), e instanceof SleException);
        }
    }

    private static Object value(Associations<RcfServiceUserHandler, ?> rcf, ParameterName name) {
        SleParameter p = rcf.loop.complete(rcf.user.getParameter(name.id()));
        assertSame(name, p.getParameterName());
        return p.getParameterValue();
    }

    private static String gvcid(GvcId g) {
        return g.getVersionNumber() + "/" + g.getSpacecraftId() + "/" + g.getVcId().getVirtualChannel();
    }
}
