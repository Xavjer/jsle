package org.yamcs.jsle.provider;

import static org.yamcs.jsle.Constants.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

import org.yamcs.jsle.CcsdsTime;
import org.yamcs.jsle.GVCID;
import org.yamcs.jsle.GetParameterVersions;
import org.yamcs.jsle.State;
import org.yamcs.jsle.Constants.LockStatus;
import org.yamcs.jsle.Constants.ProductionStatus;

import com.beanit.jasn1.ber.BerTag;
import com.beanit.jasn1.ber.types.BerType;
import com.beanit.jasn1.ber.types.BerInteger;
import com.beanit.jasn1.ber.types.BerOctetString;

import ccsds.sle.transfer.service.cltu.incoming.pdus.CltuGetParameterInvocation;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuProviderToUserPdu;
import ccsds.sle.transfer.service.common.pdus.SleAcknowledgement;
import ccsds.sle.transfer.service.common.pdus.SleStopInvocation;
import ccsds.sle.transfer.service.common.types.Diagnostics;
import ccsds.sle.transfer.service.common.types.IntUnsignedLong;
import ccsds.sle.transfer.service.common.types.InvokeId;
import ccsds.sle.transfer.service.common.types.SpaceLinkDataUnit;
import ccsds.sle.transfer.service.raf.outgoing.pdus.RafProviderToUserPdu;
import ccsds.sle.transfer.service.rcf.incoming.pdus.RcfGetParameterInvocation;
import ccsds.sle.transfer.service.rcf.incoming.pdus.RcfStartInvocation;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.FrameOrNotification;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfProviderToUserPdu;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfStartReturn;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfGetParameterReturn;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfGetParameterReturnPduV2To4;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfGetParameterReturnPduV6;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfGetParameterReturnV2To4;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfGetParameterReturnV6;
import ccsds.sle.transfer.service.rcf.structures.DiagnosticRcfGet;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameterV2To4;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameterV6;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfStatusReportInvocation;
import ccsds.sle.transfer.service.rcf.structures.GvcId;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfSyncNotifyInvocation;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfTransferBuffer;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfTransferDataInvocation;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfTransferDataInvocation.PrivateAnnotation;
import ccsds.sle.transfer.service.rcf.structures.AntennaId;
import ccsds.sle.transfer.service.rcf.structures.CarrierLockStatus;
import ccsds.sle.transfer.service.rcf.structures.DiagnosticRcfStart;
import ccsds.sle.transfer.service.rcf.structures.FrameSyncLockStatus;
import ccsds.sle.transfer.service.rcf.structures.Notification;
import ccsds.sle.transfer.service.rcf.structures.SymbolLockStatus;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;

public class RcfServiceProvider extends RacfServiceProvider {
    private static final InternalLogger logger = InternalLoggerFactory.getInstance(CltuServiceProvider.class);
    static final PrivateAnnotation NULL_ANNOTATION = new PrivateAnnotation();
    static {
        NULL_ANNOTATION.setNull(BER_NULL);
    };
    StatusReport statusReport = new StatusReport();
    private AntennaId antennaId;
    SleProvider provider;
    State state;
    int sleVersion;
    FrameSource frameDownlinker;
    private final RcfParameters rcfParameters = new RcfParameters();
    // of the last RCF-START, null before the first
    private GVCID requestedGvcid;

    // DiagnosticRcfStart, specific
    static final int DIAG_START_INVALID_GVCID = 5;

    public RcfServiceProvider(FrameSource frameDownlinker) {
        this.frameDownlinker = frameDownlinker;
        this.antennaId = new AntennaId();
        antennaId.setLocalForm(new BerOctetString("jsle-bridge".getBytes()));
    }

    @Override
    public void init(SleProvider provider) {
        this.provider = provider;
        this.state = State.READY;
        statusReport.numFramesDelivered.set(0);
        this.sleVersion = provider.getVersionNumber();
    }

