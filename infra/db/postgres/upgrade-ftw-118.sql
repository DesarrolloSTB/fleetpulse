-- FTW-118: claim one daily fleet report per account and date.
CREATE TABLE IF NOT EXISTS daily_report_claim (
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    report_date DATE NOT NULL,
    PRIMARY KEY (account_id, report_date)
);
