package moodtrace.aggregation;

import moodtrace.research.ResearchAggregate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface DailyAggregateRepository extends JpaRepository<DailyAggregate, DailyAggregateId> {

    List<DailyAggregate> findByIdUserIdAndIdDayBetweenOrderByIdDay(
            UUID userId, LocalDate from, LocalDate to);

    List<DailyAggregate> findByIdUserIdOrderByIdDay(UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from DailyAggregate a where a.id.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update DailyAggregate a set a.selfScore = null where a.id.userId = :userId")
    void clearSelfScore(@Param("userId") UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update DailyAggregate a set a.motion = null, a.qualityWindows = 0, a.validDay = false "
            + "where a.id.userId = :userId")
    void clearMotion(@Param("userId") UUID userId);

    /** Анонімні агрегати для дослідника: лише користувачі з активною згодою RESEARCH. */
    @Query("select new moodtrace.research.ResearchAggregate("
            + "count(distinct a.id.userId), count(a), avg(a.selfScore), avg(a.motion)) "
            + "from DailyAggregate a where a.validDay = true and a.id.userId in "
            + "(select c.user.id from Consent c "
            + "where c.type = moodtrace.consent.ConsentType.RESEARCH and c.granted = true)")
    ResearchAggregate researchAggregate();

    /** Перерахунок придатності днів після зміни порогу. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update DailyAggregate a set a.validDay = case when a.qualityWindows >= :min then true else false end")
    void revalidate(@Param("min") int min);
}
