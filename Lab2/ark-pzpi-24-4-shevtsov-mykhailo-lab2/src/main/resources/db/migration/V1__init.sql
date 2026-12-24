-- ===== Користувачі та згоди =====
CREATE TABLE users (
                       id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                       email         VARCHAR(255) NOT NULL UNIQUE,
                       password_hash VARCHAR(100) NOT NULL,
                       role          VARCHAR(20)  NOT NULL DEFAULT 'USER'
                           CHECK (role IN ('USER', 'RESEARCHER', 'ADMIN')),
                       created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE user_settings (
                               user_id      UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
                               evening_time TIME         NOT NULL DEFAULT '21:00',
                               timezone     VARCHAR(50)  NOT NULL DEFAULT 'Europe/Kyiv'
);

CREATE TABLE consents (
                          id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                          user_id    UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                          type       VARCHAR(30) NOT NULL
                              CHECK (type IN ('DIARY', 'MOTION', 'PULSE', 'LLM', 'RESEARCH')),
                          granted    BOOLEAN     NOT NULL DEFAULT FALSE,
                          changed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                          UNIQUE (user_id, type)
);

CREATE TABLE consent_history (
                                 id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                 user_id    UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                 type       VARCHAR(30) NOT NULL,
                                 granted    BOOLEAN     NOT NULL,
                                 changed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ===== Щоденник =====
CREATE TABLE diary_entries (
                               id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                               user_id    UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                               score      SMALLINT    NOT NULL CHECK (score BETWEEN 1 AND 10),
                               note       TEXT,
                               entry_date DATE        NOT NULL,
                               created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                               updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_diary_user_date ON diary_entries(user_id, entry_date);

CREATE TABLE tags (
                      id      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                      user_id UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                      name    VARCHAR(50) NOT NULL,
                      UNIQUE (user_id, name)
);

CREATE TABLE diary_entry_tags (
                                  diary_entry_id UUID NOT NULL REFERENCES diary_entries(id) ON DELETE CASCADE,
                                  tag_id         UUID NOT NULL REFERENCES tags(id) ON DELETE CASCADE,
                                  PRIMARY KEY (diary_entry_id, tag_id)
);

-- ===== Пристрої та сесії =====
CREATE TABLE devices (
                         id      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                         user_id UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                         name    VARCHAR(100) NOT NULL
);

CREATE TABLE wear_sessions (
                               id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                               user_id    UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                               device_id  UUID        REFERENCES devices(id) ON DELETE SET NULL,
                               started_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                               ended_at   TIMESTAMPTZ,
                               status     VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                                   CHECK (status IN ('ACTIVE', 'STOPPED'))
);
CREATE INDEX idx_sessions_user_start ON wear_sessions(user_id, started_at);

-- ===== Сенсорні дані =====
CREATE TABLE sensor_packets (
                                session_id UUID        NOT NULL REFERENCES wear_sessions(id) ON DELETE CASCADE,
                                seq        INTEGER     NOT NULL,
                                start_ts   TIMESTAMPTZ NOT NULL,
                                accel      BYTEA       NOT NULL,
                                contact    BYTEA       NOT NULL,
                                hr         BYTEA       NOT NULL,
                                crc        BIGINT      NOT NULL,
                                PRIMARY KEY (session_id, seq, start_ts)
);

CREATE TABLE minute_windows (
                                user_id         UUID             NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                window_start    TIMESTAMPTZ      NOT NULL,
                                motion          DOUBLE PRECISION,
                                avg_hr          DOUBLE PRECISION,
                                contact_quality DOUBLE PRECISION NOT NULL,
                                is_quality      BOOLEAN          NOT NULL,
                                PRIMARY KEY (user_id, window_start)
);

CREATE TABLE daily_aggregates (
                                  user_id         UUID             NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                  day             DATE             NOT NULL,
                                  motion          DOUBLE PRECISION,
                                  quality_windows INTEGER          NOT NULL DEFAULT 0,
                                  is_valid_day    BOOLEAN          NOT NULL DEFAULT FALSE,
                                  self_score      DOUBLE PRECISION,
                                  PRIMARY KEY (user_id, day)
);

-- ===== Епізоди пульсу =====
CREATE TABLE pulse_episodes (
                                id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                user_id     UUID             NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                started_at  TIMESTAMPTZ      NOT NULL,
                                ended_at    TIMESTAMPTZ      NOT NULL,
                                avg_hr      DOUBLE PRECISION NOT NULL,
                                baseline_hr DOUBLE PRECISION NOT NULL
);
CREATE INDEX idx_episodes_user_start ON pulse_episodes(user_id, started_at);

CREATE TABLE episode_answers (
                                 episode_id  UUID PRIMARY KEY REFERENCES pulse_episodes(id) ON DELETE CASCADE,
                                 category    VARCHAR(30) NOT NULL
                                     CHECK (category IN ('STRESS', 'CAFFEINE', 'ARGUMENT',
                                                         'EXERCISE', 'OTHER', 'UNKNOWN')),
                                 free_text   VARCHAR(200),
                                 answered_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ===== Службові таблиці =====
CREATE TABLE fcm_tokens (
                            id      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                            user_id UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                            token   VARCHAR(255) NOT NULL
);

CREATE TABLE summaries (
                           id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                           user_id     UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                           period_from DATE        NOT NULL,
                           period_to   DATE        NOT NULL,
                           content     JSONB       NOT NULL,
                           created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE access_log (
                            id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                            user_id UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                            action  VARCHAR(50) NOT NULL,
                            at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE deletion_requests (
                                   id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                   user_id      UUID        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                                   scope        VARCHAR(30) NOT NULL,
                                   requested_at TIMESTAMPTZ NOT NULL DEFAULT now()
);