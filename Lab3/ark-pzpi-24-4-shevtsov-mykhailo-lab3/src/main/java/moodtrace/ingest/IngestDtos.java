package moodtrace.ingest;

import jakarta.validation.constraints.*;

import java.util.List;

public final class IngestDtos {

    private IngestDtos() {}

    public record PacketRequest(
            @NotNull @PositiveOrZero Integer seq,
            @NotNull @Positive Long startTs,
            @NotNull @Size(min = 250, max = 250)
            List<@NotNull @Size(min = 3, max = 3) List<@NotNull Float>> accel,
            @NotNull @Size(min = 10, max = 10)
            List<@NotNull @Min(0) @Max(1) Integer> contact,
            @NotNull @Size(min = 10, max = 10)
            List<@NotNull @Min(0) @Max(300) Integer> hr,
            @NotNull @PositiveOrZero Long crc) {}

    public record PacketResponse(String status, int seq) {}
}