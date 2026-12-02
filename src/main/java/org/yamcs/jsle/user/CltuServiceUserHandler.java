package org.yamcs.jsle.user;

import static org.yamcs.jsle.Constants.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.yamcs.jsle.CcsdsTime;
import org.yamcs.jsle.Constants;
import org.yamcs.jsle.Isp1Authentication;
import org.yamcs.jsle.ParameterName;
import org.yamcs.jsle.SleException;
import org.yamcs.jsle.GetParameterVersions;
import org.yamcs.jsle.SleParameter;
import org.yamcs.jsle.State;
import org.yamcs.jsle.StringConverter;
import org.yamcs.jsle.Constants.ApplicationIdentifier;

import com.beanit.jasn1.ber.BerTag;
import com.beanit.jasn1.ber.types.BerOctetString;

import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuGetParameterInvocation;
import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuStartInvocation;
import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuThrowEventInvocation;
import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuTransferDataInvocation;
import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuUserToProviderPdu;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuAsyncNotifyInvocation;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturn;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturnV1To3;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturnV4;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuStartReturn;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuStatusReportInvocation;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuThrowEventReturn;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuTransferDataReturn;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuTransferDataReturn.Result;
import ccsds.sle.transfer.service.cltu.structures.CltuData;
import ccsds.sle.transfer.service.cltu.structures.CltuIdentification;
import ccsds.sle.transfer.service.cltu.structures.CltuParameterName;
import ccsds.sle.transfer.service.cltu.structures.DiagnosticCltuGetParameter;
import ccsds.sle.transfer.service.cltu.structures.DiagnosticCltuThrowEvent;
import ccsds.sle.transfer.service.cltu.structures.EventInvocationId;
import ccsds.sle.transfer.service.common.types.Duration;
import ccsds.sle.transfer.service.common.types.IntPosShort;
import ccsds.sle.transfer.service.common.types.InvokeId;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;

/**
 * Implementation for the
 * CCSDS RECOMMENDED STANDARD FOR SLE FCLTU SERVICE
 * CCSDS 912.1-B-4 August 2016
 * 
 * https://public.ccsds.org/Pubs/912x1b4.pdf
 * 
 * @author nm
 *
 */
public class CltuServiceUserHandler extends AbstractServiceUserHandler {
    private static final InternalLogger logger = InternalLoggerFactory.getInstance(CltuServiceUserHandler.class);
    int eventInvocationId = 0;

    private volatile long cltuBufferAvailable;

    // guards nextCltuId, outstandingTransfers and rewindTo.
    // No monitor is called while holding it (the monitors may hold their own locks while calling transferCltu).
    private final Object cltuIdLock = new Object();
    private int nextCltuId = 1;
    // number of CLTUs passed to transferCltu for which the return has not been received yet
    private int outstandingTransfers = 0;
    // if >=0, a CLTU has been rejected and nextCltuId has to be set back to this value
    // once all the outstanding transfers have been returned
    private int rewindTo = -1;

    // invoke id -> cltu id of the CLTU-TRANSFER-DATA invocations waiting for their return.
    // The return contains the cltu id expected next by the provider, not the id of the CLTU it refers to.
    // Accessed only from the channel event loop.
    private final Map<Integer, Integer> pendingTransfers = new HashMap<>();

    public CltuServiceUserHandler(Isp1Authentication auth, SleAttributes attr) {
        super(auth, attr);
    }

    /**
     * Get the value of an CLTU parameter from the provider
     * 
     * @param parameterId
     *            one of the parameters defined in {@link ParameterName}. Note that not all of them make sense for the
     *            CLTU, see the table 3-11 in the standard to see which ones make sense.
     * @return
     */
    public CompletableFuture<SleParameter> getParameter(int parameterId) {
        CompletableFuture<SleParameter> cf = new CompletableFuture<>();
        channelHandlerContext.executor().execute(() -> sendGetParameter(parameterId, cf));
        return cf;
    }

