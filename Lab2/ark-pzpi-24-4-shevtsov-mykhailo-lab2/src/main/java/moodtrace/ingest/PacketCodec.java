package moodtrace.ingest;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.zip.CRC32;

/** Кодування пакета в байти та обчислення CRC32 (спільне для сервера і симулятора). */
public final class PacketCodec {

    private PacketCodec() {}

    public static byte[] encodeAccel(List<List<Float>> accel) {
        ByteBuffer buf = ByteBuffer.allocate(accel.size() * 3 * Float.BYTES);
        for (List<Float> triple : accel) {
            for (Float v : triple) {
                buf.putFloat(v);
            }
        }
        return buf.array();
    }

    public static byte[] encodeContact(List<Integer> contact) {
        byte[] out = new byte[contact.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = contact.get(i).byteValue();
        }
        return out;
    }

    public static byte[] encodeHr(List<Integer> hr) {
        ByteBuffer buf = ByteBuffer.allocate(hr.size() * Short.BYTES);
        for (Integer v : hr) {
            buf.putShort(v.shortValue());
        }
        return buf.array();
    }

    /** Зворотнє кодування: плоский масив [ax0, ay0, az0, ax1, ...]. */
    public static float[] decodeAccel(byte[] bytes) {
        ByteBuffer buf = ByteBuffer.wrap(bytes);
        float[] out = new float[bytes.length / Float.BYTES];
        for (int i = 0; i < out.length; i++) {
            out[i] = buf.getFloat();
        }
        return out;
    }

    public static int[] decodeHr(byte[] bytes) {
        ByteBuffer buf = ByteBuffer.wrap(bytes);
        int[] out = new int[bytes.length / Short.BYTES];
        for (int i = 0; i < out.length; i++) {
            out[i] = buf.getShort();
        }
        return out;
    }

    public static long crc32(int seq, long startTs, byte[] accel, byte[] contact, byte[] hr) {
        CRC32 crc = new CRC32();
        crc.update(ByteBuffer.allocate(Integer.BYTES + Long.BYTES)
                .putInt(seq).putLong(startTs).array());
        crc.update(accel);
        crc.update(contact);
        crc.update(hr);
        return crc.getValue();
    }
}