    @Override
    public void processData(BerTag berTag, InputStream is) throws IOException {
        if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 0)) {
            RcfStartInvocation rafStartInvocation = new RcfStartInvocation();
            rafStartInvocation.decode(is, false);
            processStartInvocation(rafStartInvocation);
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 6)) {
            RcfGetParameterInvocation rafGetParameterInvocation = new RcfGetParameterInvocation();
            rafGetParameterInvocation.decode(is, false);
            processRcfParameterInvocation(rafGetParameterInvocation);
        } else if (berTag.equals(BerTag.CONTEXT_CLASS, BerTag.CONSTRUCTED, 2)) {
            SleStopInvocation sleStopInvocation = new SleStopInvocation();
            sleStopInvocation.decode(is, false);
            processSleStopInvocation(sleStopInvocation);
        } else {
            logger.warn("Unexpected berTag: {} ", berTag);
            throw new IllegalStateException("Unexpected berTag: " + berTag);
        }

    }

    private void processStartInvocation(RcfStartInvocation rafStartInvocation) {
        logger.debug("Received RafStartInvocation {}", rafStartInvocation);
        RcfStartReturn.Result r = new RcfStartReturn.Result();

        if (state != State.READY) {
            logger.warn("wrong state {} for start invocation", state);
            sendNegativeStartResponse(rafStartInvocation.getInvokeId(), 1);
            return;
        }
        GVCID gvcid = gvcid(rafStartInvocation.getRequestedGvcId());
        if (!rcfParameters.isPermitted(gvcid)) {
            logger.warn("requested GVCID {} not permitted", rafStartInvocation.getRequestedGvcId());
            sendNegativeStartResponse(rafStartInvocation.getInvokeId(), DIAG_START_INVALID_GVCID);
            return;
        }
        CcsdsTime start = CcsdsTime.fromSle(rafStartInvocation.getStartTime());
        CcsdsTime stop = CcsdsTime.fromSle(rafStartInvocation.getStopTime());

        CompletableFuture<Integer> cf = frameDownlinker.start(this, start, stop);
        cf.thenAccept(res -> {
            if (res >= 0) {
                logger.warn("frame downlinker returned error {} when starting", res);
                sendNegativeStartResponse(rafStartInvocation.getInvokeId(), res);
                return;
            }

            state = State.ACTIVE;
            requestedGvcid = gvcid;
            r.setPositiveResult(BER_NULL);

            RcfStartReturn rsr = new RcfStartReturn();
            rsr.setResult(r);
            rsr.setInvokeId(rafStartInvocation.getInvokeId());
            rsr.setPerformerCredentials(provider.getNonBindCredentials());

            logger.debug("Sending RafStartReturn {}", rsr);
            RcfProviderToUserPdu rptu = new RcfProviderToUserPdu();
            rptu.setRcfStartReturn(rsr);
            provider.sendMessage(rptu);
        });
    }

    private void sendNegativeStartResponse(InvokeId invokeId, int diagnostic) {
        RcfStartReturn.Result r = new RcfStartReturn.Result();
        DiagnosticRcfStart dcs = new DiagnosticRcfStart();
        dcs.setSpecific(new BerInteger(diagnostic));
        r.setNegativeResult(dcs);
        RcfStartReturn rsr = new RcfStartReturn();
        rsr.setPerformerCredentials(provider.getNonBindCredentials());
        rsr.setInvokeId(invokeId);
        rsr.setResult(r);

        logger.debug("Sending RafStartReturn {}", rsr);
        RcfProviderToUserPdu rptu = new RcfProviderToUserPdu();
        rptu.setRcfStartReturn(rsr);
        provider.sendMessage(rptu);
    }

    protected void processSleStopInvocation(SleStopInvocation sleStopInvocation) {

        logger.debug("Received SleStopInvocation {}", sleStopInvocation);
        SleAcknowledgement ack = new SleAcknowledgement();

        ack.setCredentials(provider.getNonBindCredentials());
        ack.setInvokeId(sleStopInvocation.getInvokeId());
        SleAcknowledgement.Result result = new SleAcknowledgement.Result();
        if (state == State.ACTIVE) {
            state = State.READY;
            result.setPositiveResult(BER_NULL);
            frameDownlinker.stop(this);
        } else {
            logger.warn("received stop while in state {}", state);
            result.setNegativeResult(new Diagnostics(127));// other reason
        }

        ack.setResult(result);
        RcfProviderToUserPdu rptu = new RcfProviderToUserPdu();
        rptu.setRcfStopReturn(ack);
        provider.sendMessage(rptu);
    }

    @Override
    public void sendStatusReport() {
        RcfStatusReportInvocation rsri = new RcfStatusReportInvocation();
        rsri.setInvokerCredentials(provider.getNonBindCredentials());

        rsri.setDeliveredFrameNumber(new IntUnsignedLong(statusReport.numFramesDelivered.get() & 0xFFFFFFFFL));

        rsri.setFrameSyncLockStatus(new FrameSyncLockStatus(statusReport.frameSyncLockStatus.getId()));
        rsri.setCarrierLockStatus(new CarrierLockStatus(statusReport.carrierLockStatus.getId()));
        rsri.setSubcarrierLockStatus(new CarrierLockStatus(statusReport.subcarrierLockStatus.getId()));
        rsri.setSymbolSyncLockStatus(new SymbolLockStatus(statusReport.symbolLockStatus.getId()));

        rsri.setProductionStatus(new ccsds.sle.transfer.service.rcf.structures.RcfProductionStatus(
                statusReport.productionStatus.getId()));
        RcfProviderToUserPdu rptu = new RcfProviderToUserPdu();
        rptu.setRcfStatusReportInvocation(rsri);
        provider.sendMessage(rptu);
    }

    /**
     * Called by the {@link FrameSource} to send a new frame.
     * 
     * @param ert
     * @param frameQuality
     * @param dataLinkContinuity
     *            from CCSDS spec:
     *            <ul>
     *            <li>a value of ‘–1’ shall indicate that this is the first frame after the start of production;</li
     *            <li> a value of ‘0’ shall indicate that this frame is the direct successor to the last frame acquired
     *            from the space link by RAF production;</li
     *            <li> any non-zero positive value shall indicate that this frame is not the direct successor to the
     *            last frame acquired from the space link:</li
     *            <li> a non-zero positive value further indicates an estimate of the number of frames that were missed
     *            since the last frame acquired before this frame;</li>
     *            <li>a value of ‘1’ may be used if no better estimate is available.</li>
     *            </ul>
     * @param data
     *            frame data
     * @param dataOffset
     *            where in the data the buffer the frame starts
     * @param dataLength
     *            the length of the frame data
     */
    public void sendFrame(CcsdsTime ert, FrameQuality frameQuality, int dataLinkContinuity, byte[] data, int dataOffset,
            int dataLength) {
        if (frameQuality != FrameQuality.good) {
            logger.warn("Ignoring frame of quality {}", frameQuality);
            return;
        }

        RcfTransferDataInvocation rtdi = new RcfTransferDataInvocation();
        rtdi.setInvokerCredentials(provider.getNonBindCredentials());
        rtdi.setEarthReceiveTime(CcsdsTime.toSle(ert, sleVersion));
        if (dataOffset != 0 || data.length != dataLength) {
            data = Arrays.copyOfRange(data, dataOffset, dataOffset + dataLength);
        }
        rtdi.setData(new SpaceLinkDataUnit(data));
        rtdi.setAntennaId(antennaId);
        rtdi.setDataLinkContinuity(new BerInteger(dataLinkContinuity));
        rtdi.setPrivateAnnotation(NULL_ANNOTATION);

        RcfTransferBuffer rtb = new RcfTransferBuffer();
        FrameOrNotification fon = new FrameOrNotification();
        fon.setAnnotatedFrame(rtdi);
        rtb.getFrameOrNotification().add(fon);

        logger.trace("Sending RcfTransferBuffer {}", rtb);
        RcfProviderToUserPdu rptu = new RcfProviderToUserPdu();
        rptu.setRcfTransferBuffer(rtb);
        provider.sendMessage(rptu);
        statusReport.numFramesDelivered.incrementAndGet();
    }


    public void sendEof() {
        RcfSyncNotifyInvocation rsni = new RcfSyncNotifyInvocation();
        rsni.setInvokerCredentials(provider.getNonBindCredentials());
        Notification notif = new Notification();
        notif.setEndOfData(BER_NULL);
        rsni.setNotification(notif);

        RcfTransferBuffer rtb = new RcfTransferBuffer();
        FrameOrNotification fon = new FrameOrNotification();
        fon.setSyncNotification(rsni);
        rtb.getFrameOrNotification().add(fon);

        logger.trace("Sending RafTransferBuffer(eof) {}", rtb);
        RcfProviderToUserPdu rptu = new RcfProviderToUserPdu();
        rptu.setRcfTransferBuffer(rtb);
        provider.sendMessage(rptu);
    }

    private void processRcfParameterInvocation(RcfGetParameterInvocation rcfGetParameterInvocation) {
        logger.debug("Received RcfGetParameterInvocation {}", rcfGetParameterInvocation);
        provider.verifyNonBindCredentials(rcfGetParameterInvocation.getInvokerCredentials());
        RcfGetParameterReturn ret = rcfParameters.processGetInvocation(rcfGetParameterInvocation, provider,
                requestedGvcid);
        ret.setPerformerCredentials(provider.getNonBindCredentials());
        provider.sendMessage(forVersion(ret, sleVersion));
    }

    /**
     * The PDU that carries the return in the given version: versions 2 to 4 and 6 have their own result CHOICE.
     */
    static BerType forVersion(RcfGetParameterReturn ret, int version) {
        if (version >= 6) {
            RcfGetParameterReturnPduV6 pdu = new RcfGetParameterReturnPduV6();
            pdu.setPerformerCredentials(ret.getPerformerCredentials());
            pdu.setInvokeId(ret.getInvokeId());
            RcfGetParameterReturnV6.Result r = new RcfGetParameterReturnV6.Result();
            RcfGetParameter positive = ret.getResult().getPositiveResult();
            RcfGetParameterV6 v6 = positive == null ? null : GetParameterVersions.toV6(positive);
            if (v6 != null) {
                r.setPositiveResult(v6);
            } else if (ret.getResult().getNegativeResult() != null) {
                r.setNegativeResult(ret.getResult().getNegativeResult());
            } else {
                DiagnosticRcfGet other = new DiagnosticRcfGet();
                other.setCommon(new Diagnostics(127)); // other reason: no value this version can carry
                r.setNegativeResult(other);
            }
            pdu.setResult(r);
            return pdu;
        }
        if (version == 5) {
            RcfProviderToUserPdu rptu = new RcfProviderToUserPdu();
            rptu.setRcfGetParameterReturn(ret);
            return rptu;
        }
        RcfGetParameterReturnPduV2To4 pdu = new RcfGetParameterReturnPduV2To4();
        pdu.setPerformerCredentials(ret.getPerformerCredentials());
        pdu.setInvokeId(ret.getInvokeId());
        RcfGetParameterReturnV2To4.Result r = new RcfGetParameterReturnV2To4.Result();
        RcfGetParameter positive = ret.getResult().getPositiveResult();
        RcfGetParameterV2To4 old = positive == null ? null : GetParameterVersions.toV2To4(positive);
        if (old != null) {
            r.setPositiveResult(old);
        } else if (ret.getResult().getNegativeResult() != null) {
            r.setNegativeResult(ret.getResult().getNegativeResult());
        } else {
            DiagnosticRcfGet unknown = new DiagnosticRcfGet();
            unknown.setSpecific(new BerInteger(0)); // unknown parameter
            r.setNegativeResult(unknown);
        }
        pdu.setResult(r);
        return pdu;
    }

    /**
     * The service instance configuration that GET-PARAMETER reports and RCF-START checks; set it before the service
     * is bound.
     */
    public RcfParameters getParameters() {
        return rcfParameters;
    }

    private static GVCID gvcid(GvcId g) {
        int vc = g.getVcId().getMasterChannel() != null ? -1 : g.getVcId().getVirtualChannel().intValue();
        return new GVCID(g.getVersionNumber().intValue(), g.getSpacecraftId().intValue(), vc);
    }

    static class StatusReport {
        // since BIND; counted by the threads of the frame source, read on the event loop
        final AtomicLong numFramesDelivered = new AtomicLong();
        LockStatus frameSyncLockStatus = LockStatus.inLock;
        LockStatus symbolLockStatus = LockStatus.inLock;
        LockStatus carrierLockStatus = LockStatus.inLock;
        LockStatus subcarrierLockStatus = LockStatus.inLock;
        ProductionStatus productionStatus = ProductionStatus.running;
    }

    @Override
    public State getState() {
        return state;
    }

    @Override
    public void abort() {
        // do nothing
    }

    @Override
    public void unbind() {
        // do nothing
    }
}
