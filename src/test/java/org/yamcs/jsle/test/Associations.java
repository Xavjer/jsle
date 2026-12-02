package org.yamcs.jsle.test;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import org.yamcs.jsle.AntennaId;
import org.yamcs.jsle.CcsdsTime;
import org.yamcs.jsle.Constants.CltuThrowEventDiagnostics;
import org.yamcs.jsle.Constants.DeliveryMode;
import org.yamcs.jsle.Constants.FrameQuality;
import org.yamcs.jsle.Constants.LockStatus;
import org.yamcs.jsle.Constants.ProductionStatus;
import org.yamcs.jsle.Isp1Authentication;
import org.yamcs.jsle.provider.CltuServiceProvider;
import org.yamcs.jsle.provider.FrameSink;
import org.yamcs.jsle.provider.FrameSource;
import org.yamcs.jsle.provider.RacfServiceProvider;
import org.yamcs.jsle.provider.RafServiceProvider;
import org.yamcs.jsle.provider.RcfServiceProvider;
import org.yamcs.jsle.provider.ServiceInitializer.ServiceInitResult;
import org.yamcs.jsle.provider.SleProvider;
import org.yamcs.jsle.provider.SleService;
import org.yamcs.jsle.user.AbstractServiceUserHandler;
import org.yamcs.jsle.user.CltuServiceUserHandler;
import org.yamcs.jsle.user.FrameConsumer;
import org.yamcs.jsle.user.RafServiceUserHandler;
import org.yamcs.jsle.user.RcfServiceUserHandler;
import org.yamcs.jsle.user.SleAttributes;

/**
 * A jsle user and a jsle provider of one service, connected through a {@link Loopback}, both with ISP1 credentials
 * on every operation (the default authentication level of both sides).
 */
public final class Associations<U extends AbstractServiceUserHandler, S extends SleService> {
    public static final String USER = "jsle-user";
    public static final String PROVIDER = "jsle-provider";
    private static final byte[] USER_PASSWORD = "0123456789abcdef".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PROVIDER_PASSWORD = "fedcba9876543210".getBytes(StandardCharsets.US_ASCII);

    public final U user;
    public final S service;
    public final SleProvider provider;
    public final Loopback loop;

    private Associations(U user, S service) {
        this.user = user;
        this.service = service;
        this.provider = new SleProvider(initiatorId -> USER.equals(initiatorId)
                ? new Isp1Authentication(PROVIDER, PROVIDER_PASSWORD, USER, USER_PASSWORD, "SHA-1")
                : null, "PROVIDER-PORT", (initiatorId, responderPortId, appId, sii) -> {
                    ServiceInitResult r = new ServiceInitResult();
                    r.success = true;
                    r.name = sii;
                    r.sleService = service;
                    return r;
                });
        this.loop = new Loopback(user, provider);
    }

    public static Associations<RafServiceUserHandler, RafServiceProvider> raf() {
        return new Associations<>(new RafServiceUserHandler(userAuth(),
                attributes("sagr=1.spack=VST-PASS0001.rsl-fg=1.raf=onlt1"), DeliveryMode.rtnTimelyOnline,
                new NoFrames()), new RafServiceProvider(new NoFrameSource()));
    }

    public static Associations<RcfServiceUserHandler, RcfServiceProvider> rcf() {
        return new Associations<>(new RcfServiceUserHandler(userAuth(),
                attributes("sagr=1.spack=VST-PASS0001.rsl-fg=1.rcf=onlt1"), DeliveryMode.rtnTimelyOnline,
                new NoFrames()), new RcfServiceProvider(new NoFrameSource()));
    }

    public static Associations<CltuServiceUserHandler, CltuServiceProvider> cltu() {
        return new Associations<>(new CltuServiceUserHandler(userAuth(),
                attributes("sagr=1.spack=VST-PASS0001.fsl-fg=1.cltu=cltu1")),
                new CltuServiceProvider(new NoUplink()));
    }

    /**
     * Binds with the given version of the services.
     */
    public Associations<U, S> bind(int version) {
        user.setVersionNumber(version);
        loop.complete(user.bind());
        return this;
    }

    private static Isp1Authentication userAuth() {
        return new Isp1Authentication(USER, USER_PASSWORD, PROVIDER, PROVIDER_PASSWORD, "SHA-1");
    }

    private static SleAttributes attributes(String sii) {
        return new SleAttributes("PROVIDER-PORT", USER, sii);
    }

    public static final class NoFrameSource implements FrameSource {
        @Override
        public void startup() {
        }

        @Override
        public void shutdown() {
        }

        @Override
        public CompletableFuture<Integer> start(RacfServiceProvider rsp, CcsdsTime start, CcsdsTime stop) {
            return CompletableFuture.completedFuture(-1);
        }

        @Override
        public void stop(RacfServiceProvider rsp) {
        }
    }

    public static final class NoFrames implements FrameConsumer {
        @Override
        public void acceptFrame(CcsdsTime ert, AntennaId antennaId, int dataLinkContinuity,
                FrameQuality frameQuality, byte[] privAnn, byte[] data) {
        }

        @Override
        public void onExcessiveDataBacklog() {
        }

        @Override
        public void onProductionStatusChange(ProductionStatus productionStatusChange) {
        }

        @Override
        public void onLossFrameSync(CcsdsTime time, LockStatus carrier, LockStatus subcarrier,
                LockStatus symbolSync) {
        }

        @Override
        public void onEndOfData() {
        }
    }

    public static final class NoUplink implements FrameSink {
        @Override
        public void startup() {
        }

        @Override
        public void shutdown() {
        }

        @Override
        public int start(CltuServiceProvider csp) {
            return -1;
        }

        @Override
        public int stop(CltuServiceProvider csp) {
            return -1;
        }

        @Override
        public UplinkResult uplink(byte[] cltuData) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CltuThrowEventDiagnostics throwEvent(int evId, byte[] eventQualifier) {
            return null;
        }
    }
}
