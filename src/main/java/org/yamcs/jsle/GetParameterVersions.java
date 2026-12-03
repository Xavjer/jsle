package org.yamcs.jsle;

import com.beanit.jasn1.ber.types.string.BerVisibleString;

import ccsds.sle.transfer.service.cltu.structures.ClcwGvcId;
import ccsds.sle.transfer.service.cltu.structures.ClcwPhysicalChannel;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameterV1To3;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameterV4;
import ccsds.sle.transfer.service.cltu.structures.GvcId;
import ccsds.sle.transfer.service.rcf.structures.GvcIdSet;
import ccsds.sle.transfer.service.rcf.structures.GvcIdSetV1To4;
import ccsds.sle.transfer.service.rcf.structures.MasterChannelComposition;
import ccsds.sle.transfer.service.rcf.structures.MasterChannelCompositionV1To4;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameter;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameterV2To4;
import ccsds.sle.transfer.service.rcf.structures.RcfGetParameterV6;
import ccsds.sle.transfer.service.rcf.structures.RequestedGvcId;

/**
 * Converts GET-PARAMETER results between the CHOICE of version 5 and those of the other versions, which number
 * their alternatives differently (CLTU 1 to 3) or have other types for some values (CLTU 4: the CLCW parameters,
 * RCF 2 to 4: the permitted GVCID set, RCF 6: the requested GVCID).
 * <p>
 * The providers build the version 5 result and convert it for the bound version; the users convert what they
 * received to version 5. The alternatives correspond one to one, except that the earlier versions cannot carry
 * min-reporting-cycle or a CLCW parameter that is not configured.
 */
public final class GetParameterVersions {

    private GetParameterVersions() {
    }

    /**
     * The CltuGetParameterV4 alternative with the value of the given version 5 one; null if the value cannot be
     * expressed in that version (a CLCW parameter that is not configured, min-reporting-cycle).
     */
    public static CltuGetParameterV4 toV4(CltuGetParameter p) {
        CltuGetParameterV4 r = new CltuGetParameterV4();
        if (p.getParAcquisitionSequenceLength() != null) {
            CltuGetParameterV4.ParAcquisitionSequenceLength x = new CltuGetParameterV4.ParAcquisitionSequenceLength();
            x.setParameterName(p.getParAcquisitionSequenceLength().getParameterName());
            x.setParameterValue(p.getParAcquisitionSequenceLength().getParameterValue());
            r.setParAcquisitionSequenceLength(x);
            return r;
        }
        if (p.getParBitLockRequired() != null) {
            CltuGetParameterV4.ParBitLockRequired x = new CltuGetParameterV4.ParBitLockRequired();
            x.setParameterName(p.getParBitLockRequired().getParameterName());
            x.setParameterValue(p.getParBitLockRequired().getParameterValue());
            r.setParBitLockRequired(x);
            return r;
        }
        if (p.getParDeliveryMode() != null) {
            CltuGetParameterV4.ParDeliveryMode x = new CltuGetParameterV4.ParDeliveryMode();
            x.setParameterName(p.getParDeliveryMode().getParameterName());
            x.setParameterValue(p.getParDeliveryMode().getParameterValue());
            r.setParDeliveryMode(x);
            return r;
        }
        if (p.getParCltuIdentification() != null) {
            CltuGetParameterV4.ParCltuIdentification x = new CltuGetParameterV4.ParCltuIdentification();
            x.setParameterName(p.getParCltuIdentification().getParameterName());
            x.setParameterValue(p.getParCltuIdentification().getParameterValue());
            r.setParCltuIdentification(x);
            return r;
        }
        if (p.getParEventInvocationIdentification() != null) {
            CltuGetParameterV4.ParEventInvocationIdentification x =
                    new CltuGetParameterV4.ParEventInvocationIdentification();
            x.setParameterName(p.getParEventInvocationIdentification().getParameterName());
            x.setParameterValue(p.getParEventInvocationIdentification().getParameterValue());
            r.setParEventInvocationIdentification(x);
            return r;
        }
        if (p.getParMaximumCltuLength() != null) {
            CltuGetParameterV4.ParMaximumCltuLength x = new CltuGetParameterV4.ParMaximumCltuLength();
            x.setParameterName(p.getParMaximumCltuLength().getParameterName());
            x.setParameterValue(p.getParMaximumCltuLength().getParameterValue());
            r.setParMaximumCltuLength(x);
            return r;
        }
        if (p.getParMinimumDelayTime() != null) {
            CltuGetParameterV4.ParMinimumDelayTime x = new CltuGetParameterV4.ParMinimumDelayTime();
            x.setParameterName(p.getParMinimumDelayTime().getParameterName());
            x.setParameterValue(p.getParMinimumDelayTime().getParameterValue());
            r.setParMinimumDelayTime(x);
            return r;
        }
        if (p.getParModulationFrequency() != null) {
            CltuGetParameterV4.ParModulationFrequency x = new CltuGetParameterV4.ParModulationFrequency();
            x.setParameterName(p.getParModulationFrequency().getParameterName());
            x.setParameterValue(p.getParModulationFrequency().getParameterValue());
            r.setParModulationFrequency(x);
            return r;
        }
        if (p.getParModulationIndex() != null) {
            CltuGetParameterV4.ParModulationIndex x = new CltuGetParameterV4.ParModulationIndex();
            x.setParameterName(p.getParModulationIndex().getParameterName());
            x.setParameterValue(p.getParModulationIndex().getParameterValue());
            r.setParModulationIndex(x);
            return r;
        }
        if (p.getParNotificationMode() != null) {
            CltuGetParameterV4.ParNotificationMode x = new CltuGetParameterV4.ParNotificationMode();
            x.setParameterName(p.getParNotificationMode().getParameterName());
            x.setParameterValue(p.getParNotificationMode().getParameterValue());
            r.setParNotificationMode(x);
            return r;
        }
        if (p.getParPlop1IdleSequenceLength() != null) {
            CltuGetParameterV4.ParPlop1IdleSequenceLength x = new CltuGetParameterV4.ParPlop1IdleSequenceLength();
            x.setParameterName(p.getParPlop1IdleSequenceLength().getParameterName());
            x.setParameterValue(p.getParPlop1IdleSequenceLength().getParameterValue());
            r.setParPlop1IdleSequenceLength(x);
            return r;
        }
        if (p.getParPlopInEffect() != null) {
            CltuGetParameterV4.ParPlopInEffect x = new CltuGetParameterV4.ParPlopInEffect();
            x.setParameterName(p.getParPlopInEffect().getParameterName());
            x.setParameterValue(p.getParPlopInEffect().getParameterValue());
            r.setParPlopInEffect(x);
            return r;
        }
        if (p.getParProtocolAbortMode() != null) {
            CltuGetParameterV4.ParProtocolAbortMode x = new CltuGetParameterV4.ParProtocolAbortMode();
            x.setParameterName(p.getParProtocolAbortMode().getParameterName());
            x.setParameterValue(p.getParProtocolAbortMode().getParameterValue());
            r.setParProtocolAbortMode(x);
            return r;
        }
        if (p.getParReportingCycle() != null) {
            CltuGetParameterV4.ParReportingCycle x = new CltuGetParameterV4.ParReportingCycle();
            x.setParameterName(p.getParReportingCycle().getParameterName());
            x.setParameterValue(p.getParReportingCycle().getParameterValue());
            r.setParReportingCycle(x);
            return r;
        }
        if (p.getParReturnTimeout() != null) {
            CltuGetParameterV4.ParReturnTimeout x = new CltuGetParameterV4.ParReturnTimeout();
            x.setParameterName(p.getParReturnTimeout().getParameterName());
            x.setParameterValue(p.getParReturnTimeout().getParameterValue());
            r.setParReturnTimeout(x);
            return r;
        }
        if (p.getParRfAvailableRequired() != null) {
            CltuGetParameterV4.ParRfAvailableRequired x = new CltuGetParameterV4.ParRfAvailableRequired();
            x.setParameterName(p.getParRfAvailableRequired().getParameterName());
            x.setParameterValue(p.getParRfAvailableRequired().getParameterValue());
            r.setParRfAvailableRequired(x);
            return r;
        }
        if (p.getParSubcarrierToBitRateRatio() != null) {
            CltuGetParameterV4.ParSubcarrierToBitRateRatio x = new CltuGetParameterV4.ParSubcarrierToBitRateRatio();
            x.setParameterName(p.getParSubcarrierToBitRateRatio().getParameterName());
            x.setParameterValue(p.getParSubcarrierToBitRateRatio().getParameterValue());
            r.setParSubcarrierToBitRateRatio(x);
            return r;
        }
        if (p.getParClcwGlobalVcId() != null) {
            GvcId gvcid = p.getParClcwGlobalVcId().getParameterValue().getCongigured();
            if (gvcid == null) {
                return null;
            }
            CltuGetParameterV4.ParGlobalVcid x = new CltuGetParameterV4.ParGlobalVcid();
            x.setParameterName(p.getParClcwGlobalVcId().getParameterName());
            x.setParameterValue(gvcid);
            r.setParGlobalVcid(x);
            return r;
        }
        if (p.getParClcwPhysicalChannel() != null) {
            BerVisibleString channel = p.getParClcwPhysicalChannel().getParameterValue().getConfigured();
            if (channel == null) {
                return null;
            }
            CltuGetParameterV4.ParClcwPhysicalChannel x = new CltuGetParameterV4.ParClcwPhysicalChannel();
            x.setParameterName(p.getParClcwPhysicalChannel().getParameterName());
            x.setParameterValue(channel);
            r.setParClcwPhysicalChannel(x);
            return r;
        }
        return null;
    }

