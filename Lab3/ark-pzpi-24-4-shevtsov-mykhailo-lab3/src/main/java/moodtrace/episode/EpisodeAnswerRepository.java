package moodtrace.episode;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface EpisodeAnswerRepository extends JpaRepository<EpisodeAnswer, UUID> {
}
