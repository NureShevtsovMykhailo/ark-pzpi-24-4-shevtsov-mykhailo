package moodtrace.aggregation;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "minute_windows")
@Getter @Setter @NoArgsConstructor
public class MinuteWindow {

    @EmbeddedId
    private MinuteWindowId id;

    private Double motion;

    @Column(name = "avg_hr")
    private Double avgHr;

    @Column(name = "contact_quality", nullable = false)
    private double contactQuality;

    @Column(name = "is_quality", nullable = false)
    private boolean quality;
}