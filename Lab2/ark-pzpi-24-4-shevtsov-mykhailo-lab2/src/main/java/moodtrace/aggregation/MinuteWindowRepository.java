package moodtrace.aggregation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface MinuteWindowRepository extends JpaRepository<MinuteWindow, MinuteWindowId> {

    List<MinuteWindow> findByIdUserIdAndIdWindowStartBetweenOrderByIdWindowStart(
            UUID userId, Instant from, Instant to);

    /** Вікна користувача у проміжку [from, to). */
    @Query("select w from MinuteWindow w where w.id.userId = :userId "
            + "and w.id.windowStart >= :from and w.id.windowStart < :to order by w.id.windowStart")
    List<MinuteWindow> findInRange(@Param("userId") UUID userId,
                                   @Param("from") Instant from,
                                   @Param("to") Instant to);

    @Query("select distinct w.id.userId from MinuteWindow w where w.id.windowStart >= :since")
    List<UUID> findActiveUserIds(@Param("since") Instant since);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from MinuteWindow w where w.id.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update MinuteWindow w set w.avgHr = null where w.id.userId = :userId")
    void clearHr(@Param("userId") UUID userId);
}
