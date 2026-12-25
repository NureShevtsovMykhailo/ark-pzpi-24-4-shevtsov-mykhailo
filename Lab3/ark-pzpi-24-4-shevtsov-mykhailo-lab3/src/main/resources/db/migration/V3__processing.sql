-- позначка «пакет вже враховано у хвилинних вікнах» для планового завдання агрегації
ALTER TABLE sensor_packets ADD COLUMN processed BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_packets_unprocessed ON sensor_packets (start_ts) WHERE processed = FALSE;
