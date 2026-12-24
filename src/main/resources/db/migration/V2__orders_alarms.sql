CREATE SEQUENCE seq_work_orders START WITH 1 INCREMENT BY 1 NOCACHE;
CREATE SEQUENCE seq_alarms START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE work_orders (
    id                 NUMBER(15)                   NOT NULL,
    wo_code            VARCHAR2(32 CHAR)            NOT NULL,
    source             VARCHAR2(12 CHAR)            NOT NULL,
    version            NUMBER(10)                   NOT NULL,
    assignment_no      NUMBER(10)                   NOT NULL,
    source_system      VARCHAR2(40 CHAR),
    external_ticket_id VARCHAR2(128 CHAR),
    upstream_status    VARCHAR2(10 CHAR),
    schedule_id        NUMBER(15),
    scheduled_at       TIMESTAMP(6) WITH TIME ZONE,
    creation_key       VARCHAR2(100 CHAR),
    creation_hash      VARCHAR2(64 CHAR),
    title              VARCHAR2(200 CHAR)           NOT NULL,
    description        CLOB,
    target_object      VARCHAR2(160 CHAR),
    priority           VARCHAR2(2 CHAR)             NOT NULL,
    cd_user_id         NUMBER(15),
    ft_user_id         NUMBER(15),
    status             VARCHAR2(24 CHAR)            NOT NULL,
    approval_mode      VARCHAR2(8 CHAR)             DEFAULT 'CD' NOT NULL,
    due_at             TIMESTAMP(6) WITH TIME ZONE,
    created_at         TIMESTAMP(6) WITH TIME ZONE  NOT NULL,
    closed_at          TIMESTAMP(6) WITH TIME ZONE,
    approver_type      VARCHAR2(10 CHAR),
    ai_confidence      NUMBER(5, 4),
    ai_note            CLOB,
    CONSTRAINT pk_work_orders PRIMARY KEY (id),
    CONSTRAINT fk_wo_sch FOREIGN KEY (schedule_id) REFERENCES schedules (id),
    CONSTRAINT fk_wo_cd FOREIGN KEY (cd_user_id) REFERENCES app_users (id),
    CONSTRAINT fk_wo_ft FOREIGN KEY (ft_user_id) REFERENCES app_users (id),
    CONSTRAINT uk_wo_code UNIQUE (wo_code),
    CONSTRAINT uk_wo_source UNIQUE (source_system, external_ticket_id),
    CONSTRAINT uk_wo_create UNIQUE (creation_key),
    CONSTRAINT ck_wo_source CHECK (source IN ('ALARM', 'MANUAL', 'SCHEDULED')),
    CONSTRAINT ck_wo_src_pair CHECK (
        (source = 'ALARM' AND source_system IS NOT NULL AND external_ticket_id IS NOT NULL AND target_object IS NOT NULL)
        OR (source <> 'ALARM' AND source_system IS NULL AND external_ticket_id IS NULL)
    ),
    CONSTRAINT ck_wo_sch_pair CHECK (
        (source = 'SCHEDULED' AND schedule_id IS NOT NULL)
        OR (source <> 'SCHEDULED' AND schedule_id IS NULL AND scheduled_at IS NULL)
    ),
    CONSTRAINT ck_wo_create_pair CHECK (
        (creation_key IS NULL AND creation_hash IS NULL)
        OR (creation_key IS NOT NULL AND creation_hash IS NOT NULL)
    ),
    CONSTRAINT ck_wo_prio CHECK (priority IN ('P1', 'P2', 'P3', 'P4')),
    CONSTRAINT ck_wo_status CHECK (status IN ('WAITING_CD', 'WAITING_FT', 'IN_PROGRESS', 'PAUSED', 'PENDING_APPROVAL', 'CLOSED', 'REJECTED_BY_CD')),
    CONSTRAINT ck_wo_appr_mode CHECK (approval_mode = 'CD'),
    CONSTRAINT ck_wo_ver CHECK (version >= 1),
    CONSTRAINT ck_wo_assign_no CHECK (assignment_no >= 0),
    CONSTRAINT ck_wo_ft_status CHECK (
        (status IN ('WAITING_CD', 'REJECTED_BY_CD') AND ft_user_id IS NULL)
        OR (status NOT IN ('WAITING_CD', 'REJECTED_BY_CD') AND ft_user_id IS NOT NULL)
    ),
    CONSTRAINT ck_wo_due CHECK (due_at IS NOT NULL OR (source = 'ALARM' AND assignment_no = 0)),
    CONSTRAINT ck_wo_closed CHECK (
        (status IN ('CLOSED', 'REJECTED_BY_CD') AND closed_at IS NOT NULL)
        OR (status NOT IN ('CLOSED', 'REJECTED_BY_CD') AND closed_at IS NULL)
    )
);

CREATE UNIQUE INDEX ux_wo_due_slot ON work_orders (
    CASE WHEN scheduled_at IS NOT NULL THEN schedule_id END,
    CASE WHEN scheduled_at IS NOT NULL THEN SYS_EXTRACT_UTC(scheduled_at) END
);

CREATE INDEX ix_wo_ft_list ON work_orders (ft_user_id, status, priority, due_at);
CREATE INDEX ix_wo_status_created ON work_orders (status, created_at);

CREATE TABLE alarms (
    id                NUMBER(15)                   NOT NULL,
    ticket_id         NUMBER(15)                   NOT NULL,
    source_system     VARCHAR2(40 CHAR)            NOT NULL,
    external_alarm_id VARCHAR2(128 CHAR)           NOT NULL,
    alarm_code        VARCHAR2(80 CHAR)            NOT NULL,
    target_object     VARCHAR2(160 CHAR)           NOT NULL,
    severity          VARCHAR2(16 CHAR)            NOT NULL,
    raw_payload       CLOB                         NOT NULL,
    alarm_status      VARCHAR2(10 CHAR)            DEFAULT 'ACTIVE' NOT NULL,
    received_at       TIMESTAMP(6) WITH TIME ZONE  NOT NULL,
    cleared_at        TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT pk_alarms PRIMARY KEY (id),
    CONSTRAINT fk_alarm_wo FOREIGN KEY (ticket_id) REFERENCES work_orders (id),
    CONSTRAINT uk_alarm_ext UNIQUE (ticket_id, external_alarm_id),
    CONSTRAINT ck_alarm_sev CHECK (severity IN ('CRITICAL', 'MAJOR', 'MINOR', 'WARNING')),
    CONSTRAINT ck_alarm_status CHECK (alarm_status IN ('ACTIVE', 'CLEARED')),
    CONSTRAINT ck_alarm_json CHECK (raw_payload IS JSON)
);

CREATE INDEX ix_alarm_ticket_recv ON alarms (ticket_id, received_at, id);
