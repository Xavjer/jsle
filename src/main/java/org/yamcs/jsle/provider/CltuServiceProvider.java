package org.yamcs.jsle.provider;

import static org.yamcs.jsle.Constants.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.yamcs.jsle.CcsdsTime;
import org.yamcs.jsle.GetParameterVersions;
import org.yamcs.jsle.State;
import org.yamcs.jsle.provider.FrameSink.UplinkResult;

import com.beanit.jasn1.ber.BerTag;
import com.beanit.jasn1.ber.types.BerType;
import com.beanit.jasn1.ber.types.BerInteger;

import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuGetParameterInvocation;
import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuStartInvocation;
import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuThrowEventInvocation;
import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuTransferDataInvocation;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuAsyncNotifyInvocation;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturn;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturnPduV1To3;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturnPduV4;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturnV1To3;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturnV4;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameterV1To3;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameterV4;
import ccsds.sle.transfer.service.cltu.structures.DiagnosticCltuGetParameter;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuProviderToUserPdu;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuStartReturn;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuStatusReportInvocation;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuThrowEventReturn;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuTransferDataReturn;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuTransferDataReturn.Result;
import ccsds.sle.transfer.service.cltu.structures.BufferSize;
import ccsds.sle.transfer.service.cltu.structures.CltuIdentification;
import ccsds.sle.transfer.service.cltu.structures.CltuLastOk;
import ccsds.sle.transfer.service.cltu.structures.CltuLastProcessed;
import ccsds.sle.transfer.service.cltu.structures.CltuLastProcessed.CltuProcessed;
import ccsds.sle.transfer.service.cltu.structures.CltuNotification;
import ccsds.sle.transfer.service.cltu.structures.CltuStatus;
import ccsds.sle.transfer.service.cltu.structures.DiagnosticCltuStart;
import ccsds.sle.transfer.service.cltu.structures.DiagnosticCltuThrowEvent;
import ccsds.sle.transfer.service.cltu.structures.DiagnosticCltuTransferData;
import ccsds.sle.transfer.service.cltu.structures.NumberOfCltusProcessed;
import ccsds.sle.transfer.service.cltu.structures.NumberOfCltusRadiated;
import ccsds.sle.transfer.service.cltu.structures.NumberOfCltusReceived;
import ccsds.sle.transfer.service.cltu.structures.ProductionStatus;
import ccsds.sle.transfer.service.common.pdus.SleAcknowledgement;
import ccsds.sle.transfer.service.common.pdus.SleStopInvocation;
import ccsds.sle.transfer.service.common.types.Diagnostics;
import ccsds.sle.transfer.service.common.types.InvokeId;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;

/**
 * Implementation for the
 * CCSDS RECOMMENDED STANDARD FOR SLE FCLTU SERVICE
 * CCSDS 912.1-B-4 August 2016
 * <p>
 * https://public.ccsds.org/Pubs/912x1b4.pdf
 * 
 * <p>
 * 
 * This class implements queueing for CLTUs and it relies on a {@link FrameSink} to uplink the CLTUs one by one.
 * 
 * <p>
 * Due to the java 8 limitations the uplink of the timed CLTUs (those with a defined earliestTransmissionTime) is not
 * very precise - with the current implementation it will be probably sent 1-2 milliseconds later than the time
 * specified.
 * If better precision is required, this has to be changed to send the CLTU a few milliseconds in
 * advance together with the time and the {@link FrameSink} should take care of the exact transmission start.
 * <p>
 * In any case the {@link FrameSink} has to return the time when the CLTU has been eventually radiated.
 * 
 */
public class CltuServiceProvider implements SleService {
    private static final InternalLogger logger = InternalLoggerFactory.getInstance(CltuServiceProvider.class);

    FrameSink cltuUplinker;
    private final CltuServiceState cltuStatusReport = new CltuServiceState();

    // accessed from the netty thread (adding, discarding) and from the queue runner (polling)
    PriorityBlockingQueue<TimedQueuedCltu> timedCltus = new PriorityBlockingQueue<TimedQueuedCltu>();
    BlockingQueue<QueuedCltu> cltus = new LinkedBlockingQueue<QueuedCltu>();
    private long minimumDelayTimeMicrosec;
    private final CltuParameters cltuParameters = new CltuParameters();

    int expectedCltuId;
    // the event invocation identification of the last accepted CLTU-THROW-EVENT + 1
    private long expectedEventInvocationId;