    /**
     * The CltuGetParameterV1To3 alternative with the value of the given version 5 one; null if the value cannot be
     * expressed in that version (a CLCW parameter that is not configured, min-reporting-cycle).
     */
    public static CltuGetParameterV1To3 toV1To3(CltuGetParameter p) {
        CltuGetParameterV1To3 r = new CltuGetParameterV1To3();
        if (p.getParAcquisitionSequenceLength() != null) {
            CltuGetParameterV1To3.ParAcquisitionSequenceLength x =
                    new CltuGetParameterV1To3.ParAcquisitionSequenceLength();
            x.setParameterName(p.getParAcquisitionSequenceLength().getParameterName());
            x.setParameterValue(p.getParAcquisitionSequenceLength().getParameterValue());
            r.setParAcquisitionSequenceLength(x);
            return r;
        }
        if (p.getParBitLockRequired() != null) {
            CltuGetParameterV1To3.ParBitLockRequired x = new CltuGetParameterV1To3.ParBitLockRequired();
            x.setParameterName(p.getParBitLockRequired().getParameterName());
            x.setParameterValue(p.getParBitLockRequired().getParameterValue());
            r.setParBitLockRequired(x);
            return r;
        }
        if (p.getParDeliveryMode() != null) {
            CltuGetParameterV1To3.ParDeliveryMode x = new CltuGetParameterV1To3.ParDeliveryMode();
            x.setParameterName(p.getParDeliveryMode().getParameterName());
            x.setParameterValue(p.getParDeliveryMode().getParameterValue());
            r.setParDeliveryMode(x);
            return r;
        }
        if (p.getParCltuIdentification() != null) {
            CltuGetParameterV1To3.ParCltuIdentification x = new CltuGetParameterV1To3.ParCltuIdentification();
            x.setParameterName(p.getParCltuIdentification().getParameterName());
            x.setParameterValue(p.getParCltuIdentification().getParameterValue());
            r.setParCltuIdentification(x);
            return r;
        }
        if (p.getParEventInvocationIdentification() != null) {
            CltuGetParameterV1To3.ParEventInvocationIdentification x =
                    new CltuGetParameterV1To3.ParEventInvocationIdentification();
            x.setParameterName(p.getParEventInvocationIdentification().getParameterName());
            x.setParameterValue(p.getParEventInvocationIdentification().getParameterValue());
            r.setParEventInvocationIdentification(x);
            return r;
        }
        if (p.getParMaximumCltuLength() != null) {
            CltuGetParameterV1To3.ParMaximumCltuLength x = new CltuGetParameterV1To3.ParMaximumCltuLength();
            x.setParameterName(p.getParMaximumCltuLength().getParameterName());
            x.setParameterValue(p.getParMaximumCltuLength().getParameterValue());
            r.setParMaximumCltuLength(x);
            return r;
        }
        if (p.getParMinimumDelayTime() != null) {
            CltuGetParameterV1To3.ParMinimumDelayTime x = new CltuGetParameterV1To3.ParMinimumDelayTime();
            x.setParameterName(p.getParMinimumDelayTime().getParameterName());
            x.setParameterValue(p.getParMinimumDelayTime().getParameterValue());
            r.setParMinimumDelayTime(x);
            return r;
        }
        if (p.getParModulationFrequency() != null) {
            CltuGetParameterV1To3.ParModulationFrequency x = new CltuGetParameterV1To3.ParModulationFrequency();
            x.setParameterName(p.getParModulationFrequency().getParameterName());
            x.setParameterValue(p.getParModulationFrequency().getParameterValue());
            r.setParModulationFrequency(x);
            return r;
        }
        if (p.getParModulationIndex() != null) {
            CltuGetParameterV1To3.ParModulationIndex x = new CltuGetParameterV1To3.ParModulationIndex();
            x.setParameterName(p.getParModulationIndex().getParameterName());
            x.setParameterValue(p.getParModulationIndex().getParameterValue());
            r.setParModulationIndex(x);
            return r;
        }
        if (p.getParNotificationMode() != null) {
            CltuGetParameterV1To3.ParNotificationMode x = new CltuGetParameterV1To3.ParNotificationMode();
            x.setParameterName(p.getParNotificationMode().getParameterName());
            x.setParameterValue(p.getParNotificationMode().getParameterValue());
            r.setParNotificationMode(x);
            return r;
        }
        if (p.getParPlop1IdleSequenceLength() != null) {
            CltuGetParameterV1To3.ParPlop1IdleSequenceLength x = new CltuGetParameterV1To3.ParPlop1IdleSequenceLength();
            x.setParameterName(p.getParPlop1IdleSequenceLength().getParameterName());
            x.setParameterValue(p.getParPlop1IdleSequenceLength().getParameterValue());
            r.setParPlop1IdleSequenceLength(x);
            return r;
        }
        if (p.getParPlopInEffect() != null) {
            CltuGetParameterV1To3.ParPlopInEffect x = new CltuGetParameterV1To3.ParPlopInEffect();
            x.setParameterName(p.getParPlopInEffect().getParameterName());
            x.setParameterValue(p.getParPlopInEffect().getParameterValue());
            r.setParPlopInEffect(x);
            return r;
        }
        if (p.getParProtocolAbortMode() != null) {
            CltuGetParameterV1To3.ParProtocolAbortMode x = new CltuGetParameterV1To3.ParProtocolAbortMode();
            x.setParameterName(p.getParProtocolAbortMode().getParameterName());
            x.setParameterValue(p.getParProtocolAbortMode().getParameterValue());
            r.setParProtocolAbortMode(x);
            return r;
        }
        if (p.getParReportingCycle() != null) {
            CltuGetParameterV1To3.ParReportingCycle x = new CltuGetParameterV1To3.ParReportingCycle();
            x.setParameterName(p.getParReportingCycle().getParameterName());
            x.setParameterValue(p.getParReportingCycle().getParameterValue());
            r.setParReportingCycle(x);
            return r;
        }
        if (p.getParReturnTimeout() != null) {
            CltuGetParameterV1To3.ParReturnTimeout x = new CltuGetParameterV1To3.ParReturnTimeout();
            x.setParameterName(p.getParReturnTimeout().getParameterName());
            x.setParameterValue(p.getParReturnTimeout().getParameterValue());
            r.setParReturnTimeout(x);
            return r;
        }
        if (p.getParRfAvailableRequired() != null) {
            CltuGetParameterV1To3.ParRfAvailableRequired x = new CltuGetParameterV1To3.ParRfAvailableRequired();
            x.setParameterName(p.getParRfAvailableRequired().getParameterName());
            x.setParameterValue(p.getParRfAvailableRequired().getParameterValue());
            r.setParRfAvailableRequired(x);
            return r;
        }
        if (p.getParSubcarrierToBitRateRatio() != null) {
            CltuGetParameterV1To3.ParSubcarrierToBitRateRatio x =
                    new CltuGetParameterV1To3.ParSubcarrierToBitRateRatio();
            x.setParameterName(p.getParSubcarrierToBitRateRatio().getParameterName());
            x.setParameterValue(p.getParSubcarrierToBitRateRatio().getParameterValue());
            r.setParSubcarrierToBitRateRatio(x);
            return r;
        }
        if (p.getParClcwGlobalVcId() != null) {
            GvcId gvcid = p.getParClcwGlobalVcId().getParameterValue().getCongigured();
            if (gvcid == null) {
                return null;
            }
            CltuGetParameterV1To3.ParGlobalVcid x = new CltuGetParameterV1To3.ParGlobalVcid();
            x.setParameterName(p.getParClcwGlobalVcId().getParameterName());
            x.setParameterValue(gvcid);
            r.setParGlobalVcid(x);
            return r;
        }
        if (p.getParClcwPhysicalChannel() != null) {
            BerVisibleString channel = p.getParClcwPhysicalChannel().getParameterValue().getConfigured();
            if (channel == null) {
                return null;
            }
            CltuGetParameterV1To3.ParClcwPhysicalChannel x = new CltuGetParameterV1To3.ParClcwPhysicalChannel();
            x.setParameterName(p.getParClcwPhysicalChannel().getParameterName());
            x.setParameterValue(channel);
            r.setParClcwPhysicalChannel(x);
            return r;
        }
        return null;
    }

