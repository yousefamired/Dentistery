-- Terms start on a date. Old terms stay, so old months can still be explained.
create table salary_terms (
  id bigint generated always as identity primary key,
  user_id bigint not null references app_user(id),
  monthly_salary numeric(12,2) not null,
  days_per_week int not null,
  hours_per_day numeric(4,2) not null,
  effective_from date not null,
  constraint uq_salary_terms unique (user_id, effective_from),
  constraint ck_salary_terms check (monthly_salary >= 0 and days_per_week between 1 and 7 and hours_per_day > 0 and hours_per_day <= 24)
);

-- A copy of everything the salary was worked out with, so a past month never changes. month = its first day.
create table monthly_payroll (
  id bigint generated always as identity primary key,
  user_id bigint not null references app_user(id),
  month date not null,
  monthly_salary numeric(12,2) not null,
  days_per_week int not null,
  hours_per_day numeric(4,2) not null,
  extra_hours numeric(6,2) not null,
  missing_hours numeric(6,2) not null,
  overtime_multiplier numeric(4,2) not null,
  constraint uq_monthly_payroll unique (user_id, month),
  constraint ck_monthly_payroll check (extra_hours >= 0 and missing_hours >= 0)
);
