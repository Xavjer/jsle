package org.yamcs.jsle.test;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import com.beanit.jasn1.ber.BerTag;
import com.beanit.jasn1.ber.ReverseByteArrayOutputStream;
import com.beanit.jasn1.ber.types.BerType;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.MessageToByteEncoder;

/**
 * A jsle user and a jsle provider connected through two {@link EmbeddedChannel}s, without sockets or threads.
 * <p>
 * Each side's handler sits behind a BER encoder; {@link #pump()} runs the pending tasks of both sides and hands every
 * encoded PDU to the other side until nothing moves any more. The ISP1 framing is left out: the handlers see what
 * {@code Isp1Handler} would pass on. Every PDU is kept, encoded, so tests can look at the bytes on the wire.
 * <p>
 * A PDU that cannot be encoded fails the test at the next {@link #pump()}: on a real connection it would be lost.
 */
public final class Loopback {
    public final EmbeddedChannel user;
    public final EmbeddedChannel provider;
    /** PDUs sent by the user, in order */
    public final List<byte[]> toProvider = new ArrayList<>();
    /** PDUs sent by the provider, in order */
    public final List<byte[]> toUser = new ArrayList<>();

    private final List<Throwable> encodingFailures = new ArrayList<>();

    public Loopback(ChannelHandler userHandler, ChannelHandler providerHandler) {
        this.user = new EmbeddedChannel(new BerEncoder(), userHandler);
        this.provider = new EmbeddedChannel(new BerEncoder(), providerHandler);
        user.freezeTime();
        provider.freezeTime();
    }

    /**
     * Runs the pending tasks of both sides and delivers the PDUs in both directions until nothing is left.
     */
    public void pump() {
        boolean moved;
        do {
            user.runPendingTasks();
            provider.runPendingTasks();
            moved = deliver(user, provider, toProvider);
            moved |= deliver(provider, user, toUser);
        } while (moved);
        user.checkException();
        provider.checkException();
        if (!encodingFailures.isEmpty()) {
            AssertionError e = new AssertionError("a PDU could not be encoded");
            encodingFailures.forEach(e::addSuppressed);
            encodingFailures.clear();
            throw e;
        }
    }

    /**
     * Lets the given time pass on both sides (time is frozen otherwise), then {@link #pump()}s.
     */
    public void advance(long amount, TimeUnit unit) {
        user.advanceTimeBy(amount, unit);
        provider.advanceTimeBy(amount, unit);
        pump();
    }

    /**
     * {@link #pump()}s, then returns the result of the operation, which must be complete by then.
     *
     * @throws CompletionException
     *             if the operation failed
     */
    public <T> T complete(CompletableFuture<T> operation) {
        pump();
        assertTrue("the operation is still waiting for its return", operation.isDone());
        return operation.join();
    }

    /**
     * {@link #pump()}s, then returns why the operation failed; fails the test if it succeeded.
     */
    public Throwable failure(CompletableFuture<?> operation) {
        pump();
        assertTrue("the operation is still waiting for its return", operation.isDone());
        try {
            operation.join();
        } catch (CompletionException e) {
            return e.getCause();
        }
        fail("the operation succeeded");
        return null;
    }

    /**
     * Sends a PDU to the provider as if the user had sent it.
     */
    public void sendToProvider(BerType pdu) {
        byte[] encoded = encode(pdu);
        toProvider.add(encoded);
        provider.writeInbound(Unpooled.wrappedBuffer(encoded));
        pump();
    }

    /**
     * The last PDU the provider sent.
     */
    public byte[] lastToUser() {
        assertTrue("the provider sent nothing", !toUser.isEmpty());
        return toUser.get(toUser.size() - 1);
    }

    /**
     * Decodes an encoded PDU with the given CHOICE type, e.g. {@code RafProviderToUserPdu}.
     */
    public static <T extends BerType> T decode(byte[] encoded, T pdu) {
        try (InputStream is = new java.io.ByteArrayInputStream(encoded)) {
            pdu.decode(is);
            return pdu;
        } catch (IOException e) {
            throw new AssertionError("cannot decode " + hex(encoded), e);
        }
    }

    /**
     * The tag that starts an encoded PDU, i.e. which operation it is.
     */
    public static BerTag tag(byte[] encoded) {
        BerTag tag = new BerTag();
        try {
            tag.decode(new java.io.ByteArrayInputStream(encoded));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        return tag;
    }

    public static byte[] encode(BerType pdu) {
        ReverseByteArrayOutputStream os = new ReverseByteArrayOutputStream(128, true);
        try {
            pdu.encode(os);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        return os.getArray();
    }

    public static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) {
            sb.append(String.format("%02x", x & 0xff));
        }
        return sb.toString();
    }

    private static boolean deliver(EmbeddedChannel from, EmbeddedChannel to, List<byte[]> log) {
        boolean moved = false;
        ByteBuf buf;
        while ((buf = from.readOutbound()) != null) {
            byte[] encoded = new byte[buf.readableBytes()];
            buf.readBytes(encoded);
            buf.release();
            log.add(encoded);
            to.writeInbound(Unpooled.wrappedBuffer(encoded));
            moved = true;
        }
        return moved;
    }

    private final class BerEncoder extends MessageToByteEncoder<BerType> {
        @Override
        protected void encode(ChannelHandlerContext ctx, BerType msg, ByteBuf out) {
            try {
                out.writeBytes(Loopback.encode(msg));
            } catch (Throwable e) {
                encodingFailures.add(new AssertionError("cannot encode " + msg.getClass().getSimpleName(), e));
            }
        }
    }
}
