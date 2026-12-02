package org.yamcs.jsle.provider;

import static org.yamcs.jsle.Constants.BER_NULL;

import java.util.EnumSet;
import java.util.Set;

import org.yamcs.jsle.Constants.DeliveryMode;
import org.yamcs.jsle.Constants.RequestedFrameQuality;
import org.yamcs.jsle.ParameterName;

import com.beanit.jasn1.ber.types.BerInteger;

import ccsds.sle.transfer.service.common.pdus.ReportingCycle;
import ccsds.sle.transfer.service.common.types.IntPosShort;
import ccsds.sle.transfer.service.raf.incoming.pdus.RafGetParameterInvocation;
import ccsds.sle.transfer.service.raf.outgoing.pdus.RafGetParameterReturn;
import ccsds.sle.transfer.service.raf.outgoing.pdus.RafGetParameterReturn.Result;
import ccsds.sle.transfer.service.raf.structures.CurrentReportingCycle;
import ccsds.sle.transfer.service.raf.structures.DiagnosticRafGet;
import ccsds.sle.transfer.service.raf.structures.PermittedFrameQualitySet;
import ccsds.sle.transfer.service.raf.structures.RafDeliveryMode;
import ccsds.sle.transfer.service.raf.structures.RafGetParameter;
import ccsds.sle.transfer.service.raf.structures.RafGetParameter.ParBufferSize;
import ccsds.sle.transfer.service.raf.structures.RafGetParameter.ParDeliveryMode;
import ccsds.sle.transfer.service.raf.structures.RafGetParameter.ParLatencyLimit;
import ccsds.sle.transfer.service.raf.structures.RafGetParameter.ParMinReportingCycle;
import ccsds.sle.transfer.service.raf.structures.RafGetParameter.ParPermittedFrameQuality;
import ccsds.sle.transfer.service.raf.structures.RafGetParameter.ParReportingCycle;
import ccsds.sle.transfer.service.raf.structures.RafGetParameter.ParReqFrameQuality;
import ccsds.sle.transfer.service.raf.structures.RafGetParameter.ParReturnTimeout;
import ccsds.sle.transfer.service.raf.structures.RafParameterName;
import ccsds.sle.transfer.service.raf.structures.TimeoutPeriod;

/**
 * The RAF parameters a user can read with GET-PARAMETER (CCSDS 911.1-B-4 table 3-11).
 * <p>
 * The service instance configuration is set here; the values that change during the association (reporting cycle,
 * requested frame quality) and those of the provider (min-reporting-cycle, return-timeout-period) are taken from
 * where they are kept when a GET-PARAMETER arrives.
 */
public class RafParameters {
    private DeliveryMode deliveryMode = DeliveryMode.rtnTimelyOnline;
    private int latencyLimit = 1;
    private int bufferSize = 1;
    private Set<RequestedFrameQuality> permittedFrameQuality = EnumSet.allOf(RequestedFrameQuality.class);

    /**
     * The delivery mode of the service instance: {@link DeliveryMode#rtnTimelyOnline} (default),
     * {@link DeliveryMode#rtnCompleteOnline} or {@link DeliveryMode#rtnOffline}.
     */
    public void setDeliveryMode(DeliveryMode deliveryMode) {
        if (deliveryMode != DeliveryMode.rtnTimelyOnline && deliveryMode != DeliveryMode.rtnCompleteOnline
                && deliveryMode != DeliveryMode.rtnOffline) {
            throw new IllegalArgumentException("not a return delivery mode: " + deliveryMode);
        }
        this.deliveryMode = deliveryMode;
    }

    public DeliveryMode getDeliveryMode() {
        return deliveryMode;
    }

    /**
     * The latency limit in seconds of the online delivery modes, 1 to 65535; default 1. Not used for offline
     * delivery.
     */
    public void setLatencyLimit(int latencyLimit) {
        this.latencyLimit = checkIntPosShort("latency limit", latencyLimit);
    }

    public int getLatencyLimit() {
        return latencyLimit;
    }

    /**
     * The number of frames and notifications in a transfer buffer, 1 to 65535; default 1, as this provider sends
     * every frame in a transfer buffer of its own.
     */
    public void setBufferSize(int bufferSize) {
        this.bufferSize = checkIntPosShort("buffer size", bufferSize);
    }

    public int getBufferSize() {
        return bufferSize;
    }

    /**
     * The frame qualities a user may request in RAF-START (from version 5 also a parameter); default all three.
     */
    public void setPermittedFrameQuality(Set<RequestedFrameQuality> permittedFrameQuality) {
        if (permittedFrameQuality.isEmpty()) {
            throw new IllegalArgumentException("at least one frame quality must be permitted");
        }
        this.permittedFrameQuality = EnumSet.copyOf(permittedFrameQuality);
    }

    public Set<RequestedFrameQuality> getPermittedFrameQuality() {
        return EnumSet.copyOf(permittedFrameQuality);
    }