    /**
     * The version 5 alternative with the value of the given CltuGetParameterV4 one.
     */
    public static CltuGetParameter fromV4(CltuGetParameterV4 p) {
        CltuGetParameter r = new CltuGetParameter();
        if (p.getParAcquisitionSequenceLength() != null) {
            CltuGetParameter.ParAcquisitionSequenceLength x = new CltuGetParameter.ParAcquisitionSequenceLength();
            x.setParameterName(p.getParAcquisitionSequenceLength().getParameterName());
            x.setParameterValue(p.getParAcquisitionSequenceLength().getParameterValue());
            r.setParAcquisitionSequenceLength(x);
            return r;
        }
        if (p.getParBitLockRequired() != null) {
            CltuGetParameter.ParBitLockRequired x = new CltuGetParameter.ParBitLockRequired();
            x.setParameterName(p.getParBitLockRequired().getParameterName());
            x.setParameterValue(p.getParBitLockRequired().getParameterValue());
            r.setParBitLockRequired(x);
            return r;
        }
        if (p.getParDeliveryMode() != null) {
            CltuGetParameter.ParDeliveryMode x = new CltuGetParameter.ParDeliveryMode();
            x.setParameterName(p.getParDeliveryMode().getParameterName());
            x.setParameterValue(p.getParDeliveryMode().getParameterValue());
            r.setParDeliveryMode(x);
            return r;
        }
        if (p.getParCltuIdentification() != null) {
            CltuGetParameter.ParCltuIdentification x = new CltuGetParameter.ParCltuIdentification();
            x.setParameterName(p.getParCltuIdentification().getParameterName());
            x.setParameterValue(p.getParCltuIdentification().getParameterValue());
            r.setParCltuIdentification(x);
            return r;
        }
        if (p.getParEventInvocationIdentification() != null) {
            CltuGetParameter.ParEventInvocationIdentification x =
                    new CltuGetParameter.ParEventInvocationIdentification();
            x.setParameterName(p.getParEventInvocationIdentification().getParameterName());
            x.setParameterValue(p.getParEventInvocationIdentification().getParameterValue());
            r.setParEventInvocationIdentification(x);
            return r;
        }
        if (p.getParMaximumCltuLength() != null) {
            CltuGetParameter.ParMaximumCltuLength x = new CltuGetParameter.ParMaximumCltuLength();
            x.setParameterName(p.getParMaximumCltuLength().getParameterName());
            x.setParameterValue(p.getParMaximumCltuLength().getParameterValue());
            r.setParMaximumCltuLength(x);
            return r;
        }
        if (p.getParMinimumDelayTime() != null) {
            CltuGetParameter.ParMinimumDelayTime x = new CltuGetParameter.ParMinimumDelayTime();
            x.setParameterName(p.getParMinimumDelayTime().getParameterName());
            x.setParameterValue(p.getParMinimumDelayTime().getParameterValue());
            r.setParMinimumDelayTime(x);
            return r;
        }
        if (p.getParModulationFrequency() != null) {
            CltuGetParameter.ParModulationFrequency x = new CltuGetParameter.ParModulationFrequency();
            x.setParameterName(p.getParModulationFrequency().getParameterName());
            x.setParameterValue(p.getParModulationFrequency().getParameterValue());
            r.setParModulationFrequency(x);
            return r;
        }
        if (p.getParModulationIndex() != null) {
            CltuGetParameter.ParModulationIndex x = new CltuGetParameter.ParModulationIndex();
            x.setParameterName(p.getParModulationIndex().getParameterName());
            x.setParameterValue(p.getParModulationIndex().getParameterValue());
            r.setParModulationIndex(x);
            return r;
        }
        if (p.getParNotificationMode() != null) {
            CltuGetParameter.ParNotificationMode x = new CltuGetParameter.ParNotificationMode();
            x.setParameterName(p.getParNotificationMode().getParameterName());
            x.setParameterValue(p.getParNotificationMode().getParameterValue());
            r.setParNotificationMode(x);
            return r;
        }
        if (p.getParPlop1IdleSequenceLength() != null) {
            CltuGetParameter.ParPlop1IdleSequenceLength x = new CltuGetParameter.ParPlop1IdleSequenceLength();
            x.setParameterName(p.getParPlop1IdleSequenceLength().getParameterName());
            x.setParameterValue(p.getParPlop1IdleSequenceLength().getParameterValue());
            r.setParPlop1IdleSequenceLength(x);
            return r;
        }
        if (p.getParPlopInEffect() != null) {
            CltuGetParameter.ParPlopInEffect x = new CltuGetParameter.ParPlopInEffect();
            x.setParameterName(p.getParPlopInEffect().getParameterName());
            x.setParameterValue(p.getParPlopInEffect().getParameterValue());
            r.setParPlopInEffect(x);
            return r;
        }
        if (p.getParProtocolAbortMode() != null) {
            CltuGetParameter.ParProtocolAbortMode x = new CltuGetParameter.ParProtocolAbortMode();
            x.setParameterName(p.getParProtocolAbortMode().getParameterName());
            x.setParameterValue(p.getParProtocolAbortMode().getParameterValue());
            r.setParProtocolAbortMode(x);
            return r;
        }
        if (p.getParReportingCycle() != null) {
            CltuGetParameter.ParReportingCycle x = new CltuGetParameter.ParReportingCycle();
            x.setParameterName(p.getParReportingCycle().getParameterName());
            x.setParameterValue(p.getParReportingCycle().getParameterValue());
            r.setParReportingCycle(x);
            return r;
        }
        if (p.getParReturnTimeout() != null) {
            CltuGetParameter.ParReturnTimeout x = new CltuGetParameter.ParReturnTimeout();
            x.setParameterName(p.getParReturnTimeout().getParameterName());
            x.setParameterValue(p.getParReturnTimeout().getParameterValue());
            r.setParReturnTimeout(x);
            return r;
        }
        if (p.getParRfAvailableRequired() != null) {
            CltuGetParameter.ParRfAvailableRequired x = new CltuGetParameter.ParRfAvailableRequired();
            x.setParameterName(p.getParRfAvailableRequired().getParameterName());
            x.setParameterValue(p.getParRfAvailableRequired().getParameterValue());
            r.setParRfAvailableRequired(x);
            return r;
        }
        if (p.getParSubcarrierToBitRateRatio() != null) {
            CltuGetParameter.ParSubcarrierToBitRateRatio x = new CltuGetParameter.ParSubcarrierToBitRateRatio();
            x.setParameterName(p.getParSubcarrierToBitRateRatio().getParameterName());
            x.setParameterValue(p.getParSubcarrierToBitRateRatio().getParameterValue());
            r.setParSubcarrierToBitRateRatio(x);
            return r;
        }
        if (p.getParGlobalVcid() != null) {
            ClcwGvcId gvcid = new ClcwGvcId();
            gvcid.setCongigured(p.getParGlobalVcid().getParameterValue());
            CltuGetParameter.ParClcwGlobalVcId x = new CltuGetParameter.ParClcwGlobalVcId();
            x.setParameterName(p.getParGlobalVcid().getParameterName());
            x.setParameterValue(gvcid);
            r.setParClcwGlobalVcId(x);
            return r;
        }
        if (p.getParClcwPhysicalChannel() != null) {
            ClcwPhysicalChannel channel = new ClcwPhysicalChannel();
            channel.setConfigured(p.getParClcwPhysicalChannel().getParameterValue());
            CltuGetParameter.ParClcwPhysicalChannel x = new CltuGetParameter.ParClcwPhysicalChannel();
            x.setParameterName(p.getParClcwPhysicalChannel().getParameterName());
            x.setParameterValue(channel);
            r.setParClcwPhysicalChannel(x);
            return r;
        }
        throw new SleException("no alternative selected in " + p);
    }

