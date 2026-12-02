package org.yamcs.jsle.provider;

import static org.yamcs.jsle.Constants.BER_NULL;

import java.nio.charset.StandardCharsets;

import org.yamcs.jsle.Constants.DeliveryMode;
import org.yamcs.jsle.Constants.NotificationMode;
import org.yamcs.jsle.GVCID;
import org.yamcs.jsle.ParameterName;

import com.beanit.jasn1.ber.types.BerInteger;
import com.beanit.jasn1.ber.types.string.BerVisibleString;

import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuGetParameterReturn;
import ccsds.sle.transfer.service.cltu.structures.ClcwGvcId;
import ccsds.sle.transfer.service.cltu.structures.ClcwPhysicalChannel;
import ccsds.sle.transfer.service.cltu.structures.CltuDeliveryMode;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParAcquisitionSequenceLength;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParBitLockRequired;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParClcwGlobalVcId;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParClcwPhysicalChannel;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParCltuIdentification;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParDeliveryMode;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParEventInvocationIdentification;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParMaximumCltuLength;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParMinReportingCycle;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParMinimumDelayTime;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParModulationFrequency;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParModulationIndex;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParNotificationMode;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParPlop1IdleSequenceLength;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParPlopInEffect;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParProtocolAbortMode;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParReportingCycle;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParReturnTimeout;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParRfAvailableRequired;
import ccsds.sle.transfer.service.cltu.structures.CltuGetParameter.ParSubcarrierToBitRateRatio;
import ccsds.sle.transfer.service.cltu.structures.CltuIdentification;
import ccsds.sle.transfer.service.cltu.structures.CltuParameterName;
import ccsds.sle.transfer.service.cltu.structures.CurrentReportingCycle;
import ccsds.sle.transfer.service.cltu.structures.DiagnosticCltuGetParameter;
import ccsds.sle.transfer.service.cltu.structures.EventInvocationId;
import ccsds.sle.transfer.service.cltu.structures.GvcId;
import ccsds.sle.transfer.service.cltu.structures.ModulationFrequency;
import ccsds.sle.transfer.service.cltu.structures.ModulationIndex;
import ccsds.sle.transfer.service.cltu.structures.SubcarrierDivisor;
import ccsds.sle.transfer.service.cltu.structures.TimeoutPeriod;
import ccsds.sle.transfer.service.cltu.structures.VcId;
import ccsds.sle.transfer.service.common.pdus.ReportingCycle;
import ccsds.sle.transfer.service.common.types.Duration;
import ccsds.sle.transfer.service.common.types.IntPosShort;
import ccsds.sle.transfer.service.common.types.IntUnsignedShort;

/**
 * The CLTU parameters a user can read with GET-PARAMETER (CCSDS 912.1-B-4 table 3-15).
 * <p>
 * The service instance configuration is set here. It describes the link the CLTUs are radiated on; this provider
 * hands the CLTUs to a {@link FrameSink} and does not use these values itself, so set them to what the link has. The
 * values that change during the association (expected CLTU and event invocation identifications, reporting cycle,
 * protocol-abort-mode, minimum delay time) and those of the provider (min-reporting-cycle, return-timeout-period) are
 * taken from where they are kept when a GET-PARAMETER arrives.
 */
public class CltuParameters {
    private int acquisitionSequenceLength = 16;
    private boolean bitLockRequired = false;
    private boolean rfAvailableRequired = false;
    private GVCID clcwGlobalVcId;
    private String clcwPhysicalChannel;
    private int maximumCltuLength = 4096;
    private long modulationFrequency = 160000;
    private int modulationIndex = 1000;
    private int subcarrierToBitRateRatio = 8;
    private NotificationMode notificationMode = NotificationMode.IMMEDIATE;
    private int plopInEffect = 0;
    private int plop1IdleSequenceLength = 0;

    /**
     * The length in octets of the acquisition sequence, 0 to 65535; default 16.
     */
    public void setAcquisitionSequenceLength(int acquisitionSequenceLength) {
        this.acquisitionSequenceLength = checkRange("acquisition sequence length", acquisitionSequenceLength, 0,
                65535);
    }

    /**
     * Whether the 'No Bit Lock' flag of the CLCW must be false for production to be operational; default no.
     */
    public void setBitLockRequired(boolean bitLockRequired) {
        this.bitLockRequired = bitLockRequired;
    }

