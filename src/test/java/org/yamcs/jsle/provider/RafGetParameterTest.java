package org.yamcs.jsle.provider;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.EnumSet;

import org.junit.Test;
import org.yamcs.jsle.Constants.DeliveryMode;
import org.yamcs.jsle.Constants.RequestedFrameQuality;
import org.yamcs.jsle.ParameterName;
import org.yamcs.jsle.SleException;
import org.yamcs.jsle.SleParameter;
import org.yamcs.jsle.test.Associations;
import org.yamcs.jsle.test.Loopback;
import org.yamcs.jsle.user.RafServiceUserHandler;

import ccsds.sle.transfer.service.raf.outgoing.pdus.RafProviderToUserPdu;
import ccsds.sle.transfer.service.raf.outgoing.pdus.RafStartReturn;

/**
 * RAF GET-PARAMETER between a jsle user and a jsle provider, both checking ISP1 credentials.
 */
public class RafGetParameterTest {

    /**
     * J1: the provider's return had no performer credentials and could not be encoded; the parameters had no values
     * either. J4: the user completed its {@code CompletableFuture<SleParameter>} with the ASN.1 type.
     */
    @Test
    public void everyParameterHasItsValue() {
        for (int version = 2; version <= 4; version++) {
            Associations<RafServiceUserHandler, RafServiceProvider> raf = Associations.raf().bind(version);

            assertEquals(1L, value(raf, ParameterName.bufferSize));
            assertSame(DeliveryMode.rtnTimelyOnline, value(raf, ParameterName.deliveryMode));
            assertEquals(1L, value(raf, ParameterName.latencyLimit));
            assertNull(value(raf, ParameterName.reportingCycle)); // periodic reporting off
            assertSame(RequestedFrameQuality.allFrames, value(raf, ParameterName.requestedFrameQuality));
            assertEquals(30L, value(raf, ParameterName.returnTimeoutPeriod));

            raf.user.setRequestedFrameQuality(RequestedFrameQuality.erredFramesOnly);
            raf.loop.complete(raf.user.start());
            raf.loop.complete(raf.user.schedulePeriodicStatusReport(15));
            assertSame(RequestedFrameQuality.erredFramesOnly, value(raf, ParameterName.requestedFrameQuality));
            assertEquals(15L, value(raf, ParameterName.reportingCycle));
        }
    }

    @Test
    public void theServiceInstanceConfigurationIsReported() {
        Associations<RafServiceUserHandler, RafServiceProvider> raf = Associations.raf();
        raf.service.getParameters().setDeliveryMode(DeliveryMode.rtnOffline);
        raf.service.getParameters().setBufferSize(100);
        raf.provider.setReturnTimeoutPeriod(120);
        raf.bind(4);

        assertSame(DeliveryMode.rtnOffline, value(raf, ParameterName.deliveryMode));
        assertNull(value(raf, ParameterName.latencyLimit)); // offline
        assertEquals(100L, value(raf, ParameterName.bufferSize));
        assertEquals(120L, value(raf, ParameterName.returnTimeoutPeriod));
    }

    @Test
    public void parametersOfVersion5AndUnknownOnesAreRejected() {
        Associations<RafServiceUserHandler, RafServiceProvider> raf = Associations.raf().bind(4);
        for (int id : new int[] { ParameterName.minReportingCycle.id(), ParameterName.permittedFrameQuality.id(),
                ParameterName.maximumSlduLength.id(), 9999 }) {
            Throwable e = raf.loop.failure(raf.user.getParameter(id));
            assertTrue(e.toString(), e instanceof SleException);
        }
    }

    /**
     * A START asking for a frame quality that is not permitted is rejected; the negative return used to lack its
     * invoke id and result and was dropped (J7).
     */
    @Test
    public void aStartWithAFrameQualityThatIsNotPermittedIsRejected() {
        Associations<RafServiceUserHandler, RafServiceProvider> raf = Associations.raf();
        raf.service.getParameters().setPermittedFrameQuality(EnumSet.of(RequestedFrameQuality.goodFramesOnly));
        raf.bind(2);
        raf.user.setRequestedFrameQuality(RequestedFrameQuality.allFrames);

        raf.loop.failure(raf.user.start());

        RafStartReturn ret = Loopback.decode(raf.loop.lastToUser(), new RafProviderToUserPdu()).getRafStartReturn();
        assertEquals(1, ret.getResult().getNegativeResult().getSpecific().intValue()); // unable to comply
        raf.user.setRequestedFrameQuality(RequestedFrameQuality.goodFramesOnly);
        raf.loop.complete(raf.user.start());
    }

    private static Object value(Associations<RafServiceUserHandler, ?> raf, ParameterName name) {
        SleParameter p = raf.loop.complete(raf.user.getParameter(name.id()));
        assertSame(name, p.getParameterName());
        return p.getParameterValue();
    }
}