    /**
     * The version 5 alternative with the value of the given CltuGetParameterV1To3 one.
     */
    public static CltuGetParameter fromV1To3(CltuGetParameterV1To3 p) {
        CltuGetParameter r = new CltuGetParameter();
        if (p.getParAcquisitionSequenceLength() != null) {
            CltuGetParameter.ParAcquisitionSequenceLength x = new CltuGetParameter.ParAcquisitionSequenceLength();
            x.setParameterName(p.getParAcquisitionSequenceLength().getParameterName());
            x.setParameterValue(p.getParAcquisitionSequenceLength().getParameterValue());
            r.setParAcquisitionSequenceLength(x);
            return r;
        }
        if (p.getParBitLockRequired() != null) {
            CltuGetParameter.ParBitLockRequired x = new CltuGetParameter.ParBitLockRequired();
            x.setParameterName(p.getParBitLockRequired().getParameterName());
            x.setParameterValue(p.getParBitLockRequired().getParameterValue());
            r.setParBitLockRequired(x);
            return r;
        }
        if (p.getParDeliveryMode() != null) {
            CltuGetParameter.ParDeliveryMode x = new CltuGetParameter.ParDeliveryMode();
            x.setParameterName(p.getParDeliveryMode().getParameterName());
            x.setParameterValue(p.getParDeliveryMode().getParameterValue());
            r.setParDeliveryMode(x);
            return r;
        }
        if (p.getParCltuIdentification() != null) {
            CltuGetParameter.ParCltuIdentification x = new CltuGetParameter.ParCltuIdentification();
            x.setParameterName(p.getParCltuIdentification().getParameterName());
            x.setParameterValue(p.getParCltuIdentification().getParameterValue());
            r.setParCltuIdentification(x);
            return r;
        }
        if (p.getParEventInvocationIdentification() != null) {
            CltuGetParameter.ParEventInvocationIdentification x =
                    new CltuGetParameter.ParEventInvocationIdentification();
            x.setParameterName(p.getParEventInvocationIdentification().getParameterName());
            x.setParameterValue(p.getParEventInvocationIdentification().getParameterValue());
            r.setParEventInvocationIdentification(x);
            return r;
        }
        if (p.getParMaximumCltuLength() != null) {
            CltuGetParameter.ParMaximumCltuLength x = new CltuGetParameter.ParMaximumCltuLength();
            x.setParameterName(p.getParMaximumCltuLength().getParameterName());
            x.setParameterValue(p.getParMaximumCltuLength().getParameterValue());
            r.setParMaximumCltuLength(x);
            return r;
        }
        if (p.getParMinimumDelayTime() != null) {
            CltuGetParameter.ParMinimumDelayTime x = new CltuGetParameter.ParMinimumDelayTime();
            x.setParameterName(p.getParMinimumDelayTime().getParameterName());
            x.setParameterValue(p.getParMinimumDelayTime().getParameterValue());
            r.setParMinimumDelayTime(x);
            return r;
        }
        if (p.getParModulationFrequency() != null) {
            CltuGetParameter.ParModulationFrequency x = new CltuGetParameter.ParModulationFrequency();
            x.setParameterName(p.getParModulationFrequency().getParameterName());
            x.setParameterValue(p.getParModulationFrequency().getParameterValue());
            r.setParModulationFrequency(x);
            return r;
        }
        if (p.getParModulationIndex() != null) {
            CltuGetParameter.ParModulationIndex x = new CltuGetParameter.ParModulationIndex();
            x.setParameterName(p.getParModulationIndex().getParameterName());
            x.setParameterValue(p.getParModulationIndex().getParameterValue());
            r.setParModulationIndex(x);
            return r;
        }
        if (p.getParNotificationMode() != null) {
            CltuGetParameter.ParNotificationMode x = new CltuGetParameter.ParNotificationMode();
            x.setParameterName(p.getParNotificationMode().getParameterName());
            x.setParameterValue(p.getParNotificationMode().getParameterValue());
            r.setParNotificationMode(x);
            return r;
        }
        if (p.getParPlop1IdleSequenceLength() != null) {
            CltuGetParameter.ParPlop1IdleSequenceLength x = new CltuGetParameter.ParPlop1IdleSequenceLength();
            x.setParameterName(p.getParPlop1IdleSequenceLength().getParameterName());
            x.setParameterValue(p.getParPlop1IdleSequenceLength().getParameterValue());
            r.setParPlop1IdleSequenceLength(x);
            return r;
        }
        if (p.getParPlopInEffect() != null) {
            CltuGetParameter.ParPlopInEffect x = new CltuGetParameter.ParPlopInEffect();
            x.setParameterName(p.getParPlopInEffect().getParameterName());
            x.setParameterValue(p.getParPlopInEffect().getParameterValue());
            r.setParPlopInEffect(x);
            return r;
        }
        if (p.getParProtocolAbortMode() != null) {
            CltuGetParameter.ParProtocolAbortMode x = new CltuGetParameter.ParProtocolAbortMode();
            x.setParameterName(p.getParProtocolAbortMode().getParameterName());
            x.setParameterValue(p.getParProtocolAbortMode().getParameterValue());
            r.setParProtocolAbortMode(x);
            return r;
        }
        if (p.getParReportingCycle() != null) {
            CltuGetParameter.ParReportingCycle x = new CltuGetParameter.ParReportingCycle();
            x.setParameterName(p.getParReportingCycle().getParameterName());
            x.setParameterValue(p.getParReportingCycle().getParameterValue());
            r.setParReportingCycle(x);
            return r;
        }
        if (p.getParReturnTimeout() != null) {
            CltuGetParameter.ParReturnTimeout x = new CltuGetParameter.ParReturnTimeout();
            x.setParameterName(p.getParReturnTimeout().getParameterName());
            x.setParameterValue(p.getParReturnTimeout().getParameterValue());
            r.setParReturnTimeout(x);
            return r;
        }
        if (p.getParRfAvailableRequired() != null) {
            CltuGetParameter.ParRfAvailableRequired x = new CltuGetParameter.ParRfAvailableRequired();
            x.setParameterName(p.getParRfAvailableRequired().getParameterName());
            x.setParameterValue(p.getParRfAvailableRequired().getParameterValue());
            r.setParRfAvailableRequired(x);
            return r;
        }
        if (p.getParSubcarrierToBitRateRatio() != null) {
            CltuGetParameter.ParSubcarrierToBitRateRatio x = new CltuGetParameter.ParSubcarrierToBitRateRatio();
            x.setParameterName(p.getParSubcarrierToBitRateRatio().getParameterName());
            x.setParameterValue(p.getParSubcarrierToBitRateRatio().getParameterValue());
            r.setParSubcarrierToBitRateRatio(x);
            return r;
        }
        if (p.getParGlobalVcid() != null) {
            ClcwGvcId gvcid = new ClcwGvcId();
            gvcid.setCongigured(p.getParGlobalVcid().getParameterValue());
            CltuGetParameter.ParClcwGlobalVcId x = new CltuGetParameter.ParClcwGlobalVcId();
            x.setParameterName(p.getParGlobalVcid().getParameterName());
            x.setParameterValue(gvcid);
            r.setParClcwGlobalVcId(x);
            return r;
        }
        if (p.getParClcwPhysicalChannel() != null) {
            ClcwPhysicalChannel channel = new ClcwPhysicalChannel();
            channel.setConfigured(p.getParClcwPhysicalChannel().getParameterValue());
            CltuGetParameter.ParClcwPhysicalChannel x = new CltuGetParameter.ParClcwPhysicalChannel();
            x.setParameterName(p.getParClcwPhysicalChannel().getParameterName());
            x.setParameterValue(channel);
            r.setParClcwPhysicalChannel(x);
            return r;
        }
        throw new SleException("no alternative selected in " + p);
    }

