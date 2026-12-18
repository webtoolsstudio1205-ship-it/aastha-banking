-- Phase 2 step 3: fee postings and daily savings interest accruals.
-- Fees credit GL 4000 Fee Income; interest accruals debit GL 5000 Interest Expense.
-- Both post through balanced journal entries, so customer balances stay derived.

alter table accounts add column interest_rate numeric(7, 4) not null default 0.0000;
alter table accounts add constraint ck_accounts_interest_rate
    check (interest_rate >= 0 and interest_rate <= 100);

alter table journal_entries drop constraint ck_journal_kind;
alter table journal_entries add constraint ck_journal_kind
    check (kind in ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER', 'OPENING', 'REVERSAL', 'ADJUSTMENT', 'FEE',
                    'INTEREST_ACCRUAL'));

create table interest_accruals (
    id uuid primary key,
    account_id uuid not null,
    accrual_date date not null,
    annual_rate numeric(7, 4) not null,
    balance_basis numeric(19, 2) not null,
    amount numeric(19, 2) not null,
    entry_id uuid not null,
    created_at timestamp with time zone not null,
    constraint fk_interest_accruals_account foreign key (account_id) references accounts (id),
    constraint fk_interest_accruals_entry foreign key (entry_id) references journal_entries (id),
    constraint uq_interest_accruals_account_date unique (account_id, accrual_date),
    constraint ck_interest_accruals_amount check (amount > 0),
    constraint ck_interest_accruals_rate check (annual_rate > 0 and annual_rate <= 100),
    constraint ck_interest_accruals_basis check (balance_basis > 0)
);

create index ix_interest_accruals_date on interest_accruals (accrual_date desc);
create index ix_interest_accruals_account on interest_accruals (account_id);
