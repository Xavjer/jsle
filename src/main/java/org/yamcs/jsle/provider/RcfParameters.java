package org.yamcs.jsle.provider;

import static org.yamcs.jsle.Constants.BER_NULL;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.yamcs.jsle.Constants.DeliveryMode;
import org.yamcs.jsle.GVCID;
import org.yamcs.jsle.ParameterName;

import com.beanit.jasn1.ber.types.BerInteger;

import ccsds.sle.transfer.service.common.pdus.ReportingCycle;
import ccsds.sle.transfer.service.common.types.Diagnostics;
import ccsds.sle.transfer.service.common.types.IntPosShort;
import ccsds.sle.transfer.service.rcf.incoming.pdus.RcfGetParameterInvocation;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfGetParameterReturn;
import ccsds.sle.transfer.service.rcf.outgoing.pdus.RcfGetParameterReturn.Result;
import ccsds.sle.transfer.service.rcf.structures.CurrentReportingCycle;
import ccsds.sle.transfer.service.rcf.structures.DiagnosticRcfGet;
import ccsds.sle.transfer.service.rcf.structures.GvcIdSet;
import ccsds.sle.transfer.service.rcf.structures.MasterChannelComposition;
import ccsds.sle.transfer.service.rcf.structures.RcfDeliveryMode;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter.ParBufferSize;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter.ParDeliveryMode;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter.ParLatencyLimit;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter.ParMinReportingCycle;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter.ParPermittedGvcidSet;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter.ParReportingCycle;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter.ParReqGvcId;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter.ParReturnTimeout;
import ccsds.sle.transfer.service.rcf.structures.RcfParameterName;
import ccsds.sle.transfer.service.rcf.structures.RequestedGvcId;
import ccsds.sle.transfer.service.rcf.structures.TimeoutPeriod;
import ccsds.sle.transfer.service.rcf.structures.VcId;

/**
 * The RCF parameters a user can read with GET-PARAMETER (CCSDS 911.2-B-3 table 3-11, 911.2-B-4 for version 6).
 * <p>
 * The service instance configuration is set here; the values that change during the association (reporting cycle,
 * requested GVCID) and those of the provider (min-reporting-cycle, return-timeout-period) are taken from where they
 * are kept when a GET-PARAMETER arrives.
 */
