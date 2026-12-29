-- The usual costs. filled_from = the first month that gets it (moves forward when a stopped cost starts again).
create table recurring_expense (
  id bigint generated always as identity primary key,
  name varchar(120) not null,
  usual_amount numeric(12,2) not null,
  active boolean not null,
  filled_from date not null,
  constraint ck_recurring_expense_amount check (usual_amount >= 0)
);

-- What was really paid. recurring_expense_id is empty for a one-off cost.
create table monthly_expense (
  id bigint generated always as identity primary key,
  month date not null,
  name varchar(120) not null,
  amount numeric(12,2) not null,
  recurring_expense_id bigint references recurring_expense(id),
  -- A monthly cost appears once per month, even if two computers open the month at the same second.
  constraint uq_monthly_expense unique (month, recurring_expense_id),
  constraint ck_monthly_expense_amount check (amount >= 0)
);
