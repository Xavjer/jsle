package org.yamcs.jsle.provider;

import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.yamcs.jsle.test.Associations;
import org.yamcs.jsle.user.RafServiceUserHandler;

/**
 * The SLE versions a provider binds with.
 */
public class BindVersionTest {

    /** J10: versions 5 and 6 (CCSDS 911.x-B-5/B-4, 912.1-B-5) as well as 2 to 4. */
    @Test
    public void versionsTwoToSixAreAccepted() {
        for (int version = 2; version <= 6; version++) {
            Associations.raf().bind(version);
            Associations.rcf().bind(version);
            Associations.cltu().bind(version);
        }
    }

    @Test
    public void otherVersionsAreNotSupported() {
        for (int version : new int[] { 1, 7 }) {
            Associations<RafServiceUserHandler, RafServiceProvider> raf = Associations.raf();
            raf.user.setVersionNumber(version);
            Throwable e = raf.loop.failure(raf.user.bind());
            assertTrue(e.toString(), e.toString().contains("version not supported"));
        }
    }
}
