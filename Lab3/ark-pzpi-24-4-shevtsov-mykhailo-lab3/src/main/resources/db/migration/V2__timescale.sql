CREATE EXTENSION IF NOT EXISTS timescaledb;

-- сирі пакети: розбиття на частини по добі
SELECT create_hypertable('sensor_packets', 'start_ts',
                         chunk_time_interval => INTERVAL '1 day');

-- сирі сигнали зберігаються 30 діб (мінімізація даних з Vision & Scope)
SELECT add_retention_policy('sensor_packets', INTERVAL '30 days');