    private final CltuParameters.ServiceState serviceState = new CltuParameters.ServiceState() {
        @Override
        public long expectedCltuId() {
            return expectedCltuId;
        }

        @Override
        public long expectedEventInvocationId() {
            return expectedEventInvocationId;
        }

        @Override
        public int protocolAbortMode() {
            return protocolAbortMode;
        }

        @Override
        public long minimumDelayTimeMicrosec() {
            return minimumDelayTimeMicrosec;
        }
    };
    volatile State state;

    // set after 'sldu expired', 'production interrupted' or 'production halted'; further CLTU-TRANSFER-DATA
    // invocations are rejected with 'unable to process' until the next CLTU-STOP (CCSDS 912.1-B-5 3.7.2.3)
    private volatile boolean blocked;

    // 0 = abort (buffered CLTUs discarded on protocol abort), 1 = continue (CCSDS 912.1-B-5 4.1.5.3)
    private int protocolAbortMode = 0;

    public static final int PROTOCOL_ABORT_MODE_ABORT = 0;
    public static final int PROTOCOL_ABORT_MODE_CONTINUE = 1;

    final static QueuedCltu SIGNAL_TQC = new QueuedCltu();
    SleProvider sleProvider;

    Thread queueRunner;
    int sleVersion;

    public CltuServiceProvider(FrameSink frameSink) {
        this.cltuUplinker = frameSink;
    }

    /**
     * Sets the size in octets of the CLTU buffer (default 1 MiB). CLTUs that do not fit in the remaining space are
     * rejected with 'unable to store'.
     */
    public void setBufferSize(long bufferSize) {
        synchronized (cltuStatusReport) {
            cltuStatusReport.cltuBufferAvailable = bufferSize;
        }
    }

    /**
     * Sets the protocol-abort-mode: {@link #PROTOCOL_ABORT_MODE_ABORT} (default) or
     * {@link #PROTOCOL_ABORT_MODE_CONTINUE}.
     */
    public void setProtocolAbortMode(int protocolAbortMode) {
        this.protocolAbortMode = protocolAbortMode;
    }

    @Override
    public void init(SleProvider server) {
        this.sleProvider = server;
        this.sleVersion = server.getVersionNumber();
        this.state = State.READY;
        this.expectedEventInvocationId = 0;
    }

