package org.yamcs.jsle.user;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.yamcs.jsle.AuthLevel;
import org.yamcs.jsle.Constants;
import org.yamcs.jsle.Isp1Authentication;
import org.yamcs.jsle.State;

import com.beanit.jasn1.ber.ReverseByteArrayOutputStream;
import com.beanit.jasn1.ber.types.BerInteger;
import com.beanit.jasn1.ber.types.BerNull;

import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuUserToProviderPdu;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuAsyncNotifyInvocation;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuProviderToUserPdu;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuStatusReportInvocation;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuTransferDataReturn;
import ccsds.sle.transfer.service.cltu.structures.BufferSize;
import ccsds.sle.transfer.service.cltu.structures.CltuIdentification;
import ccsds.sle.transfer.service.cltu.structures.DiagnosticCltuTransferData;
import ccsds.sle.transfer.service.common.types.InvokeId;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * Checks the cltu ids reported to the monitor and the cltu id reuse after a rejected CLTU (jsle#17)
 */
public class CltuTransferIdTest {
    static final int UNABLE_TO_STORE = 1;
    static final int OUT_OF_SEQUENCE = 2;

    CltuServiceUserHandler csuh;
    EmbeddedChannel channel;
    List<String> events = new ArrayList<>();

    @Before
    public void setUp() {
        Isp1Authentication auth = new Isp1Authentication("user",
                ByteBufUtil.decodeHexDump("000102030405060708090a0b0c0d0e0f"), "provider",
                ByteBufUtil.decodeHexDump("AB0102030405060708090a0b0c0d0e0f"), "SHA-1");
        csuh = new CltuServiceUserHandler(auth, new SleAttributes("port", "user", "sagr=1.spack=1.cltu=cltu1"));
        csuh.setAuthLevel(AuthLevel.NONE);
        csuh.addMonitor(new RecordingMonitor());
        channel = new EmbeddedChannel(csuh);
    }

    @Test
    public void positiveReturnsReportTheSentId() throws Exception {
        assertEquals(1, csuh.transferCltu(new byte[10]));
        assertEquals(2, csuh.transferCltu(new byte[10]));
        int inv1 = sentInvokeId(1);
        int inv2 = sentInvokeId(2);

        // the provider returns the next expected id
        positiveReturn(inv1, 2);
        positiveReturn(inv2, 3);
        assertEquals(List.of("pos 1", "pos 2"), events);
    }

    @Test
    public void rejectedIdIsReusedAfterTheOutstandingReturns() throws Exception {
        assertEquals(1, csuh.transferCltu(new byte[10]));
        assertEquals(2, csuh.transferCltu(new byte[10]));
        assertEquals(3, csuh.transferCltu(new byte[10]));
        int inv1 = sentInvokeId(1);
        int inv2 = sentInvokeId(2);
        int inv3 = sentInvokeId(3);

        // CLTU 1 is rejected; the provider still expects 1
        negativeReturn(inv1, 1, UNABLE_TO_STORE);
        assertEquals(List.of("neg 1"), events);

        // 2 and 3 are on their way and will be rejected as out of sequence;
        // a CLTU sent now would be rejected as well
        assertTransferRefused();

        negativeReturn(inv2, 1, OUT_OF_SEQUENCE);
        assertTransferRefused();
        negativeReturn(inv3, 1, OUT_OF_SEQUENCE);
        // the monitor gets the id of each rejected CLTU, not the id expected by the provider
        assertEquals(List.of("neg 1", "neg 2", "neg 3"), events);

        // all returns received: the next CLTU gets the id expected by the provider
        assertEquals(1, csuh.transferCltu(new byte[10]));
        int inv4 = sentInvokeId(1);
        positiveReturn(inv4, 2);
        assertEquals("pos 1", events.get(3));

        assertEquals(2, csuh.transferCltu(new byte[10]));
    }

    @Test
    public void singleRejectedCltuIsReusedImmediately() throws Exception {
        assertEquals(1, csuh.transferCltu(new byte[10]));
        positiveReturn(sentInvokeId(1), 2);

        assertEquals(2, csuh.transferCltu(new byte[10]));
        negativeReturn(sentInvokeId(2), 2, UNABLE_TO_STORE);

        assertEquals(2, csuh.transferCltu(new byte[10]));
        assertEquals(List.of("pos 1", "neg 2"), events);
    }

    @Test
    public void cltusSentAfterTheRejectionReturnsDoNotRewindAgain() throws Exception {
        // 1 accepted, 2 rejected while 3 is outstanding
        assertEquals(1, csuh.transferCltu(new byte[10]));
        assertEquals(2, csuh.transferCltu(new byte[10]));
        assertEquals(3, csuh.transferCltu(new byte[10]));
        int inv1 = sentInvokeId(1);
        int inv2 = sentInvokeId(2);
        int inv3 = sentInvokeId(3);

        positiveReturn(inv1, 2);
        negativeReturn(inv2, 2, UNABLE_TO_STORE);
        negativeReturn(inv3, 2, OUT_OF_SEQUENCE);

        assertEquals(2, csuh.transferCltu(new byte[10]));
        positiveReturn(sentInvokeId(2), 3);
        assertEquals(3, csuh.transferCltu(new byte[10]));
        assertEquals(List.of("pos 1", "neg 2", "neg 3", "pos 2"), events);
    }

    private void assertTransferRefused() {
        try {
            csuh.transferCltu(new byte[10]);
            fail("transferCltu should have thrown");
        } catch (IllegalStateException e) {
            assertTrue(e.getMessage().contains("rejected"));
        }
    }

    /**
     * runs the pending send tasks and returns the invoke id of the transfer data invocation with the given cltu id
     */
    private int sentInvokeId(int cltuId) {
        channel.runPendingTasks();
        Object o;
        while ((o = channel.readOutbound()) != null) {
            var ctdi = ((CltuUserToProviderPdu) o).getCltuTransferDataInvocation();
            if (ctdi != null && ctdi.getCltuIdentification().intValue() == cltuId) {
                return ctdi.getInvokeId().intValue();
            }
        }
        throw new AssertionError("no transfer data invocation sent for cltu id " + cltuId);
    }

    private void positiveReturn(int invokeId, int expectedId) throws Exception {
        CltuTransferDataReturn.Result r = new CltuTransferDataReturn.Result();
        r.setPositiveResult(new BerNull());
        sendReturn(invokeId, expectedId, r);
    }

    private void negativeReturn(int invokeId, int expectedId, int diagnostic) throws Exception {
        CltuTransferDataReturn.Result r = new CltuTransferDataReturn.Result();
        DiagnosticCltuTransferData d = new DiagnosticCltuTransferData();
        d.setSpecific(new BerInteger(diagnostic));
        r.setNegativeResult(d);
        sendReturn(invokeId, expectedId, r);
    }

    private void sendReturn(int invokeId, int expectedId, CltuTransferDataReturn.Result r) throws Exception {
        CltuTransferDataReturn ret = new CltuTransferDataReturn();
        ret.setPerformerCredentials(Constants.CREDENTIALS_UNUSED);
        ret.setInvokeId(new InvokeId(invokeId));
        ret.setCltuIdentification(new CltuIdentification(expectedId));
        ret.setCltuBufferAvailable(new BufferSize(1000));
        ret.setResult(r);
        CltuProviderToUserPdu pdu = new CltuProviderToUserPdu();
        pdu.setCltuTransferDataReturn(ret);

        ReverseByteArrayOutputStream os = new ReverseByteArrayOutputStream(1000, true);
        pdu.encode(os);
        channel.writeInbound(Unpooled.wrappedBuffer(os.getArray()));
    }

    class RecordingMonitor implements CltuSleMonitor {
        @Override
        public void onPositiveTransfer(int cltuId) {
            events.add("pos " + cltuId);
        }

        @Override
        public void onNegativeTransfer(int cltuId, DiagnosticCltuTransferData negativeResult) {
            events.add("neg " + cltuId);
        }

        @Override
        public void onCltuStatusReport(CltuStatusReportInvocation cltuStatusReportInvocation) {
        }

        @Override
        public void onAsyncNotify(CltuAsyncNotifyInvocation cltuAsyncNotifyInvocation) {
        }

        @Override
        public void connected() {
        }

        @Override
        public void disconnected() {
        }

        @Override
        public void stateChanged(State newState) {
        }

        @Override
        public void exceptionCaught(Throwable t) {
            throw new AssertionError(t);
        }
    }
}
