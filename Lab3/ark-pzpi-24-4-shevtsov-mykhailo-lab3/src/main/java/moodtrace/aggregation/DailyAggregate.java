package moodtrace.aggregation;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "daily_aggregates")
@Getter @Setter @NoArgsConstructor
public class DailyAggregate {

    @EmbeddedId
    private DailyAggregateId id;

    private Double motion;

    @Column(name = "quality_windows", nullable = false)
    private int qualityWindows;

    @Column(name = "is_valid_day", nullable = false)
    private boolean validDay;

    @Column(name = "self_score")
    private Double selfScore;
}