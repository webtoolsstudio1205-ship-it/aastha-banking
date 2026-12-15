-- Minimal chart of accounts for a deposit-taking bank.

insert into gl_accounts (code, name, type, normal_balance, parent_code, system_account, created_at) values
    ('1000', 'Cash on Hand',              'ASSET',     'DEBIT',  null, true, now()),
    ('1010', 'Due from Banks',            'ASSET',     'DEBIT',  null, true, now()),
    ('2000', 'Customer Deposits Control', 'LIABILITY', 'CREDIT', null, true, now()),
    ('3000', 'Share Capital',             'EQUITY',    'CREDIT', null, true, now()),
    ('4000', 'Fee Income',                'REVENUE',   'CREDIT', null, true, now()),
    ('5000', 'Interest Expense',          'EXPENSE',   'DEBIT',  null, true, now());
