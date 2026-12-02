package org.yamcs.jsle;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import ccsds.sle.transfer.service.raf.outgoing.pdus.RafGetParameterReturn;
import ccsds.sle.transfer.service.raf.outgoing.pdus.RafProviderToUserPdu;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.EncoderException;

public class Isp1HandlerTest {

    /**
     * A PDU that cannot be encoded used to be dropped with a stack trace on stderr: the write never completed and the
     * peer only saw a missing return. Now the write fails and the pipeline hears about it.
     */
    @Test
    public void aPduThatCannotBeEncodedFailsTheWrite() {
        List<Throwable> caught = new ArrayList<>();
        EmbeddedChannel channel = new EmbeddedChannel(new Isp1Handler(false), new ChannelInboundHandlerAdapter() {
            @Override
            public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
                caught.add(cause);
            }
        });
        RafProviderToUserPdu incomplete = new RafProviderToUserPdu();
        incomplete.setRafGetParameterReturn(new RafGetParameterReturn()); // no credentials, invoke id or result

        ChannelFuture write = channel.writeAndFlush(incomplete);

        assertTrue(write.isDone());
        assertTrue(write.cause() instanceof EncoderException);
        assertEquals(1, caught.size());
        assertTrue(caught.get(0).getMessage().contains("RafProviderToUserPdu"));
        assertNull(channel.readOutbound());
    }

    @Test
    public void aPduIsSentWithTheIsp1Header() {
        EmbeddedChannel channel = new EmbeddedChannel(new Isp1Handler(false));
        ChannelFuture write = channel.writeAndFlush(Constants.BER_NULL);

        assertTrue(write.isSuccess());
        ByteBuf buf = channel.readOutbound();
        byte[] sent = new byte[buf.readableBytes()];
        buf.readBytes(sent);
        buf.release();
        assertArrayEquals(new byte[] { 1, 0, 0, 0, 0, 0, 0, 2, 5, 0 }, sent);
    }
}
