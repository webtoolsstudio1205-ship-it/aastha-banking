-- Account lifecycle (dormant) and available-balance holds.
-- Holds reserve funds without posting to the ledger; available balance is
-- derived as the ledger balance minus the sum of active holds.

alter table accounts drop constraint ck_accounts_status;
alter table accounts add constraint ck_accounts_status
    check (status in ('ACTIVE', 'FROZEN', 'DORMANT', 'CLOSED'));

create table account_holds (
    id uuid primary key,
    account_id uuid not null,
    amount numeric(19, 2) not null,
    reason varchar(200) not null,
    status varchar(16) not null,
    created_at timestamp with time zone not null,
    released_at timestamp with time zone,
    constraint fk_account_holds_account foreign key (account_id) references accounts (id),
    constraint ck_account_holds_amount check (amount > 0),
    constraint ck_account_holds_status check (status in ('ACTIVE', 'RELEASED')),
    constraint ck_account_holds_released check (
        (status = 'RELEASED' and released_at is not null)
        or (status = 'ACTIVE' and released_at is null)
    )
);

create index ix_account_holds_account on account_holds (account_id, status);
