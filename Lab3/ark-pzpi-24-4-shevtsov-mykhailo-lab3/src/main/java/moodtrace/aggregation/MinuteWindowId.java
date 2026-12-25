package moodtrace.aggregation;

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
public class MinuteWindowId implements Serializable {

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "window_start")
    private Instant windowStart;
}