public class RcfParameters {
    private DeliveryMode deliveryMode = DeliveryMode.rtnTimelyOnline;
    private int latencyLimit = 1;
    private int bufferSize = 1;
    private final List<GVCID> permittedGvcids = new ArrayList<>();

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
        this.latencyLimit = RafParameters.checkIntPosShort("latency limit", latencyLimit);
    }

    public int getLatencyLimit() {
        return latencyLimit;
    }

    /**
     * The number of frames and notifications in a transfer buffer, 1 to 65535; default 1, as this provider sends
     * every frame in a transfer buffer of its own.
     */
    public void setBufferSize(int bufferSize) {
        this.bufferSize = RafParameters.checkIntPosShort("buffer size", bufferSize);
    }

    public int getBufferSize() {
        return bufferSize;
    }

    /**
     * Permits a master channel (virtual channel id -1, see {@link GVCID#toRcf()}) or a virtual channel to be
     * requested in RCF-START. While none is permitted, any GVCID is accepted and GET-PARAMETER of the
     * permitted-gvcid-set is answered with 'other reason'.
     */
    public void addPermittedGvcid(GVCID gvcid) {
        if (gvcid.getVcId() < -1 || gvcid.getVcId() > 63) {
            throw new IllegalArgumentException("virtual channel id must be between 0 and 63, or -1 for the master "
                    + "channel: " + gvcid.getVcId());
        }
        permittedGvcids.add(gvcid);
    }

    public List<GVCID> getPermittedGvcids() {
        return new ArrayList<>(permittedGvcids);
    }

    /**
     * Whether RCF-START may request the given GVCID.
     */
    boolean isPermitted(GVCID requested) {
        return permittedGvcids.isEmpty() || permittedGvcids.stream().anyMatch(p -> same(p, requested));
    }

    /**
     * Builds the return of a GET-PARAMETER (without credentials).
     *
     * @param provider
     *            for the bound version and the provider's parameters
     * @param requestedGvcid
     *            the GVCID of the last RCF-START, null before the first
     */
    RcfGetParameterReturn processGetInvocation(RcfGetParameterInvocation invocation, SleProvider provider,
            GVCID requestedGvcid) {
        RcfGetParameterReturn r = new RcfGetParameterReturn();
        r.setInvokeId(invocation.getInvokeId());

        RcfParameterName pn = invocation.getRcfParameter();
        RcfGetParameter positiveResult = new RcfGetParameter();
        ParameterName name = parameterName(pn.intValue(), provider.getVersionNumber());
        boolean known = name != null;
        boolean notConfigured = false;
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
                parDeliveryMode.setParameterValue(new RcfDeliveryMode(deliveryMode.id()));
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
            case permittedGvcidSet:
                if (permittedGvcids.isEmpty()) {
                    // any GVCID is accepted: no set to give (an empty one is no valid answer)
                    notConfigured = true;
                    break;
                }
                ParPermittedGvcidSet parPermittedGvcidSet = new ParPermittedGvcidSet();
                parPermittedGvcidSet.setParameterName(pn);
                parPermittedGvcidSet.setParameterValue(permittedGvcidSet());
                positiveResult.setParPermittedGvcidSet(parPermittedGvcidSet);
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
            case requestedGvcid:
                RequestedGvcId requested = new RequestedGvcId();
                if (requestedGvcid != null) {
                    requested.setGvcid(requestedGvcid.toRcf());
                } else if (provider.getVersionNumber() < 6) {
                    requested.setUndefined(BER_NULL);
                } else if (!permittedGvcids.isEmpty()) {
                    // version 6 has no 'undefined': before START the first permitted GVCID (911.2-B-4)
                    requested.setGvcid(permittedGvcids.get(0).toRcf());
                } else {
                    // any GVCID is accepted: no first one to give
                    notConfigured = true;
                    break;
                }
                ParReqGvcId parReqGvcId = new ParReqGvcId();
                parReqGvcId.setParameterName(pn);
                parReqGvcId.setParameterValue(requested);
                positiveResult.setParReqGvcId(parReqGvcId);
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
        if (notConfigured) {
            DiagnosticRcfGet negativeResult = new DiagnosticRcfGet();
            negativeResult.setCommon(new Diagnostics(127)); // other reason
            res.setNegativeResult(negativeResult);
        } else if (known) {
            res.setPositiveResult(positiveResult);
        } else {
            DiagnosticRcfGet negativeResult = new DiagnosticRcfGet();
            negativeResult.setSpecific(new BerInteger(0)); // unknown parameter
            res.setNegativeResult(negativeResult);
        }
        r.setResult(res);
        return r;
    }

    /**
     * The permitted GVCIDs grouped by master channel: a master channel that is permitted as a whole is listed as
     * such, otherwise with its permitted virtual channels.
     */
    private GvcIdSet permittedGvcidSet() {
        Map<List<Integer>, List<Integer>> byMasterChannel = new LinkedHashMap<>();
        for (GVCID g : permittedGvcids) {
            List<Integer> vcs = byMasterChannel.computeIfAbsent(
                    List.of(g.getTransferFrameVersionNumber(), g.getSpacecraftId()), k -> new ArrayList<>());
            if (!vcs.contains(g.getVcId())) {
                vcs.add(g.getVcId());
            }
        }
        GvcIdSet set = new GvcIdSet();
        byMasterChannel.forEach((mc, vcs) -> {
            MasterChannelComposition mcc = new MasterChannelComposition();
            mcc.setVersionNumber(new BerInteger(mc.get(0)));
            mcc.setSpacecraftId(new BerInteger(mc.get(1)));
            MasterChannelComposition.McOrVcList mcOrVcList = new MasterChannelComposition.McOrVcList();
            if (vcs.contains(-1)) {
                mcOrVcList.setMasterChannel(BER_NULL);
            } else {
                MasterChannelComposition.McOrVcList.VcList vcList = new MasterChannelComposition.McOrVcList.VcList();
                vcs.forEach(vc -> vcList.getVcId().add(new VcId(vc)));
                mcOrVcList.setVcList(vcList);
            }
            mcc.setMcOrVcList(mcOrVcList);
            set.getMasterChannelComposition().add(mcc);
        });
        return set;
    }

    /**
     * The parameter with the given id, null if there is none or it is not defined in the given version (minimum
     * reporting cycle came with version 5).
     */
    private static ParameterName parameterName(int id, int version) {
        ParameterName pn;
        try {
            pn = ParameterName.byId(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (pn == ParameterName.minReportingCycle && version < 5) {
            return null;
        }
        return pn;
    }

    private static boolean same(GVCID a, GVCID b) {
        return a.getTransferFrameVersionNumber() == b.getTransferFrameVersionNumber()
                && a.getSpacecraftId() == b.getSpacecraftId() && a.getVcId() == b.getVcId();
    }
}
