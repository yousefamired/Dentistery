-- Needed to mix "same dentist" (=) and "overlapping time" (&&) in one constraint.
create extension if not exists btree_gist;

-- A normal week, valid from a date until a newer one starts. Old weeks stay, so the past never changes.
create table weekly_pattern (
  id bigint generated always as identity primary key,
  user_id bigint not null references app_user(id),
  effective_from date not null,
  constraint uq_weekly_pattern unique (user_id, effective_from)
);
create table weekly_pattern_hours (
  pattern_id bigint not null references weekly_pattern(id) on delete cascade,
  weekday varchar(9) not null,
  from_time time not null,
  to_time time not null,
  primary key (pattern_id, weekday, from_time),
  constraint ck_weekly_pattern_hours check (from_time < to_time)
);

-- Different hours on one date. No rows in schedule_exception_hours = a day off.
create table schedule_exception (
  id bigint generated always as identity primary key,
  user_id bigint not null references app_user(id),
  date date not null,
  constraint uq_schedule_exception unique (user_id, date)
);
create table schedule_exception_hours (
  exception_id bigint not null references schedule_exception(id) on delete cascade,
  from_time time not null,
  to_time time not null,
  primary key (exception_id, from_time),
  constraint ck_schedule_exception_hours check (from_time < to_time)
);

create table dentist_preferences (
  user_id bigint primary key references app_user(id),
  auto_accept boolean not null
);

-- A booking, and the visit it becomes. start_at is the clinic's own local time.
-- held_from / held_until is the time it keeps on the calendar. Empty = it keeps no time (cancelled, finished...).
create table booking (
  id bigint generated always as identity primary key,
  patient_id bigint not null references patient(id),
  dentist_user_id bigint not null references app_user(id),
  catalog_item_id bigint not null references catalog_item(id),
  start_at timestamp not null,
  planned_minutes int not null,
  status varchar(20) not null,
  actual_start timestamptz,
  actual_end timestamptz,
  late_cancellation boolean not null default false,
  held_from timestamp,
  held_until timestamp,
  late_warned_at timestamptz,
  pending_warned_at timestamptz,
  created_by bigint not null references app_user(id),
  created_at timestamptz not null,
  constraint ck_booking_minutes check (planned_minutes between 5 and 480),
  constraint ck_booking_held check ((held_from is null) = (held_until is null)),
  -- The last line of defence against double booking: PostgreSQL itself refuses two overlapping times.
  constraint ex_booking_dentist_time exclude using gist
    (dentist_user_id with =, tsrange(held_from, held_until) with &&) where (held_from is not null),
  constraint ex_booking_patient_time exclude using gist
    (patient_id with =, tsrange(held_from, held_until) with &&) where (held_from is not null)
);
create index ix_booking_start on booking (start_at);
create index ix_booking_dentist_start on booking (dentist_user_id, start_at);
create index ix_booking_patient_start on booking (patient_id, start_at);
-- A dentist treats one patient at a time.
create unique index uq_booking_in_treatment on booking (dentist_user_id) where status = 'IN_TREATMENT';
