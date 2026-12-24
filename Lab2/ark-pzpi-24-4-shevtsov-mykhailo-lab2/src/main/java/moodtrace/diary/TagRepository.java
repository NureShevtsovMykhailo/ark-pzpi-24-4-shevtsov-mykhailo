package moodtrace.diary;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TagRepository extends JpaRepository<Tag, UUID> {
    void deleteByUserId(UUID userId);
    Optional<Tag> findByUserIdAndName(UUID userId, String name);
}