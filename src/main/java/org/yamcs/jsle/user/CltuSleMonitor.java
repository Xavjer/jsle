package org.yamcs.jsle.user;

import org.yamcs.jsle.SleMonitor;

import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuAsyncNotifyInvocation;
import ccsds.sle.transfer.service.cltu.outgoing.pdus.CltuStatusReportInvocation;
import ccsds.sle.transfer.service.cltu.structures.DiagnosticCltuTransferData;

/**
 * Receives information related to the SLE link, including status reports (if scheduled)
 * 
 * @author nm
 *
 */
public interface CltuSleMonitor extends SleMonitor {
    public void onCltuStatusReport(CltuStatusReportInvocation cltuStatusReportInvocation);

    public void onAsyncNotify(CltuAsyncNotifyInvocation cltuAsyncNotifyInvocation);

    /**
     * Called when the provider has confirmed that the CLTU has been received. This means that the CLTU is in a queue in
     * the Ground Station, not that it has been radiated.
     * 
     * @param cltuId
     *            the id of the CLTU, as returned by {@link CltuServiceUserHandler#transferCltu}
     */
    public void onPositiveTransfer(int cltuId);

    /**
     * Called when the provider has sent an error back that the CLTU could not be transferred.
     * <p>
     * After a rejection, the provider rejects as out of sequence all the CLTUs sent after the rejected one, until the
     * rejected id is sent again; this method is called for each of them. The id of the rejected CLTU is given to a
     * later CLTU, see {@link CltuServiceUserHandler#transferCltu}.
     *
     * @param cltuId
     *            the id of the rejected CLTU, as returned by {@link CltuServiceUserHandler#transferCltu} (not the id
     *            expected by the provider, which is the one contained in the CLTU-TRANSFER-DATA return)
     * @param negativeResult
     */
    public void onNegativeTransfer(int cltuId, DiagnosticCltuTransferData negativeResult);

}