    /**
     * Whether the 'No RF Available' flag of the CLCW must be false for production to be operational; default no.
     */
    public void setRfAvailableRequired(boolean rfAvailableRequired) {
        this.rfAvailableRequired = rfAvailableRequired;
    }

    /**
     * The master or virtual channel (virtual channel id -1 for a master channel) whose CLCW is used; default not
     * configured. Versions 1 to 4 have no 'not configured': there, GET-PARAMETER of the parameter is answered with
     * 'other reason' while it is not set.
     */
    public void setClcwGlobalVcId(GVCID clcwGlobalVcId) {
        this.clcwGlobalVcId = clcwGlobalVcId;
    }

    /**
     * The RF return channel that carries the CLCW, 1 to 32 characters; default not configured (see
     * {@link #setClcwGlobalVcId(GVCID)} for versions 1 to 4).
     */
    public void setClcwPhysicalChannel(String clcwPhysicalChannel) {
        if (clcwPhysicalChannel != null && (clcwPhysicalChannel.isEmpty() || clcwPhysicalChannel.length() > 32)) {
            throw new IllegalArgumentException("the CLCW physical channel must have 1 to 32 characters");
        }
        this.clcwPhysicalChannel = clcwPhysicalChannel;
    }

    /**
     * The longest CLTU in octets, 12 to 4096; default 4096. This provider does not check it.
     */
    public void setMaximumCltuLength(int maximumCltuLength) {
        this.maximumCltuLength = checkRange("maximum CLTU length", maximumCltuLength, 12, 4096);
    }

    public int getMaximumCltuLength() {
        return maximumCltuLength;
    }

    /**
     * The subcarrier frequency, or that of direct modulation on the carrier, in tenths of Hertz; default 160000 (16
     * kHz).
     */
    public void setModulationFrequency(long modulationFrequency) {
        if (modulationFrequency < 1 || modulationFrequency > 4294967295L) {
            throw new IllegalArgumentException("modulation frequency out of range: " + modulationFrequency);
        }
        this.modulationFrequency = modulationFrequency;
    }

    /**
     * The modulation index in milliradians, 1 to 65535; default 1000.
     */
    public void setModulationIndex(int modulationIndex) {
        this.modulationIndex = checkRange("modulation index", modulationIndex, 1, 65535);
    }

    /**
     * The ratio of the subcarrier frequency to the bit rate, 1 to 65535 (1 when the carrier is modulated directly);
     * default 8.
     */
    public void setSubcarrierToBitRateRatio(int subcarrierToBitRateRatio) {
        this.subcarrierToBitRateRatio = checkRange("subcarrier to bit rate ratio", subcarrierToBitRateRatio, 1,
                65535);
    }

    public void setNotificationMode(NotificationMode notificationMode) {
        this.notificationMode = notificationMode;
    }

    /**
     * 0 for PLOP-1 (default), 1 for PLOP-2.
     */
    public void setPlopInEffect(int plopInEffect) {
        this.plopInEffect = checkRange("PLOP in effect", plopInEffect, 0, 1);
    }

    /**
     * The length in octets of the idle sequence of PLOP-1, 0 to 65535; default 0.
     */
    public void setPlop1IdleSequenceLength(int plop1IdleSequenceLength) {
        this.plop1IdleSequenceLength = checkRange("PLOP-1 idle sequence length", plop1IdleSequenceLength, 0, 65535);
    }

    /**
     * The values that the service keeps; read when a GET-PARAMETER arrives.
     */
    interface ServiceState {
        long expectedCltuId();

        long expectedEventInvocationId();

        int protocolAbortMode();

        long minimumDelayTimeMicrosec();
    }

