package moodtrace.research;

/** Результат агрегатного запиту для дослідника (поля — обгортки, щоб підійшов JPQL-конструктор). */
public record ResearchAggregate(Long participants, Long validDays, Double meanSelfScore, Double meanMotion) {}