    /**
     * The RcfGetParameterV6 alternative with the value of the given version 5 one; null for a requested GVCID that is
     * 'undefined', which version 6 does not have (the provider reports the first permitted GVCID before START).
     */
    public static RcfGetParameterV6 toV6(RcfGetParameter p) {
        RcfGetParameterV6 r = new RcfGetParameterV6();
        if (p.getParBufferSize() != null) {
            RcfGetParameterV6.ParBufferSize x = new RcfGetParameterV6.ParBufferSize();
            x.setParameterName(p.getParBufferSize().getParameterName());
            x.setParameterValue(p.getParBufferSize().getParameterValue());
            r.setParBufferSize(x);
            return r;
        }
        if (p.getParDeliveryMode() != null) {
            RcfGetParameterV6.ParDeliveryMode x = new RcfGetParameterV6.ParDeliveryMode();
            x.setParameterName(p.getParDeliveryMode().getParameterName());
            x.setParameterValue(p.getParDeliveryMode().getParameterValue());
            r.setParDeliveryMode(x);
            return r;
        }
        if (p.getParLatencyLimit() != null) {
            RcfGetParameter.ParLatencyLimit.ParameterValue v = p.getParLatencyLimit().getParameterValue();
            RcfGetParameterV6.ParLatencyLimit.ParameterValue latency =
                    new RcfGetParameterV6.ParLatencyLimit.ParameterValue();
            latency.setOnline(v.getOnline());
            latency.setOffline(v.getOffline());
            RcfGetParameterV6.ParLatencyLimit x = new RcfGetParameterV6.ParLatencyLimit();
            x.setParameterName(p.getParLatencyLimit().getParameterName());
            x.setParameterValue(latency);
            r.setParLatencyLimit(x);
            return r;
        }
        if (p.getParMinReportingCycle() != null) {
            RcfGetParameterV6.ParMinReportingCycle x = new RcfGetParameterV6.ParMinReportingCycle();
            x.setParameterName(p.getParMinReportingCycle().getParameterName());
            x.setParameterValue(p.getParMinReportingCycle().getParameterValue());
            r.setParMinReportingCycle(x);
            return r;
        }
        if (p.getParPermittedGvcidSet() != null) {
            RcfGetParameterV6.ParPermittedGvcidSet x = new RcfGetParameterV6.ParPermittedGvcidSet();
            x.setParameterName(p.getParPermittedGvcidSet().getParameterName());
            x.setParameterValue(p.getParPermittedGvcidSet().getParameterValue());
            r.setParPermittedGvcidSet(x);
            return r;
        }
        if (p.getParReportingCycle() != null) {
            RcfGetParameterV6.ParReportingCycle x = new RcfGetParameterV6.ParReportingCycle();
            x.setParameterName(p.getParReportingCycle().getParameterName());
            x.setParameterValue(p.getParReportingCycle().getParameterValue());
            r.setParReportingCycle(x);
            return r;
        }
        if (p.getParReqGvcId() != null) {
            if (p.getParReqGvcId().getParameterValue().getGvcid() == null) {
                return null;
            }
            RcfGetParameterV6.ParReqGvcId x = new RcfGetParameterV6.ParReqGvcId();
            x.setParameterName(p.getParReqGvcId().getParameterName());
            x.setParameterValue(p.getParReqGvcId().getParameterValue().getGvcid());
            r.setParReqGvcId(x);
            return r;
        }
        if (p.getParReturnTimeout() != null) {
            RcfGetParameterV6.ParReturnTimeout x = new RcfGetParameterV6.ParReturnTimeout();
            x.setParameterName(p.getParReturnTimeout().getParameterName());
            x.setParameterValue(p.getParReturnTimeout().getParameterValue());
            r.setParReturnTimeout(x);
            return r;
        }
        throw new SleException("no alternative selected in " + p);
    }

