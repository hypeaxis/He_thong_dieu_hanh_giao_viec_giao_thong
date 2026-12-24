CREATE SEQUENCE seq_wo_evidences START WITH 1 INCREMENT BY 1 NOCACHE;
CREATE SEQUENCE seq_wo_events START WITH 1 INCREMENT BY 1 NOCACHE;

CREATE TABLE wo_evidences (
    id            NUMBER(15)                   NOT NULL,
    ticket_id     NUMBER(15)                   NOT NULL,
    assignment_no NUMBER(10)                   NOT NULL,
    submitted_by  NUMBER(15)                   NOT NULL,
    description   CLOB,
    image_keys    CLOB                         DEFAULT '[]' NOT NULL,
    submitted_at  TIMESTAMP(6) WITH TIME ZONE  NOT NULL,
    CONSTRAINT pk_wo_evidences PRIMARY KEY (id),
    CONSTRAINT fk_ev_wo FOREIGN KEY (ticket_id) REFERENCES work_orders (id),
    CONSTRAINT fk_ev_user FOREIGN KEY (submitted_by) REFERENCES app_users (id),
    CONSTRAINT uk_ev_turn UNIQUE (ticket_id, assignment_no),
    CONSTRAINT ck_ev_assign CHECK (assignment_no >= 1),
    CONSTRAINT ck_ev_json CHECK (image_keys IS JSON)
);

CREATE TABLE wo_events (
    id            NUMBER(15)                   NOT NULL,
    ticket_id     NUMBER(15)                   NOT NULL,
    actor_id      NUMBER(15),
    actor_type    VARCHAR2(12 CHAR)            NOT NULL,
    action        VARCHAR2(32 CHAR)            NOT NULL,
    from_status   VARCHAR2(24 CHAR),
    to_status     VARCHAR2(24 CHAR)            NOT NULL,
    reason        VARCHAR2(500 CHAR),
    created_at    TIMESTAMP(6) WITH TIME ZONE  NOT NULL,
    assignment_no NUMBER(10)                   NOT NULL,
    ft_user_id    NUMBER(15),
    wo_version    NUMBER(10)                   NOT NULL,
    CONSTRAINT pk_wo_events PRIMARY KEY (id),
    CONSTRAINT fk_evt_wo FOREIGN KEY (ticket_id) REFERENCES work_orders (id),
    CONSTRAINT fk_evt_actor FOREIGN KEY (actor_id) REFERENCES app_users (id),
    CONSTRAINT fk_evt_ft FOREIGN KEY (ft_user_id) REFERENCES app_users (id),
    CONSTRAINT uk_evt_ver UNIQUE (ticket_id, wo_version),
    CONSTRAINT ck_evt_actor_type CHECK (actor_type IN ('CD', 'FT', 'SYSTEM', 'SOURCE')),
    CONSTRAINT ck_evt_actor_id CHECK (
        (actor_type IN ('CD', 'FT') AND actor_id IS NOT NULL)
        OR (actor_type IN ('SYSTEM', 'SOURCE') AND actor_id IS NULL)
    ),
    CONSTRAINT ck_evt_action CHECK (action IN (
        'CREATED', 'ASSIGNED', 'CD_REJECTED', 'FT_REJECTED',
        'ACCEPTED', 'PAUSED', 'RESUMED', 'COMPLETED', 'REASSIGNED', 'APPROVED'
    )),
    CONSTRAINT ck_evt_from CHECK (
        (action = 'CREATED' AND from_status IS NULL)
        OR (action <> 'CREATED' AND from_status IN (
            'WAITING_CD', 'WAITING_FT', 'IN_PROGRESS', 'PAUSED', 'PENDING_APPROVAL', 'CLOSED', 'REJECTED_BY_CD'
        ))
    ),
    CONSTRAINT ck_evt_to CHECK (to_status IN (
        'WAITING_CD', 'WAITING_FT', 'IN_PROGRESS', 'PAUSED', 'PENDING_APPROVAL', 'CLOSED', 'REJECTED_BY_CD'
    )),
    CONSTRAINT ck_evt_assign CHECK (assignment_no >= 0),
    CONSTRAINT ck_evt_ver CHECK (wo_version >= 1)
);

CREATE INDEX ix_evt_ft_hist ON wo_events (ft_user_id, action, created_at, ticket_id);
CREATE INDEX ix_evt_turn_act ON wo_events (ticket_id, assignment_no, action);