    /**
     * Builds the return of a GET-PARAMETER (without credentials).
     *
     * @param provider
     *            for the bound version and the provider's parameters
     * @param requestedFrameQuality
     *            the frame quality of the last RAF-START
     */
    RafGetParameterReturn processGetInvocation(RafGetParameterInvocation invocation, SleProvider provider,
            RequestedFrameQuality requestedFrameQuality) {
        RafGetParameterReturn r = new RafGetParameterReturn();
        r.setInvokeId(invocation.getInvokeId());

        RafParameterName pn = invocation.getRafParameter();
        RafGetParameter positiveResult = new RafGetParameter();
        ParameterName name = parameterName(pn.intValue(), provider.getVersionNumber());
        boolean known = name != null;
        if (known) {
            switch (name) {
            case bufferSize:
                ParBufferSize parBufferSize = new ParBufferSize();
                parBufferSize.setParameterName(pn);
                parBufferSize.setParameterValue(new IntPosShort(bufferSize));
                positiveResult.setParBufferSize(parBufferSize);
                break;
            case deliveryMode:
                ParDeliveryMode parDeliveryMode = new ParDeliveryMode();
                parDeliveryMode.setParameterName(pn);
                parDeliveryMode.setParameterValue(new RafDeliveryMode(deliveryMode.id()));
                positiveResult.setParDeliveryMode(parDeliveryMode);
                break;
            case latencyLimit:
                ParLatencyLimit.ParameterValue latency = new ParLatencyLimit.ParameterValue();
                if (deliveryMode == DeliveryMode.rtnOffline) {
                    latency.setOffline(BER_NULL);
                } else {
                    latency.setOnline(new IntPosShort(latencyLimit));
                }
                ParLatencyLimit parLatencyLimit = new ParLatencyLimit();
                parLatencyLimit.setParameterName(pn);
                parLatencyLimit.setParameterValue(latency);
                positiveResult.setParLatencyLimit(parLatencyLimit);
                break;
            case minReportingCycle:
                ParMinReportingCycle parMinReportingCycle = new ParMinReportingCycle();
                parMinReportingCycle.setParameterName(pn);
                parMinReportingCycle.setParameterValue(new IntPosShort(provider.getMinReportingCycle()));
                positiveResult.setParMinReportingCycle(parMinReportingCycle);
                break;
            case permittedFrameQuality:
                PermittedFrameQualitySet pfqs = new PermittedFrameQualitySet();
                permittedFrameQuality.forEach(fq -> pfqs.getRequestedFrameQuality()
                        .add(new ccsds.sle.transfer.service.raf.structures.RequestedFrameQuality(fq.getId())));
                ParPermittedFrameQuality parPermittedFrameQuality = new ParPermittedFrameQuality();
                parPermittedFrameQuality.setParameterName(pn);
                parPermittedFrameQuality.setParameterValue(pfqs);
                positiveResult.setParPermittedFrameQuality(parPermittedFrameQuality);
                break;
            case reportingCycle:
                CurrentReportingCycle reportingCycle = new CurrentReportingCycle();
                if (provider.getReportingCycle() == 0) {
                    reportingCycle.setPeriodicReportingOff(BER_NULL);
                } else {
                    reportingCycle.setPeriodicReportingOn(new ReportingCycle(provider.getReportingCycle()));
                }
                ParReportingCycle parReportingCycle = new ParReportingCycle();
                parReportingCycle.setParameterName(pn);
                parReportingCycle.setParameterValue(reportingCycle);
                positiveResult.setParReportingCycle(parReportingCycle);
                break;
            case requestedFrameQuality:
                ParReqFrameQuality parReqFrameQuality = new ParReqFrameQuality();
                parReqFrameQuality.setParameterName(pn);
                parReqFrameQuality.setParameterValue(new BerInteger(requestedFrameQuality.getId()));
                positiveResult.setParReqFrameQuality(parReqFrameQuality);
                break;
            case returnTimeoutPeriod:
                ParReturnTimeout parReturnTimeout = new ParReturnTimeout();
                parReturnTimeout.setParameterName(pn);
                parReturnTimeout.setParameterValue(new TimeoutPeriod(provider.getReturnTimeoutPeriod()));
                positiveResult.setParReturnTimeout(parReturnTimeout);
                break;
            default:
                known = false;
            }
        }
        Result res = new Result();
        if (known) {
            res.setPositiveResult(positiveResult);
        } else {
            DiagnosticRafGet negativeResult = new DiagnosticRafGet();
            negativeResult.setSpecific(new BerInteger(0)); // unknown parameter
            res.setNegativeResult(negativeResult);
        }
        r.setResult(res);
        return r;
    }

    /**
     * The parameter with the given id, null if there is none or it is not defined in the given version (minimum
     * reporting cycle and permitted frame quality came with version 5).
     */
    private static ParameterName parameterName(int id, int version) {
        ParameterName pn;
        try {
            pn = ParameterName.byId(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if ((pn == ParameterName.minReportingCycle || pn == ParameterName.permittedFrameQuality) && version < 5) {
            return null;
        }
        return pn;
    }

    static int checkIntPosShort(String name, int value) {
        if (value < 1 || value > 65535) {
            throw new IllegalArgumentException(name + " must be between 1 and 65535: " + value);
        }
        return value;
    }
}