    public CompletableFuture<SleParameter> getParameter(ParameterName parameterName) {
        return getParameter(parameterName.id());
    }
    /**
     * Transfer a CLTU to the provider requesting immediate transmission
     * 
     * @param cltu
     * @return return the cltu id which is the identification number that will be provided back in the
     *         {@link CltuSleMonitor#onAsyncNotify(CltuAsyncNotifyInvocation)}
     */
    public int transferCltu(byte[] cltu) {
        return transferCltu(cltu, null, null, 0, true);
    }

    /**
     * Transfer a CLTU to the provider
     * 
     * @param cltu
     *            the cltu to be transferred
     * @param earliestTransmissionTime
     *            earliest transmission time. null can be used to request immediate
     *            transmission.
     * @param latestTransmissionTime
     *            latest transmission time. null can be used to impose no limit.
     * 
     * @param delayMicrosec
     * @param produceReport
     *            if set to true, the CLTU provider will send a notification upon completion of the radidation. See
     *            {@link CltuSleMonitor#onAsyncNotify(CltuAsyncNotifyInvocation)}
     * 
     * @return return the cltu id which is the identification number that will be provided back in the
     *         {@link CltuSleMonitor#onAsyncNotify(CltuAsyncNotifyInvocation)},
     *         {@link CltuSleMonitor#onPositiveTransfer(int)} and {@link CltuSleMonitor#onNegativeTransfer}.
     *         <p>
     *         The provider increments the expected cltu id only for the accepted CLTUs (CCSDS 912.1-B-5 3.6.2.5.1),
     *         so after a rejection the id of the rejected CLTU is given to the next CLTU.
     * @throws IllegalStateException
     *             if the channel is not active or if a previous CLTU has been rejected and the returns for the CLTUs
     *             sent after it have not all been received yet. Those CLTUs are rejected by the provider as out of
     *             sequence, and so would be any CLTU sent in the meantime; the transfer is possible again once their
     *             returns have been received.
     */
    public int transferCltu(byte[] cltu, CcsdsTime earliestTransmissionTime,
            CcsdsTime latestTransmissionTime, long delayMicrosec, boolean produceReport) {

        if (!channelHandlerContext.channel().isActive()) {
            throw new IllegalStateException("channel is not active");
        }

        synchronized (cltuIdLock) {
            if (rewindTo >= 0) {
                throw new IllegalStateException("a CLTU has been rejected, waiting for the returns of the "
                        + outstandingTransfers + " CLTU(s) sent after it");
            }
            int id = nextCltuId++;
            outstandingTransfers++;
            // queued while holding the lock such that the CLTUs are sent in the order of their ids
            channelHandlerContext.executor().execute(() -> sendTransferData(cltu, earliestTransmissionTime,
                    latestTransmissionTime, delayMicrosec, produceReport, id));
            return id;
        }
    }

    /**
     * 
     * @param eventIdentifier
     * @param eventQualifier
     * @return
     */
    public CompletableFuture<Void> throwEvent(int eventIdentifier, byte[] eventQualifier) {
        CompletableFuture<Void> cf = new CompletableFuture<>();
        channelHandlerContext.executor().execute(() -> sendThrowEvent(eventIdentifier, eventQualifier, cf));
        return cf;
    }

    /**
     * Add a monitor to be notified when events happen.
     * 
     * @param monitor
     */
    public void addMonitor(CltuSleMonitor monitor) {
        monitors.add(monitor);
    }

    public void removeMonitor(CltuSleMonitor monitor) {
        monitors.remove(monitor);
    }

