package moodtrace.episode;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PulseEpisodeRepository extends JpaRepository<PulseEpisode, UUID> {

    Optional<PulseEpisode> findByIdAndUserId(UUID id, UUID userId);

    List<PulseEpisode> findByUserIdOrderByStartedAt(UUID userId);

    /** Епізоди користувача, що перетинають проміжок [from, to). */
    @Query("select e from PulseEpisode e where e.userId = :userId "
            + "and e.startedAt < :to and e.endedAt > :from order by e.startedAt")
    List<PulseEpisode> findOverlapping(@Param("userId") UUID userId,
                                       @Param("from") Instant from,
                                       @Param("to") Instant to);

    /** Епізоди дня, на які користувач ще не відповів. */
    @Query("select count(e) from PulseEpisode e where e.userId = :userId "
            + "and e.startedAt >= :from and e.startedAt < :to "
            + "and not exists (select 1 from EpisodeAnswer a where a.episodeId = e.id)")
    long countUnanswered(@Param("userId") UUID userId,
                         @Param("from") Instant from,
                         @Param("to") Instant to);

    /** Відповіді видаляються каскадом у БД (ON DELETE CASCADE). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from PulseEpisode e where e.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
