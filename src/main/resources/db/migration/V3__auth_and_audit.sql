-- Operator accounts, cookie sessions and the audit trail.

create table users (
    id uuid primary key,
    username varchar(80) not null,
    password_hash varchar(100) not null,
    role varchar(16) not null,
    enabled boolean not null default true,
    created_at timestamp with time zone not null,
    updated_at timestamp with time zone not null,
    constraint uq_users_username unique (username),
    constraint ck_users_role check (role in ('ADMIN', 'TELLER', 'AUDITOR'))
);

-- Opaque session tokens: only the SHA-256 hash of the cookie value is stored.
create table user_sessions (
    id uuid primary key,
    user_id uuid not null,
    token_hash varchar(64) not null,
    created_at timestamp with time zone not null,
    expires_at timestamp with time zone not null,
    constraint fk_sessions_user foreign key (user_id) references users (id) on delete cascade,
    constraint uq_sessions_token_hash unique (token_hash)
);
create index ix_user_sessions_user on user_sessions (user_id);
create index ix_user_sessions_expires on user_sessions (expires_at);

-- Append-only trail of who did what. Money movements audit in the same
-- transaction as the ledger posting; failed logins audit independently.
create table audit_log (
    id uuid primary key,
    occurred_at timestamp with time zone not null,
    actor_user_id uuid,
    actor_username varchar(80) not null,
    actor_role varchar(20),
    action varchar(60) not null,
    entity_type varchar(40) not null,
    entity_id uuid,
    amount numeric(19, 2),
    currency varchar(3),
    detail varchar(500),
    constraint fk_audit_actor foreign key (actor_user_id) references users (id)
);
create index ix_audit_log_occurred on audit_log (occurred_at desc);
create index ix_audit_log_actor on audit_log (actor_user_id);
create index ix_audit_log_entity on audit_log (entity_type, entity_id);