    @Override
    public void processData(BerTag berTag, InputStream is) throws IOException {
        if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 10)) {
            CltuTransferDataInvocation cltuTransferDataInvocation = new CltuTransferDataInvocation();
            cltuTransferDataInvocation.decode(is, false);
            processTransferDataInvocation(cltuTransferDataInvocation);
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 0)) {
            CltuStartInvocation cltuStartInvocation = new CltuStartInvocation();
            cltuStartInvocation.decode(is, false);
            processStartInvocation(cltuStartInvocation);
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 6)) {
            CltuGetParameterInvocation cltuGetParameterInvocation = new CltuGetParameterInvocation();
            cltuGetParameterInvocation.decode(is, false);
            processGetParameterInvocation(cltuGetParameterInvocation);
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 8)) {
            CltuThrowEventInvocation cltuThrowEventInvocation = new CltuThrowEventInvocation();
            cltuThrowEventInvocation.decode(is, false);
            processThrowEventInvocation(cltuThrowEventInvocation);
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 2)) {
            SleStopInvocation sleStopInvocation = new SleStopInvocation();
            sleStopInvocation.decode(is, false);
            processSleStopInvocation(sleStopInvocation);
        } else {
            logger.warn("Unexpected berTag: {} ", berTag);
            throw new IllegalStateException("Unexpected berTag: " + berTag);
        }
    }

    private void processStartInvocation(CltuStartInvocation cltuStartInvocation) {
        logger.debug("Received CltuStartInvocation {}", cltuStartInvocation);
        if (state != State.READY) {
            logger.warn("wrong state {} for start invocation", state);
            sendNegativeStartReturn(cltuStartInvocation.getInvokeId(), 1);
            return;
        }
        int x = cltuUplinker.start(this);
        if (x > 0) {
            logger.warn("Cltu uplinker returned error {}", x);
            sendNegativeStartReturn(cltuStartInvocation.getInvokeId(), 1);
            return;
        }

        state = State.ACTIVE;
        blocked = false;
        cltuStatusReport.prodStatus = CltuProductionStatus.operational;
        CltuStartReturn.Result.PositiveResult pr = new CltuStartReturn.Result.PositiveResult();
        pr.setStartRadiationTime(CcsdsTime.toSle(CcsdsTime.now(), sleVersion));
        pr.setStopRadiationTime(COND_TIME_UNDEFINED);

        CltuStartReturn.Result r = new CltuStartReturn.Result();
        r.setPositiveResult(pr);
        expectedCltuId = cltuStartInvocation.getFirstCltuIdentification().intValue();
        queueRunner = new Thread(() -> runUplinkQueue());
        queueRunner.start();

        CltuStartReturn csr = new CltuStartReturn();
        csr.setResult(r);
        csr.setInvokeId(cltuStartInvocation.getInvokeId());
        csr.setPerformerCredentials(sleProvider.getNonBindCredentials());

        logger.debug("Sending CltuStartReturn {}", csr);
        CltuProviderToUserPdu cptu = new CltuProviderToUserPdu();
        cptu.setCltuStartReturn(csr);
        sleProvider.sendMessage(cptu);
    }

    private void sendNegativeStartReturn(InvokeId invokeId, int diagnostic) {
        DiagnosticCltuStart dcs = new DiagnosticCltuStart();
        dcs.setSpecific(new BerInteger(diagnostic));

        CltuStartReturn.Result r = new CltuStartReturn.Result();
        r.setNegativeResult(dcs);
        CltuStartReturn csr = new CltuStartReturn();
        csr.setResult(r);
        csr.setInvokeId(invokeId);
        csr.setPerformerCredentials(sleProvider.getNonBindCredentials());

        CltuProviderToUserPdu cptu = new CltuProviderToUserPdu();
        cptu.setCltuStartReturn(csr);
        sleProvider.sendMessage(cptu);
    }

    private void processTransferDataInvocation(CltuTransferDataInvocation cltuTransferDataInvocation) {
        logger.debug("Received CltuTransferDataInvocation {}", cltuTransferDataInvocation);
        sleProvider.verifyNonBindCredentials(cltuTransferDataInvocation.getInvokerCredentials());
        CcsdsTime ett = CcsdsTime.fromSle(cltuTransferDataInvocation.getEarliestTransmissionTime());
        QueuedCltu qc = (ett == null) ? new QueuedCltu() : new TimedQueuedCltu(ett);
        CcsdsTime now = CcsdsTime.now();
        cltuStatusReport.numCltuReceived++;

        int result = -1;

        qc.cltuId = cltuTransferDataInvocation.getCltuIdentification().intValue();
        qc.latestTransmissionTime = CcsdsTime.fromSle(cltuTransferDataInvocation.getLatestTransmissionTime());
        qc.delayTimeMicrosec = cltuTransferDataInvocation.getDelayTime().longValue();
        // SlduStatusNotification: produceNotification (0), doNotProduceNotification (1)
        qc.report = cltuTransferDataInvocation.getSlduRadiationNotification().intValue() == 0;
        qc.cltuData = cltuTransferDataInvocation.getCltuData().value;
        qc.queued = now;

        if (blocked || cltuStatusReport.prodStatus != CltuProductionStatus.operational) {
            result = 0; // unable to process (3.6.2.13.1 b)
        } else if (qc.latestTransmissionTime != null && qc.latestTransmissionTime.compareTo(now) < 0) {
            result = 5;// late sdlu
        } else if (ett != null && qc.latestTransmissionTime != null && ett.compareTo(qc.latestTransmissionTime) > 0) {
            result = 3; // inconsistentTimeRange
        } else if (qc.delayTimeMicrosec < minimumDelayTimeMicrosec) {
            result = 6;// invalid delay time
        } else if (qc.cltuId != expectedCltuId) {
            result = 2; // out of seq
        } else if (!reserveBuffer(qc.cltuData.length)) {
            result = 1; // unable to store
        }

        CltuTransferDataReturn ctdr = new CltuTransferDataReturn();
        ctdr.setPerformerCredentials(sleProvider.getNonBindCredentials());
        ctdr.setInvokeId(cltuTransferDataInvocation.getInvokeId());
        ctdr.setCltuBufferAvailable(new BufferSize(getBufferAvailable()));

        Result r = new Result();
        if (result < 0) {// ok
            r.setPositiveResult(BER_NULL);
            if (qc instanceof TimedQueuedCltu) {
                timedCltus.add((TimedQueuedCltu) qc);
                cltus.add(SIGNAL_TQC); // to wake up the thread
            } else {
                cltus.add(qc);
            }
            ++expectedCltuId;
        } else {
            logger.debug("Rejecting CLTU {} (expected {}) with diagnostic {}", qc.cltuId, expectedCltuId, result);
            DiagnosticCltuTransferData d = new DiagnosticCltuTransferData();
            d.setSpecific(new BerInteger(result));
            r.setNegativeResult(d);
        }
        ctdr.setCltuIdentification(new CltuIdentification(expectedCltuId));
        ctdr.setResult(r);
        logger.debug("Sending CltuTransferDataReturn {}", ctdr);
        CltuProviderToUserPdu cptu = new CltuProviderToUserPdu();
        cptu.setCltuTransferDataReturn(ctdr);
        sleProvider.sendMessage(cptu);
    }

    protected void processSleStopInvocation(SleStopInvocation sleStopInvocation) {
        logger.debug("Received SleStopInvocation {}", sleStopInvocation);
        SleAcknowledgement ack = new SleAcknowledgement();

        ack.setCredentials(sleProvider.getNonBindCredentials());
        ack.setInvokeId(sleStopInvocation.getInvokeId());
        SleAcknowledgement.Result result = new SleAcknowledgement.Result();
        if (state == State.ACTIVE) {
            state = State.READY;
            blocked = false;
            cltuStatusReport.prodStatus = CltuProductionStatus.configured;
            // the CLTUs for which the radiation has not begun are discarded; the one being radiated is completed and
            // reported (3.5.3.1), so the queue runner is not interrupted, only woken up if waiting
            int n = discardBuffered();
            logger.debug("CLTU-STOP: discarded {} buffered CLTUs", n);
            cltus.add(SIGNAL_TQC);

            int x = cltuUplinker.stop(this);
            if (x > 0) {
                logger.warn("Cltu uplinker returned error {}", x);
                result.setNegativeResult(new Diagnostics(x));
            } else {
                result.setPositiveResult(BER_NULL);
            }
        } else {
            logger.warn("received stop while in state {}", state);
            result.setNegativeResult(new Diagnostics(127));// other reason
        }

        ack.setResult(result);
        CltuProviderToUserPdu cptu = new CltuProviderToUserPdu();
        cptu.setCltuStopReturn(ack);
        sleProvider.sendMessage(cptu);
    }

    private void processThrowEventInvocation(CltuThrowEventInvocation cltuThrowEventInvocation) {
        logger.debug("Received CltuThrowEventInvocation {}", cltuThrowEventInvocation);
        int evId = cltuThrowEventInvocation.getEventIdentifier().intValue();
        byte[] eventQualifier = cltuThrowEventInvocation.getEventQualifier().value;
        CltuThrowEventReturn.Result res = new CltuThrowEventReturn.Result();

        CltuThrowEventDiagnostics cted = cltuUplinker.throwEvent(evId, eventQualifier);
        if (cted == null) {
            res.setPositiveResult(BER_NULL);
            expectedEventInvocationId = cltuThrowEventInvocation.getEventInvocationIdentification().longValue() + 1;
        } else {
            DiagnosticCltuThrowEvent diag = new DiagnosticCltuThrowEvent();
            diag.setSpecific(new BerInteger(cted.id()));
            res.setNegativeResult(diag);
        }

        CltuThrowEventReturn ret = new CltuThrowEventReturn();
        ret.setPerformerCredentials(sleProvider.getNonBindCredentials());
        ret.setInvokeId(cltuThrowEventInvocation.getInvokeId());
        ret.setEventInvocationIdentification(cltuThrowEventInvocation.getEventInvocationIdentification());
        ret.setResult(res);
        CltuProviderToUserPdu cptu = new CltuProviderToUserPdu();
        cptu.setCltuThrowEventReturn(ret);
        sleProvider.sendMessage(cptu);
    }

    private void processGetParameterInvocation(CltuGetParameterInvocation cltuGetParameterInvocation) {
        logger.debug("Received CltuGetParameterInvocation {}", cltuGetParameterInvocation);
        sleProvider.verifyNonBindCredentials(cltuGetParameterInvocation.getInvokerCredentials());
        CltuGetParameterReturn ret = new CltuGetParameterReturn();
        ret.setPerformerCredentials(sleProvider.getNonBindCredentials());
        ret.setInvokeId(cltuGetParameterInvocation.getInvokeId());
        ret.setResult(cltuParameters.getParameter(cltuGetParameterInvocation.getCltuParameter(), sleProvider,
                serviceState));
        logger.debug("Sending CltuGetParameterReturn {}", ret);
        sleProvider.sendMessage(forVersion(ret, sleVersion));
    }

    /**
     * The PDU that carries the return in the given version: the result CHOICE of versions 1 to 3 and 4 differs from
     * that of version 5. A result that cannot be expressed in the version becomes 'other reason'.
     */
    static BerType forVersion(CltuGetParameterReturn ret, int version) {
        if (version >= 5) {
            CltuProviderToUserPdu cptu = new CltuProviderToUserPdu();
            cptu.setCltuGetParameterReturn(ret);
            return cptu;
        }
        CltuGetParameter positive = ret.getResult().getPositiveResult();
        DiagnosticCltuGetParameter negative = ret.getResult().getNegativeResult();
        if (version == 4) {
            CltuGetParameterReturnPduV4 pdu = new CltuGetParameterReturnPduV4();
            pdu.setPerformerCredentials(ret.getPerformerCredentials());
            pdu.setInvokeId(ret.getInvokeId());
            CltuGetParameterReturnV4.Result r = new CltuGetParameterReturnV4.Result();
            CltuGetParameterV4 v4 = positive == null ? null : GetParameterVersions.toV4(positive);
            if (v4 != null) {
                r.setPositiveResult(v4);
            } else {
                r.setNegativeResult(negative != null ? negative : otherReason());
            }
            pdu.setResult(r);
            return pdu;
        }
        CltuGetParameterReturnPduV1To3 pdu = new CltuGetParameterReturnPduV1To3();
        pdu.setPerformerCredentials(ret.getPerformerCredentials());
        pdu.setInvokeId(ret.getInvokeId());
        CltuGetParameterReturnV1To3.Result r = new CltuGetParameterReturnV1To3.Result();
        CltuGetParameterV1To3 v1To3 = positive == null ? null : GetParameterVersions.toV1To3(positive);
        if (v1To3 != null) {
            r.setPositiveResult(v1To3);
        } else {
            r.setNegativeResult(negative != null ? negative : otherReason());
        }
        pdu.setResult(r);
        return pdu;
    }

    private static DiagnosticCltuGetParameter otherReason() {
        DiagnosticCltuGetParameter d = new DiagnosticCltuGetParameter();
        d.setCommon(new Diagnostics(127));
        return d;
    }

    /**
     * Called when a CLTU has been radiated
     * 
     * @param cltuId
     * @param startTime
     * @param stopTime
     *            - can be null of the cltu has not been successfully radiated
     * @param cltuStatus
     */
    private void cltuRadiated(QueuedCltu qc, UplinkResult ur) {
        cltuStatusReport.cltuLastProcessedId = qc.cltuId;
        cltuStatusReport.cltuLastProcessedRadiationTime = ur.startTime;
        cltuStatusReport.cltuLastProcesseStatus = ur.cltuStatus;
        cltuStatusReport.numCltuProcessed++;

        if (ur.cltuStatus == ForwardDuStatus.radiated) {
            cltuStatusReport.cltuLastOkId = qc.cltuId;
            cltuStatusReport.cltuLastOkTime = ur.stopTime;
            cltuStatusReport.numCltuRadiated++;
        }
        releaseBuffer(qc.cltuData.length);

        // 'cltu radiated' only if the radiation completed and a report was requested (3.7.2.3 a)
        if (ur.cltuStatus == ForwardDuStatus.radiated && qc.report) {
            CltuNotification cn = new CltuNotification();
            cn.setCltuRadiated(BER_NULL);
            sendCltuAsyncNotify(cn);
        }
    }

    /**
     * Called by the queue runner when the radiation of a CLTU did not begin before its latest-radiation-time
     * (3.7.2.3 b): the buffer is discarded and the service is blocked until the next CLTU-STOP
     */
    private void cltuExpired(QueuedCltu qc) {
        logger.info("CLTU {} expired before radiation", qc.cltuId);
        cltuStatusReport.cltuLastProcessedId = qc.cltuId;
        cltuStatusReport.cltuLastProcessedRadiationTime = null;
        cltuStatusReport.cltuLastProcesseStatus = ForwardDuStatus.expired;
        cltuStatusReport.numCltuProcessed++;
        releaseBuffer(qc.cltuData.length);
        blocked = true;
        discardBuffered();

        CltuNotification cn = new CltuNotification();
        cn.setSlduExpired(BER_NULL);
        sendCltuAsyncNotify(cn);
    }

    /**
     * Changes the production status. Intended for simulation of the ground station conditions:
     * <ul>
     * <li>interrupted or halted: no further CLTUs are radiated, the buffered CLTUs are discarded and, in state active,
     * further CLTU-TRANSFER-DATA invocations are rejected with 'unable to process' until the next CLTU-STOP
     * (3.7.2.3 c, d).</li>
     * <li>operational: the user is notified; the service remains blocked until the next CLTU-STOP (3.7.2.3 e).</li>
     * </ul>
     */
    public void setProductionStatus(CltuProductionStatus newStatus) {
        CltuProductionStatus oldStatus = cltuStatusReport.prodStatus;
        if (newStatus == oldStatus) {
            return;
        }
        logger.info("Production status changed from {} to {}", oldStatus, newStatus);
        cltuStatusReport.prodStatus = newStatus;
        CltuNotification cn = new CltuNotification();
        switch (newStatus) {
        case interrupted:
        case halted:
            if (state == State.ACTIVE) {
                blocked = true;
            }
            discardBuffered();
            if (newStatus == CltuProductionStatus.interrupted) {
                cn.setProductionInterrupted(BER_NULL);
            } else {
                cn.setProductionHalted(BER_NULL);
            }
            break;
        case operational:
            cn.setProductionOperational(BER_NULL);
            break;
        default:
            return;
        }
        if (state == State.ACTIVE || state == State.READY) {
            sendCltuAsyncNotify(cn);
        }
    }

    /**
     * Removes the CLTUs waiting in the buffer (the one being radiated, if any, is not affected) and returns their
     * number.
     */
    private int discardBuffered() {
        int n = 0;
        QueuedCltu qc;
        while ((qc = cltus.poll()) != null) {
            if (qc != SIGNAL_TQC) {
                releaseBuffer(qc.cltuData.length);
                n++;
            }
        }
        while ((qc = timedCltus.poll()) != null) {
            releaseBuffer(qc.cltuData.length);
            n++;
        }
        return n;
    }

    private boolean reserveBuffer(int length) {
        synchronized (cltuStatusReport) {
            if (length > cltuStatusReport.cltuBufferAvailable) {
                return false;
            }
            cltuStatusReport.cltuBufferAvailable -= length;
            return true;
        }
    }

    private void releaseBuffer(int length) {
        synchronized (cltuStatusReport) {
            cltuStatusReport.cltuBufferAvailable += length;
        }
    }

    private long getBufferAvailable() {
        synchronized (cltuStatusReport) {
            return cltuStatusReport.cltuBufferAvailable;
        }
    }

    private void sendCltuAsyncNotify(CltuNotification cltuNotification) {
        CltuAsyncNotifyInvocation cani = new CltuAsyncNotifyInvocation();

        // invoker-credentials
        cani.setInvokerCredentials(sleProvider.getNonBindCredentials());
        // notification-type
        cani.setCltuNotification(cltuNotification);

        // cltu-last-processed
        cani.setCltuLastProcessed(getCltuLastProcessed(cltuStatusReport.cltuLastProcessedId,
                cltuStatusReport.cltuLastProcessedRadiationTime, cltuStatusReport.cltuLastProcesseStatus));

        cani.setCltuLastOk(getCltuLastOk(cltuStatusReport.cltuLastOkId, cltuStatusReport.cltuLastOkTime));

        // production-status
        cani.setProductionStatus(new ProductionStatus(cltuStatusReport.prodStatus.getId()));

        // uplink-status
        cani.setUplinkStatus(
                new ccsds.sle.transfer.service.cltu.structures.UplinkStatus(cltuStatusReport.uplinkStatus.getId()));

        logger.debug("Sending CltuAsyncNotifyInvocation {}", cani);
        CltuProviderToUserPdu cptu = new CltuProviderToUserPdu();
        cptu.setCltuAsyncNotifyInvocation(cani);
        sleProvider.sendMessage(cptu);
    }

    @Override
    public void sendStatusReport() {
        CltuStatusReportInvocation csri = new CltuStatusReportInvocation();

        // invoker-credentials
        csri.setInvokerCredentials(sleProvider.getNonBindCredentials());

        // cltu-last-processed

        csri.setCltuLastProcessed(getCltuLastProcessed(cltuStatusReport.cltuLastProcessedId,
                cltuStatusReport.cltuLastProcessedRadiationTime, cltuStatusReport.cltuLastProcesseStatus));

        // cltu-last-OK
        CltuLastOk cltuLastOk = getCltuLastOk(cltuStatusReport.cltuLastOkId, cltuStatusReport.cltuLastOkTime);
        csri.setCltuLastOk(cltuLastOk);

        // production-status
        csri.setCltuProductionStatus(new ProductionStatus(cltuStatusReport.prodStatus.getId()));

        // uplink-status
        csri.setUplinkStatus(
                new ccsds.sle.transfer.service.cltu.structures.UplinkStatus(cltuStatusReport.uplinkStatus.getId()));
        csri.setNumberOfCltusReceived(new NumberOfCltusReceived(cltuStatusReport.numCltuReceived));
        csri.setNumberOfCltusProcessed(new NumberOfCltusProcessed(cltuStatusReport.numCltuProcessed));
        csri.setNumberOfCltusRadiated(new NumberOfCltusRadiated(cltuStatusReport.numCltuRadiated));
        // cltu-buffer-available
        csri.setCltuBufferAvailable(new BufferSize(getBufferAvailable()));

        logger.debug("Sending CltuStatusReportInvocation {}", csri);

        CltuProviderToUserPdu cptu = new CltuProviderToUserPdu();
        cptu.setCltuStatusReportInvocation(csri);
        sleProvider.sendMessage(cptu);
    }

    CltuLastProcessed getCltuLastProcessed(int cltuId, CcsdsTime time, ForwardDuStatus cltuStatus) {
        CltuLastProcessed cltuLastProcessed = new CltuLastProcessed();
        if (cltuId == -1) {
            cltuLastProcessed.setNoCltuProcessed(BER_NULL);
        } else {
            CltuProcessed cltuProcessed = new CltuProcessed();
            cltuProcessed.setCltuIdentification(new CltuIdentification(cltuId));
            cltuProcessed.setRadiationStartTime(CcsdsTime.toSleConditional(time, sleVersion));
            cltuProcessed.setCltuStatus(new CltuStatus(cltuStatus.getId()));
            cltuLastProcessed.setCltuProcessed(cltuProcessed);
        }
        return cltuLastProcessed;
    }

    CltuLastOk getCltuLastOk(int cltuId, CcsdsTime time) {
        CltuLastOk cltuLastOk = new CltuLastOk();
        if (cltuId == -1) {
            cltuLastOk.setNoCltuOk(BER_NULL);
        } else {
            CltuLastOk.CltuOk cltuOk = new CltuLastOk.CltuOk();
            cltuOk.setCltuIdentification(new CltuIdentification(cltuId));
            cltuOk.setRadiationStopTime(CcsdsTime.toSle(time, sleVersion));
            cltuLastOk.setCltuOk(cltuOk);
        }
        return cltuLastOk;
    }

    /**
     * Called when the association is terminated by a protocol abort or a peer abort.
     * <p>
     * With the protocol-abort-mode 'abort' the buffered CLTUs are discarded; with 'continue' they keep being radiated
     * (4.1.5.3). In both cases a CLTU being radiated is completed (2.6.4.4).
     */
    @Override
    public void abort() {
        if (state != State.ACTIVE) {
            return;
        }
        if (protocolAbortMode == PROTOCOL_ABORT_MODE_CONTINUE) {
            logger.info("Association aborted, protocol-abort-mode is continue: {} buffered CLTUs will still be radiated",
                    cltus.size() + timedCltus.size());
            continueAfterAbort = true;
            return;
        }
        state = State.UNBOUND;
        int n = discardBuffered();
        logger.info("Association aborted: discarded {} buffered CLTUs", n);
        cltus.add(SIGNAL_TQC);
    }

    // set when the association has been aborted with the protocol-abort-mode 'continue'; the queue runner
    // continues to radiate the buffered CLTUs and stops when the buffer is empty
    private volatile boolean continueAfterAbort = false;

    @Override
    public void unbind() {
        // nothing to do
    }

    /*
     * This runs in a separated thread
     */
    private void runUplinkQueue() {
        Thread me = Thread.currentThread();
        while (isRunner(me)) {
            if (continueAfterAbort && cltus.isEmpty() && timedCltus.isEmpty()) {
                logger.info("All CLTUs buffered at the abort have been radiated");
                return;
            }
            CcsdsTime now = CcsdsTime.now();
            long timeToSleep = continueAfterAbort ? 100 : Long.MAX_VALUE;

            TimedQueuedCltu tqc = timedCltus.poll();
            if (tqc != null) {
                timeToSleep = delta(tqc.earliestTransmissionTime, now);
                if (timeToSleep < 0) {
                    uplinkCltu(tqc, me);
                    continue;
                }
            }
            QueuedCltu qc;
            try {
                qc = cltus.poll(timeToSleep, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                return;
            }
            if (qc == null) {
                if (tqc != null) {
                    uplinkCltu(tqc, me);
                }
            } else if (qc == SIGNAL_TQC) {
                // a new timed CLTU has been queued, or the state changed
                if (tqc != null) {
                    timedCltus.add(tqc);
                }
            } else {
                if (tqc != null) {
                    timedCltus.add(tqc);
                }
                uplinkCltu(qc, me);
            }
        }
    }

    // the thread is the queue runner of the current START (a previous one may still complete a CLTU after a STOP)
    private boolean isRunner(Thread t) {
        return queueRunner == t && (state == State.ACTIVE || continueAfterAbort);
    }

    // returns t1-t2 in milliseconds
    private long delta(CcsdsTime t1, CcsdsTime t2) {
        return CcsdsTime.MS_IN_DAY * (t1.getNumDays() - t2.getNumDays())
                + (t1.getPicosecInDay() - t2.getPicosecInDay()) / 1000_000_000;
    }

    private void uplinkCltu(QueuedCltu qc, Thread me) {
        if (!isRunner(me)) {
            // discarded (STOP, abort or production interruption) after we took it from the queue
            releaseBuffer(qc.cltuData.length);
            return;
        }
        if (qc.latestTransmissionTime != null && qc.latestTransmissionTime.compareTo(CcsdsTime.now()) < 0) {
            cltuExpired(qc);
            return;
        }
        UplinkResult ur = cltuUplinker.uplink(qc.cltuData);
        cltuRadiated(qc, ur);

        // 'buffer empty', but not if the buffer was emptied by a STOP or a production interruption (3.7.2.3 f)
        if (isRunner(me) && !continueAfterAbort && !blocked && cltus.isEmpty() && timedCltus.isEmpty()) {
            CltuNotification cn = new CltuNotification();
            cn.setBufferEmpty(BER_NULL);
            sendCltuAsyncNotify(cn);
        }
    }

    static class CltuServiceState {
        int cltuLastProcessedId = -1;
        CcsdsTime cltuLastProcessedRadiationTime;
        ForwardDuStatus cltuLastProcesseStatus;

        int cltuLastOkId = -1;
        CcsdsTime cltuLastOkTime;

        CltuProductionStatus prodStatus = CltuProductionStatus.configured;
        UplinkStatus uplinkStatus = UplinkStatus.uplinkStatusNotAvailable;
        int numCltuReceived;
        int numCltuProcessed;
        int numCltuRadiated;
        long cltuBufferAvailable = 1024 * 1024;
    }

    static class QueuedCltu {
        int cltuId;
        CcsdsTime queued;

        CcsdsTime latestTransmissionTime;
        long delayTimeMicrosec;
        boolean report;
        byte[] cltuData;
    }

    static class TimedQueuedCltu extends QueuedCltu implements Comparable<TimedQueuedCltu> {
        CcsdsTime earliestTransmissionTime;

        TimedQueuedCltu(CcsdsTime earliestTransmissionTime) {
            this.earliestTransmissionTime = earliestTransmissionTime;
        }

        @Override
        public int compareTo(TimedQueuedCltu o) {
            return this.earliestTransmissionTime.compareTo(o.earliestTransmissionTime);
        }
    }

    @Override
    public State getState() {
        return state;
    }

    public int getExpectedCltuId() {
        return expectedCltuId;
    }

    public long getExpectedEventInvocationId() {
        return expectedEventInvocationId;
    }

    /**
     * The cycle of the periodic status reports in seconds, 0 when none are scheduled.
     */
    public int getReportingCycle() {
        return sleProvider.getReportingCycle();
    }

    /**
     * Sets the minimum guard time between two CLTUs in microseconds that CLTU-TRANSFER-DATA accepts (the
     * minimum-delay-time parameter); default 0.
     */
    public void setMinimumDelayTime(long minimumDelayTimeMicrosec) {
        if (minimumDelayTimeMicrosec < 0) {
            throw new IllegalArgumentException("negative minimum delay time: " + minimumDelayTimeMicrosec);
        }
        this.minimumDelayTimeMicrosec = minimumDelayTimeMicrosec;
    }

    public CltuParameters getParameters() {
        return cltuParameters;
    }

}
