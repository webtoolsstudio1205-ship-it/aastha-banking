-- Phase 2 step 1: reversal and manual-adjustment journal entries.
-- Reversals point at the original entry and are unique; both kinds carry a reason code.

alter table journal_entries drop constraint ck_journal_kind;
alter table journal_entries add constraint ck_journal_kind
    check (kind in ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER', 'OPENING', 'REVERSAL', 'ADJUSTMENT'));

alter table journal_entries add column reversal_of_entry_id uuid;
alter table journal_entries add column reason_code varchar(40);

alter table journal_entries add constraint fk_journal_reversal_of
    foreign key (reversal_of_entry_id) references journal_entries (id);

-- A REVERSAL always names the original entry and both new kinds explain why.
alter table journal_entries add constraint ck_journal_reversal_link
    check (
        (kind = 'REVERSAL' and reversal_of_entry_id is not null and reason_code is not null)
        or (kind <> 'REVERSAL' and reversal_of_entry_id is null)
    );
alter table journal_entries add constraint ck_journal_reason_required
    check (kind not in ('REVERSAL', 'ADJUSTMENT') or reason_code is not null);

-- An original entry can be reversed at most once.
create unique index uq_journal_reversal_of
    on journal_entries (reversal_of_entry_id)
    where reversal_of_entry_id is not null;

-- Balancing account for manual adjustments that do not move cash.
insert into gl_accounts (code, name, type, normal_balance, parent_code, system_account, created_at) values
    ('1990', 'Adjustment Suspense', 'ASSET', 'DEBIT', null, true, now());