    protected void processData(BerTag berTag, InputStream is) throws IOException {
        if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 11)) {
            CltuTransferDataReturn cltuTransferDataReturn = new CltuTransferDataReturn();
            cltuTransferDataReturn.decode(is, false);
            processTransferDataReturn(cltuTransferDataReturn);
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 1)) {
            CltuStartReturn cltuStartReturn = new CltuStartReturn();
            cltuStartReturn.decode(is, false);
            processStartReturn(cltuStartReturn);
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 7)) {
            processGetParameterReturn(decodeGetParameterReturn(is, sleVersion));
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 9)) {
            CltuThrowEventReturn cltuThrowEventReturn = new CltuThrowEventReturn();
            cltuThrowEventReturn.decode(is, false);
            processThrowEventReturn(cltuThrowEventReturn);
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 12)) {
            CltuAsyncNotifyInvocation cltuAsyncNotifyInvocation = new CltuAsyncNotifyInvocation();
            cltuAsyncNotifyInvocation.decode(is, false);
            processAsyncNotifyInvocation(cltuAsyncNotifyInvocation);
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 13)) {
            CltuStatusReportInvocation cltuStatusReportInvocation = new CltuStatusReportInvocation();
            cltuStatusReportInvocation.decode(is, false);
            processStatusReportInvocation(cltuStatusReportInvocation);
        } else {
            logger.warn("Unexpected state berTag: {} ", berTag);
            throw new IllegalStateException("Unexpected message berTag: "+berTag);
        }
    }

    private void sendTransferData(byte[] cltu, CcsdsTime earliestTransmissionTime,
            CcsdsTime latestTransmissionTime, long delayMicrosec, boolean produceReport, int cltuId) {
        CltuUserToProviderPdu cutp = new CltuUserToProviderPdu();

        CltuTransferDataInvocation ctdi = new CltuTransferDataInvocation();
        InvokeId invokeId = getInvokeId();
        ctdi.setInvokeId(invokeId);
        pendingTransfers.put(invokeId.intValue(), cltuId);

        ctdi.setCltuIdentification(new CltuIdentification(cltuId));
        ctdi.setEarliestTransmissionTime(CcsdsTime.toSleConditional(earliestTransmissionTime, sleVersion));
        ctdi.setLatestTransmissionTime(CcsdsTime.toSleConditional(latestTransmissionTime, sleVersion));
        ctdi.setDelayTime(new Duration(delayMicrosec));
        ctdi.setSlduRadiationNotification(produceReport ? SLDU_NOTIFICATION_TRUE : SLDU_NOTIFICATION_FALSE);
        ctdi.setCltuData(new CltuData(cltu));
        cutp.setCltuTransferDataInvocation(ctdi);

        ctdi.setInvokerCredentials(getNonBindCredentials());
        channelHandlerContext.writeAndFlush(cutp);
    }

    private void processTransferDataReturn(CltuTransferDataReturn cltuTransferDataReturn) {
        verifyNonBindCredentials(cltuTransferDataReturn.getPerformerCredentials());

        if (logger.isTraceEnabled()) {
            logger.trace("Received CltuTransferDataReturn {}", cltuTransferDataReturn);
        }
        this.cltuBufferAvailable = cltuTransferDataReturn.getCltuBufferAvailable().longValue();

        // the cltu id expected next by the provider (CCSDS 912.1-B-5 3.6.2.5.2)
        int expectedId = cltuTransferDataReturn.getCltuIdentification().intValue();
        Integer sentId = pendingTransfers.remove(cltuTransferDataReturn.getInvokeId().intValue());

        Result r = cltuTransferDataReturn.getResult();
        if (sentId == null) {
            logger.warn("Received CLTU transfer data return for unknown invoke id {}",
                    cltuTransferDataReturn.getInvokeId());
        } else {
            synchronized (cltuIdLock) {
                outstandingTransfers--;
                // The provider increments its expected id only for the accepted CLTUs (3.6.2.5.1), so after a
                // rejection the rejected id has to be sent again, otherwise all the following CLTUs are rejected as
                // out of sequence until the next START.
                // The CLTUs already sent after the rejected one are rejected as out of sequence (with an id different
                // from the expected one). We wait for their returns before going back, otherwise their ids would be
                // given to new CLTUs while still in use, and the user could not tell the two apart.
                if (r.getNegativeResult() != null && sentId == expectedId) {
                    logger.debug("CLTU {} rejected, its id will be reused", sentId);
                    rewindTo = expectedId;
                }
                if (rewindTo >= 0 && outstandingTransfers == 0) {
                    nextCltuId = rewindTo;
                    rewindTo = -1;
                }
            }
        }

        if (r.getPositiveResult() != null) {
            int cltuId = sentId != null ? sentId : expectedId - 1;
            monitors.forEach(m -> ((CltuSleMonitor) m).onPositiveTransfer(cltuId));
        } else if (r.getNegativeResult() != null) {
            int cltuId = sentId != null ? sentId : expectedId;
            monitors.forEach(m -> ((CltuSleMonitor) m).onNegativeTransfer(cltuId, r.getNegativeResult()));
        } else {
            logger.error("Received CLTRU transfer data return withotu positive or negative result {}",
                    cltuTransferDataReturn);
        }
    }

    private void sendThrowEvent(int eventIdentifier, byte[] eventQualifier, CompletableFuture<Void> cf) {
        CltuUserToProviderPdu cutp = new CltuUserToProviderPdu();

        CltuThrowEventInvocation ctei = new CltuThrowEventInvocation();
        ctei.setInvokeId(getInvokeId(cf));
        ctei.setInvokerCredentials(getNonBindCredentials());
        ctei.setEventIdentifier(new IntPosShort(eventIdentifier));
        ctei.setEventInvocationIdentification(new EventInvocationId(eventInvocationId++));
        ctei.setEventQualifier(new BerOctetString(eventQualifier));
        cutp.setCltuThrowEventInvocation(ctei);

        channelHandlerContext.writeAndFlush(cutp);
    }

    private void processThrowEventReturn(CltuThrowEventReturn cltuThrowEventReturn) {
        verifyNonBindCredentials(cltuThrowEventReturn.getPerformerCredentials());

        CompletableFuture<Void> cf = getFuture(cltuThrowEventReturn.getInvokeId());
        CltuThrowEventReturn.Result r = cltuThrowEventReturn.getResult();
        if (r.getNegativeResult() != null) {
            DiagnosticCltuThrowEvent dcte = r.getNegativeResult();
            String err;
            if (dcte.getCommon() != null) {
                err = Constants.getCommonDiagnostic(dcte.getCommon().intValue());
            } else {
                err = Constants.getEnumName(dcte.getSpecific().intValue(), Constants.CltuThrowEventDiagnostics.values());
            }
            cf.completeExceptionally(new SleException(err));
        } else {
            cf.complete(null);
        }

    }

    private void sendGetParameter(int parameterId, CompletableFuture<SleParameter> cf) {
        CltuUserToProviderPdu cutp = new CltuUserToProviderPdu();

        CltuGetParameterInvocation cgpi = new CltuGetParameterInvocation();
        cgpi.setInvokeId(getInvokeId(cf));
        cgpi.setInvokerCredentials(getNonBindCredentials());
        cgpi.setCltuParameter(new CltuParameterName(parameterId));
        cutp.setCltuGetParameterInvocation(cgpi);
        channelHandlerContext.writeAndFlush(cutp);
    }

    /**
     * Decodes a GET-PARAMETER return (after its tag) with the result CHOICE of the given version; the result is given
     * as in version 5.
     */
    static CltuGetParameterReturn decodeGetParameterReturn(InputStream is, int version) throws IOException {
        CltuGetParameterReturn ret = new CltuGetParameterReturn();
        if (version >= 5) {
            ret.decode(is, false);
            return ret;
        }
        CltuGetParameterReturn.Result r = new CltuGetParameterReturn.Result();
        if (version == 4) {
            CltuGetParameterReturnV4 old = new CltuGetParameterReturnV4();
            old.decode(is, false);
            ret.setPerformerCredentials(old.getPerformerCredentials());
            ret.setInvokeId(old.getInvokeId());
            if (old.getResult().getPositiveResult() != null) {
                r.setPositiveResult(GetParameterVersions.fromV4(old.getResult().getPositiveResult()));
            } else {
                r.setNegativeResult(old.getResult().getNegativeResult());
            }
        } else {
            CltuGetParameterReturnV1To3 old = new CltuGetParameterReturnV1To3();
            old.decode(is, false);
            ret.setPerformerCredentials(old.getPerformerCredentials());
            ret.setInvokeId(old.getInvokeId());
            if (old.getResult().getPositiveResult() != null) {
                r.setPositiveResult(GetParameterVersions.fromV1To3(old.getResult().getPositiveResult()));
            } else {
                r.setNegativeResult(old.getResult().getNegativeResult());
            }
        }
        ret.setResult(r);
        return ret;
    }

    private void processGetParameterReturn(CltuGetParameterReturn cltuGetParameterReturn) {
        verifyNonBindCredentials(cltuGetParameterReturn.getPerformerCredentials());

        CompletableFuture<SleParameter> cf = getFuture(cltuGetParameterReturn.getInvokeId());
        CltuGetParameterReturn.Result r = cltuGetParameterReturn.getResult();
        if (r.getNegativeResult() != null) {
            cf.completeExceptionally(
                    new SleException("Error getting parameter value: " + toString(r.getNegativeResult())));
        } else {
            cf.complete(new SleParameter(r.getPositiveResult()));
        }
    }

    private void processAsyncNotifyInvocation(CltuAsyncNotifyInvocation cltuAsyncNotifyInvocation) {
        verifyNonBindCredentials(cltuAsyncNotifyInvocation.getInvokerCredentials());
        if (logger.isTraceEnabled()) {
            logger.trace("Received CltuAsyncNotifyInvocation {}", cltuAsyncNotifyInvocation);
        }
        monitors.forEach(m -> ((CltuSleMonitor) m).onAsyncNotify(cltuAsyncNotifyInvocation));
    }
    /**
     * Request that the SLE service provider starts sending data
     * 
     * @return
     */
    public CompletableFuture<Void> start() {
        CompletableFuture<Void> cf = new CompletableFuture<>();
        channelHandlerContext.executor().execute(() -> sendStart(cf));
        return cf;
    }
    

    protected void sendStart(CompletableFuture<Void> cf) {
        if (state != State.READY) {
            cf.completeExceptionally(new SleException("Cannot call start while in state " + state));
            return;
        }
        
        changeState(State.STARTING);
        this.startingCf = cf;

        CltuUserToProviderPdu cutp = new CltuUserToProviderPdu();

        CltuStartInvocation csi = new CltuStartInvocation();
        synchronized (cltuIdLock) {
            // START sets the id expected by the provider, no need to go back anymore
            rewindTo = -1;
            csi.setFirstCltuIdentification(new CltuIdentification(nextCltuId));
        }
        csi.setInvokeId(new InvokeId(1));
        csi.setInvokerCredentials(getNonBindCredentials());

        cutp.setCltuStartInvocation(csi);
        logger.debug("Sending start request {}", cutp);
        channelHandlerContext.writeAndFlush(cutp);
    }

    private void processStartReturn(CltuStartReturn cltuStartReturn) {
        verifyNonBindCredentials(cltuStartReturn.getPerformerCredentials());

        if (state != State.STARTING) {
            peerAbort();
            return;
        }
        ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuStartReturn.Result r = cltuStartReturn.getResult();
        if (r.getNegativeResult() != null) {
            logger.warn("Received negative response to start request: {}", r.getNegativeResult());
            changeState(State.READY);
            startingCf.completeExceptionally(new SleException("received negative result to start request: "+StringConverter.toString(r.getNegativeResult())));
        } else {
            changeState(State.ACTIVE);
            startingCf.complete(null);
        }
    }

    private void processStatusReportInvocation(CltuStatusReportInvocation cltuStatusReportInvocation) {
        verifyNonBindCredentials(cltuStatusReportInvocation.getInvokerCredentials());

        if (logger.isTraceEnabled()) {
            logger.trace("Received CltuStatusReport {}", cltuStatusReportInvocation);
        }
        monitors.forEach(m -> ((CltuSleMonitor) m).onCltuStatusReport(cltuStatusReportInvocation));
    }

    public long getCltuBufferAvailable() {
        return cltuBufferAvailable;
    }


    @Override
    protected ApplicationIdentifier getApplicationIdentifier() {
        return Constants.ApplicationIdentifier.fwdCltu;
    }

    private String toString(DiagnosticCltuGetParameter diagnostic) {
        if (diagnostic.getCommon() != null) {
            return Constants.getCommonDiagnostic(diagnostic.getCommon().intValue());
        } else {
            int x = diagnostic.getSpecific().intValue();
            return (x == 0) ? "unknown parameter" : "unknown(" + x + ")";
        }
    }

    @Override
    protected void changeState(State newState) {
        if (newState == State.READY) {
            eventInvocationId = 0;
        }
        super.changeState(newState);
    }
}
