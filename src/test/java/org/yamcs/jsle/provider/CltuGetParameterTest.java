package org.yamcs.jsle.provider;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.EnumSet;
import java.util.Set;

import org.junit.Test;
import org.yamcs.jsle.Constants.DeliveryMode;
import org.yamcs.jsle.GVCID;
import org.yamcs.jsle.ParameterName;
import org.yamcs.jsle.SleException;
import org.yamcs.jsle.SleParameter;
import org.yamcs.jsle.test.Associations;
import org.yamcs.jsle.test.Loopback;
import org.yamcs.jsle.user.CltuServiceUserHandler;

import com.beanit.jasn1.ber.types.BerInteger;

import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturnPduV1To3;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturnPduV4;
import ccsds.sle.transfer.service.cltu.structures.ClcwGvcId;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameterV1To3;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameterV4;

/**
 * CLTU GET-PARAMETER between a jsle user and a jsle provider, both checking ISP1 credentials.
 */
public class CltuGetParameterTest {
    /** the CLTU parameters of versions 1 to 4 */
    static final Set<ParameterName> CLTU_PARAMETERS = EnumSet.of(ParameterName.acquisitionSequenceLength,
            ParameterName.bitLockRequired, ParameterName.clcwGlobalVcId, ParameterName.clcwPhysicalChannel,
            ParameterName.deliveryMode, ParameterName.expectedEventInvocationIdentification,
            ParameterName.expectedSlduIdentification, ParameterName.maximumSlduLength, ParameterName.minimumDelayTime,
            ParameterName.modulationFrequency, ParameterName.modulationIndex, ParameterName.notificationMode,
            ParameterName.plop1IdleSequenceLength, ParameterName.plopInEffect, ParameterName.protocolAbortMode,
            ParameterName.reportingCycle, ParameterName.returnTimeoutPeriod, ParameterName.rfAvailableRequired,
            ParameterName.subcarrierToBitRateRatio);

    /**
     * J5: most parameters were 0 (maximum SLDU length, modulation index, return timeout...), outside their ranges, so
     * a user that checks the return rejected it; the expected event invocation identification never moved.
     */
    @Test
    public void everyParameterHasAValueInItsRange() {
        for (int version = 2; version <= 4; version++) {
            Associations<CltuServiceUserHandler, CltuServiceProvider> cltu = Associations.cltu().bind(version);

            assertEquals(16, value(cltu, ParameterName.acquisitionSequenceLength));
            assertEquals("no", value(cltu, ParameterName.bitLockRequired));
            assertSame(DeliveryMode.fwdOnline, value(cltu, ParameterName.deliveryMode));
            assertEquals(0, value(cltu, ParameterName.expectedSlduIdentification));
            assertEquals(0, value(cltu, ParameterName.expectedEventInvocationIdentification));
            assertEquals(4096, value(cltu, ParameterName.maximumSlduLength));
            assertEquals(0L, value(cltu, ParameterName.minimumDelayTime));
            assertEquals(160000, ((BerInteger) value(cltu, ParameterName.modulationFrequency)).intValue());
            assertEquals(1000, value(cltu, ParameterName.modulationIndex));
            assertEquals(1, value(cltu, ParameterName.notificationMode)); // immediate
            assertEquals(0, value(cltu, ParameterName.plop1IdleSequenceLength));
            assertEquals("PLOP-1", value(cltu, ParameterName.plopInEffect));
            assertEquals(0, value(cltu, ParameterName.protocolAbortMode));
            assertNull(value(cltu, ParameterName.reportingCycle));
            assertEquals(30, ((BerInteger) value(cltu, ParameterName.returnTimeoutPeriod)).intValue());
            assertEquals(1, value(cltu, ParameterName.rfAvailableRequired)); // no
            assertEquals(8, value(cltu, ParameterName.subcarrierToBitRateRatio));

            cltu.loop.complete(cltu.user.throwEvent(3, new byte[] { 1 }));
            cltu.loop.complete(cltu.user.throwEvent(3, new byte[] { 2 }));
            cltu.loop.complete(cltu.user.schedulePeriodicStatusReport(20));
            assertEquals(2, value(cltu, ParameterName.expectedEventInvocationIdentification));
            assertEquals(20, value(cltu, ParameterName.reportingCycle));
        }
    }

    @Test
    public void theServiceInstanceConfigurationIsReported() {
        Associations<CltuServiceUserHandler, CltuServiceProvider> cltu = Associations.cltu();
        CltuParameters p = cltu.service.getParameters();
        p.setMaximumCltuLength(1024);
        p.setBitLockRequired(true);
        p.setClcwGlobalVcId(new GVCID(0, 42, 7));
        cltu.service.setMinimumDelayTime(500);
        cltu.service.setProtocolAbortMode(CltuServiceProvider.PROTOCOL_ABORT_MODE_CONTINUE);
        cltu.bind(4);

        assertEquals(1024, value(cltu, ParameterName.maximumSlduLength));
        assertEquals("yes", value(cltu, ParameterName.bitLockRequired));
        assertEquals(500L, value(cltu, ParameterName.minimumDelayTime));
        assertEquals(1, value(cltu, ParameterName.protocolAbortMode));
        ClcwGvcId gvcid = (ClcwGvcId) value(cltu, ParameterName.clcwGlobalVcId);
        assertEquals(42, gvcid.getCongigured().getSpacecraftId().intValue());
        assertEquals(7, gvcid.getCongigured().getVcId().getVirtualChannel().intValue());
    }