    /**
     * The version 5 alternative with the value of the given RcfGetParameterV6 one.
     */
    public static RcfGetParameter fromV6(RcfGetParameterV6 p) {
        RcfGetParameter r = new RcfGetParameter();
        if (p.getParBufferSize() != null) {
            RcfGetParameter.ParBufferSize x = new RcfGetParameter.ParBufferSize();
            x.setParameterName(p.getParBufferSize().getParameterName());
            x.setParameterValue(p.getParBufferSize().getParameterValue());
            r.setParBufferSize(x);
            return r;
        }
        if (p.getParDeliveryMode() != null) {
            RcfGetParameter.ParDeliveryMode x = new RcfGetParameter.ParDeliveryMode();
            x.setParameterName(p.getParDeliveryMode().getParameterName());
            x.setParameterValue(p.getParDeliveryMode().getParameterValue());
            r.setParDeliveryMode(x);
            return r;
        }
        if (p.getParLatencyLimit() != null) {
            RcfGetParameterV6.ParLatencyLimit.ParameterValue v = p.getParLatencyLimit().getParameterValue();
            RcfGetParameter.ParLatencyLimit.ParameterValue latency = new RcfGetParameter.ParLatencyLimit.ParameterValue();
            latency.setOnline(v.getOnline());
            latency.setOffline(v.getOffline());
            RcfGetParameter.ParLatencyLimit x = new RcfGetParameter.ParLatencyLimit();
            x.setParameterName(p.getParLatencyLimit().getParameterName());
            x.setParameterValue(latency);
            r.setParLatencyLimit(x);
            return r;
        }
        if (p.getParMinReportingCycle() != null) {
            RcfGetParameter.ParMinReportingCycle x = new RcfGetParameter.ParMinReportingCycle();
            x.setParameterName(p.getParMinReportingCycle().getParameterName());
            x.setParameterValue(p.getParMinReportingCycle().getParameterValue());
            r.setParMinReportingCycle(x);
            return r;
        }
        if (p.getParPermittedGvcidSet() != null) {
            RcfGetParameter.ParPermittedGvcidSet x = new RcfGetParameter.ParPermittedGvcidSet();
            x.setParameterName(p.getParPermittedGvcidSet().getParameterName());
            x.setParameterValue(p.getParPermittedGvcidSet().getParameterValue());
            r.setParPermittedGvcidSet(x);
            return r;
        }
        if (p.getParReportingCycle() != null) {
            RcfGetParameter.ParReportingCycle x = new RcfGetParameter.ParReportingCycle();
            x.setParameterName(p.getParReportingCycle().getParameterName());
            x.setParameterValue(p.getParReportingCycle().getParameterValue());
            r.setParReportingCycle(x);
            return r;
        }
        if (p.getParReqGvcId() != null) {
            RequestedGvcId requested = new RequestedGvcId();
            requested.setGvcid(p.getParReqGvcId().getParameterValue());
            RcfGetParameter.ParReqGvcId x = new RcfGetParameter.ParReqGvcId();
            x.setParameterName(p.getParReqGvcId().getParameterName());
            x.setParameterValue(requested);
            r.setParReqGvcId(x);
            return r;
        }
        if (p.getParReturnTimeout() != null) {
            RcfGetParameter.ParReturnTimeout x = new RcfGetParameter.ParReturnTimeout();
            x.setParameterName(p.getParReturnTimeout().getParameterName());
            x.setParameterValue(p.getParReturnTimeout().getParameterValue());
            r.setParReturnTimeout(x);
            return r;
        }
        throw new SleException("no alternative selected in " + p);
    }

