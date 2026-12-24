package moodtrace.ingest;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Embeddable
@Getter @NoArgsConstructor @AllArgsConstructor @EqualsAndHashCode
public class SensorPacketId implements Serializable {

    @Column(name = "session_id")
    private UUID sessionId;

    @Column(name = "seq")
    private int seq;

    @Column(name = "start_ts")
    private Instant startTs;
}