    /**
     * Versions 1 to 4 have no 'not configured' for the CLCW parameters, and no min-reporting-cycle.
     */
    @Test
    public void whatAVersionCannotExpressIsRejected() {
        for (int version = 2; version <= 4; version++) {
            Associations<CltuServiceUserHandler, CltuServiceProvider> cltu = Associations.cltu().bind(version);
            for (ParameterName name : new ParameterName[] { ParameterName.clcwGlobalVcId,
                    ParameterName.clcwPhysicalChannel, ParameterName.minReportingCycle, ParameterName.latencyLimit }) {
                Throwable e = cltu.loop.failure(cltu.user.getParameter(name));
                assertTrue(e.toString(), e instanceof SleException);
            }
        }
    }

    /**
     * J2: the returns were encoded with the version 5 CHOICE in every version; versions 1 to 3 number the
     * alternatives differently, version 4 has other types for the CLCW parameters. Decoded here with the types of the
     * version, as a user of that version (the ESA SLE API) decodes them.
     */
    @Test
    public void theResultCarriesTheChoiceOfTheVersion() {
        for (int version = 2; version <= 3; version++) {
            Associations<CltuServiceUserHandler, CltuServiceProvider> cltu = Associations.cltu();
            cltu.service.getParameters().setClcwPhysicalChannel("S-band 1");
            cltu.bind(version);
            for (ParameterName name : CLTU_PARAMETERS) {
                if (name == ParameterName.clcwGlobalVcId) {
                    continue; // not configured
                }
                value(cltu, name);
                CltuGetParameterV1To3 result = Loopback.decode(cltu.loop.lastToUser(),
                        new CltuGetParameterReturnPduV1To3()).getResult().getPositiveResult();
                assertNotNull(name.name(), result);
                if (name == ParameterName.bitLockRequired) {
                    assertNotNull(result.getParBitLockRequired()); // [0] in versions 1 to 3, [1] from 4
                    assertEquals((byte) 0xa0, alternativeTag(cltu.loop.lastToUser()));
                }
                if (name == ParameterName.maximumSlduLength) {
                    assertEquals(4096, result.getParMaximumCltuLength().getParameterValue().intValue());
                    assertEquals((byte) 0xa5, alternativeTag(cltu.loop.lastToUser())); // [5], [7] from 4
                }
                if (name == ParameterName.clcwPhysicalChannel) {
                    assertEquals("S-band 1", result.getParClcwPhysicalChannel().getParameterValue().toString());
                }
            }
        }

        Associations<CltuServiceUserHandler, CltuServiceProvider> cltu = Associations.cltu();
        cltu.service.getParameters().setClcwGlobalVcId(new GVCID(0, 42, -1));
        cltu.bind(4);
        for (ParameterName name : CLTU_PARAMETERS) {
            if (name == ParameterName.clcwPhysicalChannel) {
                continue; // not configured
            }
            value(cltu, name);
            CltuGetParameterV4 result = Loopback.decode(cltu.loop.lastToUser(), new CltuGetParameterReturnPduV4())
                    .getResult().getPositiveResult();
            assertNotNull(name.name(), result);
            if (name == ParameterName.clcwGlobalVcId) {
                // a GvcId, not the CHOICE of version 5
                assertNotNull(result.getParGlobalVcid().getParameterValue().getVcId().getMasterChannel());
            }
            if (name == ParameterName.bitLockRequired) {
                assertEquals((byte) 0xa1, alternativeTag(cltu.loop.lastToUser()));
            }
        }
    }

    private static Object value(Associations<CltuServiceUserHandler, ?> cltu, ParameterName name) {
        SleParameter p = cltu.loop.complete(cltu.user.getParameter(name));
        assertSame(name, p.getParameterName());
        return p.getParameterValue();
    }

    /**
     * The tag of the alternative in the positive result: [7] { credentials, invoke id, [0] { alternative ...
     */
    private static byte alternativeTag(byte[] pdu) {
        int[] pos = { 0 };
        assertEquals((byte) 0xa7, pdu[0]);
        enter(pdu, pos); // [7]
        skip(pdu, pos); // performer credentials
        skip(pdu, pos); // invoke id
        assertEquals((byte) 0xa0, pdu[pos[0]]); // positive result
        enter(pdu, pos);
        return pdu[pos[0]];
    }

    // moves past the tag and the length of a constructed encoding, to its first component
    private static void enter(byte[] b, int[] pos) {
        pos[0]++; // single octet tags only
        int first = b[pos[0]++] & 0xff;
        if (first > 0x80) {
            pos[0] += first - 0x80;
        }
    }

    // moves past a whole encoding
    private static void skip(byte[] b, int[] pos) {
        pos[0]++;
        int first = b[pos[0]++] & 0xff;
        int length = first;
        if (first > 0x80) {
            length = 0;
            for (int i = 0; i < first - 0x80; i++) {
                length = (length << 8) | (b[pos[0]++] & 0xff);
            }
        }
        pos[0] += length;
    }
}
