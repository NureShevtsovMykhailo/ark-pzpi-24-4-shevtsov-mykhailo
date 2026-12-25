package moodtrace.ingest;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SensorPacketRepository extends JpaRepository<SensorPacket, SensorPacketId> {

    boolean existsByIdSessionIdAndIdSeq(UUID sessionId, int seq);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from SensorPacket p where p.session.id in "
            + "(select s.id from WearSession s where s.user.id = :userId)")
    void purgeByUserId(@Param("userId") UUID userId);

    /** Пакети, ще не враховані у хвилинних вікнах (від найстаріших). */
    @Query("select p from SensorPacket p join fetch p.session where p.processed = false "
            + "order by p.id.startTs")
    List<SensorPacket> findUnprocessed(Pageable pageable);

    /** Пакети користувача, що починаються у проміжку [from, to). */
    @Query("select p from SensorPacket p where p.session.user.id = :userId "
            + "and p.id.startTs >= :from and p.id.startTs < :to")
    List<SensorPacket> findForUser(@Param("userId") UUID userId,
                                   @Param("from") Instant from,
                                   @Param("to") Instant to);

    /** Відкликання згоди на пульс: у збережених пакетах пульс замінюється нулями. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "update sensor_packets set hr = decode(repeat('00', octet_length(hr)), 'hex') "
            + "where session_id in (select id from wear_sessions where user_id = :userId)",
            nativeQuery = true)
    void zeroHrByUserId(@Param("userId") UUID userId);
}