    /**
     * The RcfGetParameterV2To4 alternative with the value of the given version 5 one; null for min-reporting-cycle,
     * which these versions do not have.
     */
    public static RcfGetParameterV2To4 toV2To4(RcfGetParameter p) {
        RcfGetParameterV2To4 r = new RcfGetParameterV2To4();
        if (p.getParBufferSize() != null) {
            RcfGetParameterV2To4.ParBufferSize x = new RcfGetParameterV2To4.ParBufferSize();
            x.setParameterName(p.getParBufferSize().getParameterName());
            x.setParameterValue(p.getParBufferSize().getParameterValue());
            r.setParBufferSize(x);
            return r;
        }
        if (p.getParDeliveryMode() != null) {
            RcfGetParameterV2To4.ParDeliveryMode x = new RcfGetParameterV2To4.ParDeliveryMode();
            x.setParameterName(p.getParDeliveryMode().getParameterName());
            x.setParameterValue(p.getParDeliveryMode().getParameterValue());
            r.setParDeliveryMode(x);
            return r;
        }
        if (p.getParReportingCycle() != null) {
            RcfGetParameterV2To4.ParReportingCycle x = new RcfGetParameterV2To4.ParReportingCycle();
            x.setParameterName(p.getParReportingCycle().getParameterName());
            x.setParameterValue(p.getParReportingCycle().getParameterValue());
            r.setParReportingCycle(x);
            return r;
        }
        if (p.getParReqGvcId() != null) {
            RcfGetParameterV2To4.ParReqGvcId x = new RcfGetParameterV2To4.ParReqGvcId();
            x.setParameterName(p.getParReqGvcId().getParameterName());
            x.setParameterValue(p.getParReqGvcId().getParameterValue());
            r.setParReqGvcId(x);
            return r;
        }
        if (p.getParReturnTimeout() != null) {
            RcfGetParameterV2To4.ParReturnTimeout x = new RcfGetParameterV2To4.ParReturnTimeout();
            x.setParameterName(p.getParReturnTimeout().getParameterName());
            x.setParameterValue(p.getParReturnTimeout().getParameterValue());
            r.setParReturnTimeout(x);
            return r;
        }
        if (p.getParLatencyLimit() != null) {
            RcfGetParameter.ParLatencyLimit.ParameterValue v = p.getParLatencyLimit().getParameterValue();
            RcfGetParameterV2To4.ParLatencyLimit.ParameterValue latency =
                    new RcfGetParameterV2To4.ParLatencyLimit.ParameterValue();
            latency.setOnline(v.getOnline());
            latency.setOffline(v.getOffline());
            RcfGetParameterV2To4.ParLatencyLimit x = new RcfGetParameterV2To4.ParLatencyLimit();
            x.setParameterName(p.getParLatencyLimit().getParameterName());
            x.setParameterValue(latency);
            r.setParLatencyLimit(x);
            return r;
        }
        if (p.getParPermittedGvcidSet() != null) {
            GvcIdSetV1To4 set = new GvcIdSetV1To4();
            for (MasterChannelComposition mc : p.getParPermittedGvcidSet().getParameterValue()
                    .getMasterChannelComposition()) {
                MasterChannelCompositionV1To4 mcv = new MasterChannelCompositionV1To4();
                mcv.setSpacecraftId(mc.getSpacecraftId());
                mcv.setVersionNumber(mc.getVersionNumber());
                MasterChannelCompositionV1To4.McOrVcList list = new MasterChannelCompositionV1To4.McOrVcList();
                if (mc.getMcOrVcList().getMasterChannel() != null) {
                    list.setMasterChannel(mc.getMcOrVcList().getMasterChannel());
                } else {
                    MasterChannelCompositionV1To4.McOrVcList.VcList vcs =
                            new MasterChannelCompositionV1To4.McOrVcList.VcList();
                    vcs.getVcId().addAll(mc.getMcOrVcList().getVcList().getVcId());
                    list.setVcList(vcs);
                }
                mcv.setMcOrVcList(list);
                set.getMasterChannelCompositionV1To4().add(mcv);
            }
            RcfGetParameterV2To4.ParPermittedGvcidSet x = new RcfGetParameterV2To4.ParPermittedGvcidSet();
            x.setParameterName(p.getParPermittedGvcidSet().getParameterName());
            x.setParameterValue(set);
            r.setParPermittedGvcidSet(x);
            return r;
        }
        return null;
    }

