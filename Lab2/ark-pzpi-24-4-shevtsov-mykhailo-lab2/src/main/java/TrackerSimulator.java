import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

/**
 * Симулятор носимого трекера MoodTrace (без апаратури).
 *
 * Запуск (JDK 21, без компіляції):
 *   java tools/TrackerSimulator.java [baseUrl] [days] [pulse]
 *   java tools/TrackerSimulator.java http://localhost:8080 16
 *
 * Що робить: реєструє нового користувача, вмикає згоди DIARY/MOTION/PULSE/LLM, починає сесію,
 * для кожної з останніх {days} діб надсилає ~6 годин пакетів (по 10 с) і додає запис щоденника.
 * Щодня: 70% хвилин — спокій, 30% — рух; у спокої пульс ~68, о 11:00 — 12 хвилин пульсу ~98 (епізод).
 * Самооцінка залежить від рівня руху дня, тож зіставлення має про що розповісти.
 */
public class TrackerSimulator {

    static final ZoneId ZONE = ZoneId.of("Europe/Kyiv");
    static final int WEAR_MINUTES = 370;          // >= 360 якісних вікон: «придатний день»
    static final Random RND = new Random(42);
    static final HttpClient HTTP = HttpClient.newHttpClient();
    static String base;

    public static void main(String[] args) throws Exception {
        base = args.length > 0 ? args[0] : "http://localhost:8080";
        int days = args.length > 1 ? Integer.parseInt(args[1]) : 16;

        String email = "sim_" + System.currentTimeMillis() + "@example.com";
        String reg = post("/api/auth/register", "{\"email\":\"" + email + "\",\"password\":\"password123\"}", null);
        String token = find(reg, "\"token\":\"([^\"]+)\"");
        for (String type : new String[]{"DIARY", "MOTION", "PULSE", "LLM"}) {
            put("/api/consents", "{\"type\":\"" + type + "\",\"granted\":true}", token);
        }
        String session = post("/api/sessions", "{\"deviceName\":\"ESP32-sim\"}", token);
        String sessionId = find(session, "\"id\":\"([^\"]+)\"");
        System.out.println("user=" + email + "  (password: password123)");
        System.out.println("token=" + token);
        System.out.println("sessionId=" + sessionId);

        ExecutorService pool = Executors.newFixedThreadPool(8);
        AtomicInteger sent = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        int seq = 0;
        LocalDate today = LocalDate.now(ZONE);

        for (int d = days; d >= 1; d--) {
            LocalDate date = today.minusDays(d);
            double level = 0.06 + RND.nextDouble() * 0.34;            // рівень руху дня, 0.06..0.40
            int score = (int) Math.max(1, Math.min(10, Math.round(2 + level * 18 + RND.nextGaussian() * 0.8)));
            long dayStart = date.atTime(8, 0).atZone(ZONE).toInstant().toEpochMilli();

            for (int minute = 0; minute < WEAR_MINUTES; minute++) {
                boolean episode = minute >= 180 && minute < 192;
                boolean active = !episode && RND.nextDouble() < 0.3;
                double sd = active ? level : 0.01;
                for (int k = 0; k < 6; k++) {
                    final int s = seq++;
                    final String body = packet(s, dayStart + minute * 60_000L + k * 10_000L, sd, episode ? 98 : 68);
                    pool.submit(() -> {
                        try {
                            HttpResponse<String> r = HTTP.send(req("/api/sessions/" + sessionId + "/packets", "POST", body, token),
                                    HttpResponse.BodyHandlers.ofString());
                            if (r.statusCode() / 100 != 2) {
                                failed.incrementAndGet();
                                System.out.println("packet failed: " + r.statusCode() + " " + r.body());
                            }
                            sent.incrementAndGet();
                        } catch (Exception e) {
                            failed.incrementAndGet();
                            System.out.println("packet error: " + e);
                        }
                    });
                }
            }
            post("/api/diary/entries", "{\"score\":" + score + ",\"entryDate\":\"" + date
                    + "\",\"tags\":[\"sim\"],\"note\":\"Симульований запис за " + date + "\"}", token);
            System.out.println("day " + date + ": level=" + String.format(Locale.ROOT, "%.2f", level) + " score=" + score);
        }
        pool.shutdown();
        pool.awaitTermination(30, TimeUnit.MINUTES);
        post("/api/sessions/" + sessionId + "/stop", "{}", token);
        System.out.println("Packets sent: " + sent.get() + ", failed: " + failed.get());
        System.out.println("Сервер обробляє пакети щохвилини; через 1-2 хв перевірте /api/stats/daily та /api/stats/correlation.");
    }

    /** Пакет у форматі з Vision & Scope п. 3.1: 250 трійок accel, 10 contact, 10 hr, crc32. */
    static String packet(int seq, long startTs, double sd, int hrBase) {
        StringBuilder accel = new StringBuilder("[");
        ByteBuffer accelBytes = ByteBuffer.allocate(250 * 3 * Float.BYTES);
        for (int i = 0; i < 250; i++) {
            String[] v = {fmt(RND.nextGaussian() * sd * 0.5), fmt(RND.nextGaussian() * sd * 0.5), fmt(1 + RND.nextGaussian() * sd)};
            if (i > 0) accel.append(',');
            accel.append('[').append(v[0]).append(',').append(v[1]).append(',').append(v[2]).append(']');
            for (String s : v) accelBytes.putFloat(Float.parseFloat(s));
        }
        accel.append(']');

        StringBuilder contact = new StringBuilder("[");
        byte[] contactBytes = new byte[10];
        StringBuilder hr = new StringBuilder("[");
        ByteBuffer hrBytes = ByteBuffer.allocate(10 * Short.BYTES);
        for (int i = 0; i < 10; i++) {
            int c = RND.nextDouble() < 0.97 ? 1 : 0;
            int h = (int) Math.round(hrBase + RND.nextGaussian() * 2);
            contactBytes[i] = (byte) c;
            hrBytes.putShort((short) h);
            if (i > 0) { contact.append(','); hr.append(','); }
            contact.append(c);
            hr.append(h);
        }
        contact.append(']');
        hr.append(']');

        CRC32 crc = new CRC32();
        crc.update(ByteBuffer.allocate(Integer.BYTES + Long.BYTES).putInt(seq).putLong(startTs).array());
        crc.update(accelBytes.array());
        crc.update(contactBytes);
        crc.update(hrBytes.array());
        return "{\"seq\":" + seq + ",\"startTs\":" + startTs + ",\"accel\":" + accel
                + ",\"contact\":" + contact + ",\"hr\":" + hr + ",\"crc\":" + crc.getValue() + "}";
    }

    /** 4 знаки після коми: рядок у JSON і float для CRC збігаються. */
    static String fmt(double v) {
        return String.format(Locale.ROOT, "%.4f", v);
    }

    static HttpRequest req(String path, String method, String body, String token) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path))
                .header("Content-Type", "application/json; charset=utf-8")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (token != null) b.header("Authorization", "Bearer " + token);
        return b.build();
    }

    static String post(String path, String body, String token) throws Exception { return call(path, "POST", body, token); }
    static String put(String path, String body, String token) throws Exception { return call(path, "PUT", body, token); }

    static String call(String path, String method, String body, String token) throws Exception {
        HttpResponse<String> r = HTTP.send(req(path, method, body, token), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() / 100 != 2) {
            throw new IllegalStateException(method + " " + path + " -> " + r.statusCode() + " " + r.body());
        }
        return r.body();
    }

    static String find(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        if (!m.find()) throw new IllegalStateException("no match for " + regex + " in " + text);
        return m.group(1);
    }
}
