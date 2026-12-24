package moodtrace.aggregation;

import java.util.ArrayList;
import java.util.List;

/** Чисті формули хвилинного вікна (таблиця 2 з Vision & Scope). Без залежностей від Spring. */
public final class WindowMath {

    public static final double MIN_CONTACT_QUALITY = 0.6;
    public static final int EXPECTED_FLAGS = 60;
    public static final long MINUTE_MS = 60_000L;
    public static final long PACKET_MS = 10_000L;

    private WindowMath() {}

    /** Декодований пакет: accel — плоский масив [ax0, ay0, az0, ax1, ...]. */
    public record PacketSlice(long startMs, float[] accel, byte[] contact, int[] hr) {}

    public record Result(Double motion, Double avgHr, double contactQuality, boolean quality) {}

    public static long floorMinute(long ms) {
        return Math.floorDiv(ms, MINUTE_MS) * MINUTE_MS;
    }

    /** m = sqrt(ax^2 + ay^2 + az^2). */
    public static double magnitude(double x, double y, double z) {
        return Math.sqrt(x * x + y * y + z * z);
    }

    /** Стандартне відхилення вибірки; для менш ніж двох значень — null. */
    public static Double stdDev(List<Double> values) {
        int n = values.size();
        if (n < 2) {
            return null;
        }
        double mean = 0;
        for (double v : values) {
            mean += v;
        }
        mean /= n;
        double sq = 0;
        for (double v : values) {
            sq += (v - mean) * (v - mean);
        }
        return Math.sqrt(sq / (n - 1));
    }

    /**
     * Якість контакту = кількість «1» / кількість прапорців (очікується 60).
     * Якщо прапорців менше 60, ділимо на 60, щоб неповна хвилина не вважалась якісною.
     */
    public static Result compute(List<Double> magnitudes, int contactOnes, int contactFlags,
                                 List<Integer> hrValues) {
        double quality = contactOnes / (double) Math.max(contactFlags, EXPECTED_FLAGS);
        double sum = 0;
        int count = 0;
        for (int v : hrValues) {
            if (v > 0) { // 0 = «немає даних»
                sum += v;
                count++;
            }
        }
        Double avgHr = count == 0 ? null : sum / count;
        return new Result(stdDev(magnitudes), avgHr, quality, quality >= MIN_CONTACT_QUALITY);
    }

    /** Рахує вікно [minuteStartMs, +60 с) з пакетів, які його перекривають. Null, якщо даних немає. */
    public static Result computeMinute(long minuteStartMs, List<PacketSlice> packets) {
        long end = minuteStartMs + MINUTE_MS;
        List<Double> mags = new ArrayList<>();
        List<Integer> hrs = new ArrayList<>();
        int ones = 0;
        int flags = 0;

        for (PacketSlice p : packets) {
            int n = p.accel().length / 3;
            if (n > 0) {
                double step = (double) PACKET_MS / n;
                for (int i = 0; i < n; i++) {
                    long t = p.startMs() + Math.round(i * step);
                    if (t >= minuteStartMs && t < end) {
                        mags.add(magnitude(p.accel()[3 * i], p.accel()[3 * i + 1], p.accel()[3 * i + 2]));
                    }
                }
            }
            int c = p.contact().length;
            if (c > 0) {
                double step = (double) PACKET_MS / c;
                for (int i = 0; i < c; i++) {
                    long t = p.startMs() + Math.round(i * step);
                    if (t >= minuteStartMs && t < end) {
                        flags++;
                        if (p.contact()[i] == 1) {
                            ones++;
                        }
                    }
                }
            }
            int h = p.hr().length;
            if (h > 0) {
                double step = (double) PACKET_MS / h;
                for (int i = 0; i < h; i++) {
                    long t = p.startMs() + Math.round(i * step);
                    if (t >= minuteStartMs && t < end) {
                        hrs.add(p.hr()[i]);
                    }
                }
            }
        }
        if (mags.isEmpty() && flags == 0 && hrs.isEmpty()) {
            return null;
        }
        return compute(mags, ones, flags, hrs);
    }
}