    /**
     * The version 5 alternative with the value of the given RcfGetParameterV2To4 one.
     */
    public static RcfGetParameter fromV2To4(RcfGetParameterV2To4 p) {
        RcfGetParameter r = new RcfGetParameter();
        if (p.getParBufferSize() != null) {
            RcfGetParameter.ParBufferSize x = new RcfGetParameter.ParBufferSize();
            x.setParameterName(p.getParBufferSize().getParameterName());
            x.setParameterValue(p.getParBufferSize().getParameterValue());
            r.setParBufferSize(x);
            return r;
        }
        if (p.getParDeliveryMode() != null) {
            RcfGetParameter.ParDeliveryMode x = new RcfGetParameter.ParDeliveryMode();
            x.setParameterName(p.getParDeliveryMode().getParameterName());
            x.setParameterValue(p.getParDeliveryMode().getParameterValue());
            r.setParDeliveryMode(x);
            return r;
        }
        if (p.getParReportingCycle() != null) {
            RcfGetParameter.ParReportingCycle x = new RcfGetParameter.ParReportingCycle();
            x.setParameterName(p.getParReportingCycle().getParameterName());
            x.setParameterValue(p.getParReportingCycle().getParameterValue());
            r.setParReportingCycle(x);
            return r;
        }
        if (p.getParReqGvcId() != null) {
            RcfGetParameter.ParReqGvcId x = new RcfGetParameter.ParReqGvcId();
            x.setParameterName(p.getParReqGvcId().getParameterName());
            x.setParameterValue(p.getParReqGvcId().getParameterValue());
            r.setParReqGvcId(x);
            return r;
        }
        if (p.getParReturnTimeout() != null) {
            RcfGetParameter.ParReturnTimeout x = new RcfGetParameter.ParReturnTimeout();
            x.setParameterName(p.getParReturnTimeout().getParameterName());
            x.setParameterValue(p.getParReturnTimeout().getParameterValue());
            r.setParReturnTimeout(x);
            return r;
        }
        if (p.getParLatencyLimit() != null) {
            RcfGetParameterV2To4.ParLatencyLimit.ParameterValue v = p.getParLatencyLimit().getParameterValue();
            RcfGetParameter.ParLatencyLimit.ParameterValue latency =
                    new RcfGetParameter.ParLatencyLimit.ParameterValue();
            latency.setOnline(v.getOnline());
            latency.setOffline(v.getOffline());
            RcfGetParameter.ParLatencyLimit x = new RcfGetParameter.ParLatencyLimit();
            x.setParameterName(p.getParLatencyLimit().getParameterName());
            x.setParameterValue(latency);
            r.setParLatencyLimit(x);
            return r;
        }
        if (p.getParPermittedGvcidSet() != null) {
            GvcIdSet set = new GvcIdSet();
            for (MasterChannelCompositionV1To4 mcv : p.getParPermittedGvcidSet().getParameterValue()
                    .getMasterChannelCompositionV1To4()) {
                MasterChannelComposition mc = new MasterChannelComposition();
                mc.setSpacecraftId(mcv.getSpacecraftId());
                mc.setVersionNumber(mcv.getVersionNumber());
                MasterChannelComposition.McOrVcList list = new MasterChannelComposition.McOrVcList();
                if (mcv.getMcOrVcList().getMasterChannel() != null) {
                    list.setMasterChannel(mcv.getMcOrVcList().getMasterChannel());
                } else {
                    MasterChannelComposition.McOrVcList.VcList vcs =
                            new MasterChannelComposition.McOrVcList.VcList();
                    vcs.getVcId().addAll(mcv.getMcOrVcList().getVcList().getVcId());
                    list.setVcList(vcs);
                }
                mc.setMcOrVcList(list);
                set.getMasterChannelComposition().add(mc);
            }
            RcfGetParameter.ParPermittedGvcidSet x = new RcfGetParameter.ParPermittedGvcidSet();
            x.setParameterName(p.getParPermittedGvcidSet().getParameterName());
            x.setParameterValue(set);
            r.setParPermittedGvcidSet(x);
            return r;
        }
        throw new SleException("no alternative selected in " + p);
    }
}
