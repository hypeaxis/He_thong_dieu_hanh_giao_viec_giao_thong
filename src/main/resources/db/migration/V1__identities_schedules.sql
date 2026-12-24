CREATE SEQUENCE seq_app_users START WITH 1 INCREMENT BY 1 NOCACHE;
CREATE SEQUENCE seq_user_devices START WITH 1 INCREMENT BY 1 NOCACHE;
CREATE SEQUENCE seq_schedules START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE app_users (
    id            NUMBER(15)         NOT NULL,
    username      VARCHAR2(64 CHAR)  NOT NULL,
    password_hash VARCHAR2(255 CHAR) NOT NULL,
    full_name     VARCHAR2(160 CHAR) NOT NULL,
    phone         VARCHAR2(32 CHAR),
    role          VARCHAR2(10 CHAR)  NOT NULL,
    is_active     NUMBER(1)          DEFAULT 1 NOT NULL,
    CONSTRAINT pk_app_users PRIMARY KEY (id),
    CONSTRAINT uk_usr_name UNIQUE (username),
    CONSTRAINT ck_usr_role CHECK (role IN ('ADMIN', 'CD', 'FT')),
    CONSTRAINT ck_usr_active CHECK (is_active IN (0, 1))
);

CREATE TABLE user_devices (
    id               NUMBER(15)                   NOT NULL,
    user_id          NUMBER(15)                   NOT NULL,
    device_id        VARCHAR2(128 CHAR)           NOT NULL,
    device_name      VARCHAR2(160 CHAR)           NOT NULL,
    platform         VARCHAR2(16 CHAR)            NOT NULL,
    push_token       VARCHAR2(1000 CHAR),
    is_active        NUMBER(1)                    DEFAULT 1 NOT NULL,
    last_seen_at     TIMESTAMP(6) WITH TIME ZONE  NOT NULL,
    binding_id       VARCHAR2(64 CHAR)            NOT NULL,
    registration_seq NUMBER(15)                   DEFAULT 0 NOT NULL,
    CONSTRAINT pk_user_devices PRIMARY KEY (id),
    CONSTRAINT fk_dev_user FOREIGN KEY (user_id) REFERENCES app_users (id),
    CONSTRAINT uk_dev_install UNIQUE (device_id),
    CONSTRAINT uk_dev_token UNIQUE (push_token),
    CONSTRAINT ck_dev_platform CHECK (platform IN ('ANDROID')),
    CONSTRAINT ck_dev_active CHECK (is_active IN (0, 1)),
    CONSTRAINT ck_dev_reg_seq CHECK (registration_seq BETWEEN 0 AND 999999999999999)
);

CREATE INDEX ix_dev_user_active ON user_devices (user_id, is_active);

CREATE TABLE schedules (
    id               NUMBER(15)                   NOT NULL,
    title            VARCHAR2(200 CHAR)           NOT NULL,
    cron_expr        VARCHAR2(120 CHAR)           NOT NULL,
    priority         VARCHAR2(2 CHAR)             NOT NULL,
    is_active        NUMBER(1)                    NOT NULL,
    next_run_at      TIMESTAMP(6) WITH TIME ZONE,
    version          NUMBER(10)                   DEFAULT 1 NOT NULL,
    ft_user_id       NUMBER(15)                   NOT NULL,
    duration_minutes NUMBER(10)                   NOT NULL,
    CONSTRAINT pk_schedules PRIMARY KEY (id),
    CONSTRAINT fk_sch_ft FOREIGN KEY (ft_user_id) REFERENCES app_users (id),
    CONSTRAINT ck_sch_prio CHECK (priority IN ('P1', 'P2', 'P3', 'P4')),
    CONSTRAINT ck_sch_active CHECK (is_active IN (0, 1)),
    CONSTRAINT ck_sch_next_run CHECK ((is_active = 1 AND next_run_at IS NOT NULL) OR (is_active = 0 AND next_run_at IS NULL)),
    CONSTRAINT ck_sch_duration CHECK (duration_minutes BETWEEN 1 AND 525600),
    CONSTRAINT ck_sch_ver CHECK (version >= 1)
);

CREATE INDEX ix_sch_active_next ON schedules (is_active, next_run_at);