    /**
     * Builds the result of a GET-PARAMETER as in version 5.
     */
    CltuGetParameterReturn.Result getParameter(CltuParameterName cltuPara, SleProvider provider, ServiceState service) {
        CltuGetParameterReturn.Result res = new CltuGetParameterReturn.Result();
        CltuGetParameter positiveResult = new CltuGetParameter();
        ParameterName name = parameterName(cltuPara.intValue(), provider.getVersionNumber());
        boolean known = name != null;
        if (known) {
            switch (name) {
            case acquisitionSequenceLength:
                ParAcquisitionSequenceLength pasl = new ParAcquisitionSequenceLength();
                pasl.setParameterName(cltuPara);
                pasl.setParameterValue(new IntUnsignedShort(acquisitionSequenceLength));
                positiveResult.setParAcquisitionSequenceLength(pasl);
                break;
            case bitLockRequired:
                ParBitLockRequired pblr = new ParBitLockRequired();
                pblr.setParameterName(cltuPara);
                pblr.setParameterValue(yesNo(bitLockRequired));
                positiveResult.setParBitLockRequired(pblr);
                break;
            case clcwGlobalVcId:
                ClcwGvcId gvcid = new ClcwGvcId();
                if (clcwGlobalVcId == null) {
                    gvcid.setNotConfigured(BER_NULL);
                } else {
                    gvcid.setCongigured(gvcId(clcwGlobalVcId));
                }
                ParClcwGlobalVcId parClcwGlobalVcId = new ParClcwGlobalVcId();
                parClcwGlobalVcId.setParameterName(cltuPara);
                parClcwGlobalVcId.setParameterValue(gvcid);
                positiveResult.setParClcwGlobalVcId(parClcwGlobalVcId);
                break;
            case clcwPhysicalChannel:
                ClcwPhysicalChannel channel = new ClcwPhysicalChannel();
                if (clcwPhysicalChannel == null) {
                    channel.setNotConfigured(BER_NULL);
                } else {
                    channel.setConfigured(
                            new BerVisibleString(clcwPhysicalChannel.getBytes(StandardCharsets.US_ASCII)));
                }
                ParClcwPhysicalChannel parClcwPhysicalChannel = new ParClcwPhysicalChannel();
                parClcwPhysicalChannel.setParameterName(cltuPara);
                parClcwPhysicalChannel.setParameterValue(channel);
                positiveResult.setParClcwPhysicalChannel(parClcwPhysicalChannel);
                break;
            case deliveryMode:
                ParDeliveryMode parDeliveryMode = new ParDeliveryMode();
                parDeliveryMode.setParameterName(cltuPara);
                parDeliveryMode.setParameterValue(new CltuDeliveryMode(DeliveryMode.fwdOnline.id()));
                positiveResult.setParDeliveryMode(parDeliveryMode);
                break;
            case expectedSlduIdentification:
                ParCltuIdentification parCltuIdentification = new ParCltuIdentification();
                parCltuIdentification.setParameterName(cltuPara);
                parCltuIdentification.setParameterValue(new CltuIdentification(service.expectedCltuId()));
                positiveResult.setParCltuIdentification(parCltuIdentification);
                break;
            case expectedEventInvocationIdentification:
                ParEventInvocationIdentification parEventInvocationIdentification = new ParEventInvocationIdentification();
                parEventInvocationIdentification.setParameterName(cltuPara);
                parEventInvocationIdentification
                        .setParameterValue(new EventInvocationId(service.expectedEventInvocationId()));
                positiveResult.setParEventInvocationIdentification(parEventInvocationIdentification);
                break;
            case maximumSlduLength:
                ParMaximumCltuLength parMaximumCltuLength = new ParMaximumCltuLength();
                parMaximumCltuLength.setParameterName(cltuPara);
                parMaximumCltuLength.setParameterValue(new BerInteger(maximumCltuLength));
                positiveResult.setParMaximumCltuLength(parMaximumCltuLength);
                break;
            case minimumDelayTime:
                ParMinimumDelayTime parMinimumDelayTime = new ParMinimumDelayTime();
                parMinimumDelayTime.setParameterName(cltuPara);
                parMinimumDelayTime.setParameterValue(new Duration(service.minimumDelayTimeMicrosec()));
                positiveResult.setParMinimumDelayTime(parMinimumDelayTime);
                break;
            case minReportingCycle:
                ParMinReportingCycle parMinReportingCycle = new ParMinReportingCycle();
                parMinReportingCycle.setParameterName(cltuPara);
                parMinReportingCycle.setParameterValue(new IntPosShort(provider.getMinReportingCycle()));
                positiveResult.setParMinReportingCycle(parMinReportingCycle);
                break;
            case modulationFrequency:
                ParModulationFrequency parModulationFrequency = new ParModulationFrequency();
                parModulationFrequency.setParameterName(cltuPara);
                parModulationFrequency.setParameterValue(new ModulationFrequency(modulationFrequency));
                positiveResult.setParModulationFrequency(parModulationFrequency);
                break;
            case modulationIndex:
                ParModulationIndex parModulationIndex = new ParModulationIndex();
                parModulationIndex.setParameterName(cltuPara);
                parModulationIndex.setParameterValue(new ModulationIndex(modulationIndex));
                positiveResult.setParModulationIndex(parModulationIndex);
                break;
            case notificationMode:
                ParNotificationMode parNotificationMode = new ParNotificationMode();
                parNotificationMode.setParameterName(cltuPara);
                parNotificationMode.setParameterValue(new BerInteger(notificationMode.id()));
                positiveResult.setParNotificationMode(parNotificationMode);
                break;
            case plop1IdleSequenceLength:
                ParPlop1IdleSequenceLength parPlop1IdleSequenceLength = new ParPlop1IdleSequenceLength();
                parPlop1IdleSequenceLength.setParameterName(cltuPara);
                parPlop1IdleSequenceLength.setParameterValue(new IntUnsignedShort(plop1IdleSequenceLength));
                positiveResult.setParPlop1IdleSequenceLength(parPlop1IdleSequenceLength);
                break;
            case plopInEffect:
                ParPlopInEffect parPlopInEffect = new ParPlopInEffect();
                parPlopInEffect.setParameterName(cltuPara);
                parPlopInEffect.setParameterValue(new BerInteger(plopInEffect));
                positiveResult.setParPlopInEffect(parPlopInEffect);
                break;
            case protocolAbortMode:
                ParProtocolAbortMode parProtocolAbortMode = new ParProtocolAbortMode();
                parProtocolAbortMode.setParameterName(cltuPara);
                parProtocolAbortMode.setParameterValue(new BerInteger(service.protocolAbortMode()));
                positiveResult.setParProtocolAbortMode(parProtocolAbortMode);
                break;
            case reportingCycle:
                CurrentReportingCycle reportingCycle = new CurrentReportingCycle();
                if (provider.getReportingCycle() == 0) {
                    reportingCycle.setPeriodicReportingOff(BER_NULL);
                } else {
                    reportingCycle.setPeriodicReportingOn(new ReportingCycle(provider.getReportingCycle()));
                }
                ParReportingCycle parReportingCycle = new ParReportingCycle();
                parReportingCycle.setParameterName(cltuPara);
                parReportingCycle.setParameterValue(reportingCycle);
                positiveResult.setParReportingCycle(parReportingCycle);
                break;
            case returnTimeoutPeriod:
                ParReturnTimeout parReturnTimeout = new ParReturnTimeout();
                parReturnTimeout.setParameterName(cltuPara);
                parReturnTimeout.setParameterValue(new TimeoutPeriod(provider.getReturnTimeoutPeriod()));
                positiveResult.setParReturnTimeout(parReturnTimeout);
                break;
            case rfAvailableRequired:
                ParRfAvailableRequired parRfAvailableRequired = new ParRfAvailableRequired();
                parRfAvailableRequired.setParameterName(cltuPara);
                parRfAvailableRequired.setParameterValue(yesNo(rfAvailableRequired));
                positiveResult.setParRfAvailableRequired(parRfAvailableRequired);
                break;
            case subcarrierToBitRateRatio:
                ParSubcarrierToBitRateRatio parSubcarrierToBitRateRatio = new ParSubcarrierToBitRateRatio();
                parSubcarrierToBitRateRatio.setParameterName(cltuPara);
                parSubcarrierToBitRateRatio.setParameterValue(new SubcarrierDivisor(subcarrierToBitRateRatio));
                positiveResult.setParSubcarrierToBitRateRatio(parSubcarrierToBitRateRatio);
                break;
            default:
                known = false;
            }
        }
        if (known) {
            res.setPositiveResult(positiveResult);
        } else {
            DiagnosticCltuGetParameter negativeResult = new DiagnosticCltuGetParameter();
            negativeResult.setSpecific(new BerInteger(0)); // unknown parameter
            res.setNegativeResult(negativeResult);
        }
        return res;
    }

    /**
     * The parameter with the given id, null if there is none or CLTU does not have it in the given version
     * (min-reporting-cycle came with version 5).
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

    // yes (0), no (1)
    private static BerInteger yesNo(boolean yes) {
        return new BerInteger(yes ? 0 : 1);
    }

    private static GvcId gvcId(GVCID g) {
        GvcId gvcid = new GvcId();
        gvcid.setVersionNumber(new BerInteger(g.getTransferFrameVersionNumber()));
        gvcid.setSpacecraftId(new BerInteger(g.getSpacecraftId()));
        GvcId.VcId vc = new GvcId.VcId();
        if (g.getVcId() == -1) {
            vc.setMasterChannel(BER_NULL);
        } else {
            vc.setVirtualChannel(new VcId(g.getVcId()));
        }
        gvcid.setVcId(vc);
        return gvcid;
    }

    private static int checkRange(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw new IllegalArgumentException(name + " must be between " + min + " and " + max + ": " + value);
        }
        return value;
    }
}
