package moodtrace.diary;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DiaryEntryRepository extends JpaRepository<DiaryEntry, UUID> {

    @EntityGraph(attributePaths = "tags")
    List<DiaryEntry> findByUserIdAndEntryDateBetweenOrderByEntryDateDesc(
            UUID userId, LocalDate from, LocalDate to);
    void deleteByUserId(UUID userId);
    @EntityGraph(attributePaths = "tags")
    Optional<DiaryEntry> findByIdAndUserId(UUID id, UUID userId);

    /** Середня самооцінка за день (null, якщо записів немає). */
    @Query("select avg(e.score) from DiaryEntry e where e.user.id = :userId and e.entryDate = :day")
    Double averageScore(@Param("userId") UUID userId, @Param("day") LocalDate day);
}
