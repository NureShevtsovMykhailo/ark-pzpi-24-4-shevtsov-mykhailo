package moodtrace.ingest;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class PacketCodecTest {

    private static List<List<Float>> accel() {
        List<List<Float>> list = new ArrayList<>();
        for (int i = 0; i < 250; i++) {
            list.add(List.of(0.01f * i, -0.02f, 1.0f));
        }
        return list;
    }

    @Test
    void accelRoundTrip() {
        float[] flat = PacketCodec.decodeAccel(PacketCodec.encodeAccel(accel()));
        assertEquals(750, flat.length);
        assertEquals(0.01f * 7, flat[3 * 7], 1e-6);
        assertEquals(-0.02f, flat[3 * 7 + 1], 1e-6);
        assertEquals(1.0f, flat[3 * 7 + 2], 1e-6);
    }

    @Test
    void hrRoundTrip() {
        int[] hr = PacketCodec.decodeHr(PacketCodec.encodeHr(List.of(0, 61, 62, 300)));
        assertEquals(4, hr.length);
        assertEquals(0, hr[0]);
        assertEquals(300, hr[3]);
    }

    @Test
    void crcDependsOnEveryField() {
        byte[] a = PacketCodec.encodeAccel(accel());
        byte[] c = PacketCodec.encodeContact(List.of(1, 1, 1, 1, 1, 1, 1, 1, 1, 1));
        byte[] h = PacketCodec.encodeHr(List.of(70, 70, 70, 70, 70, 70, 70, 70, 70, 70));
        long base = PacketCodec.crc32(1, 1_700_000_000_000L, a, c, h);
        assertEquals(base, PacketCodec.crc32(1, 1_700_000_000_000L, a, c, h));
        assertNotEquals(base, PacketCodec.crc32(2, 1_700_000_000_000L, a, c, h));
        assertNotEquals(base, PacketCodec.crc32(1, 1_700_000_010_000L, a, c, h));
        byte[] c2 = c.clone();
        c2[3] = 0;
        assertNotEquals(base, PacketCodec.crc32(1, 1_700_000_000_000L, a, c2, h));
    }
}
