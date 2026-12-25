-- ===== Адміністрування (ЛР3) =====
ALTER TABLE users ADD COLUMN blocked BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE system_settings (
    key        VARCHAR(60) PRIMARY KEY,
    value      INTEGER     NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- admin_id без зовнішнього ключа: журнал має переживати видалення облікового запису
CREATE TABLE admin_audit (
    id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    admin_id UUID         NOT NULL,
    action   VARCHAR(50)  NOT NULL,
    target   VARCHAR(255),
    at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
