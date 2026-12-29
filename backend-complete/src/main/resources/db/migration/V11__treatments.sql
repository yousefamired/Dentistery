create table treatment_record (
  id bigint generated always as identity primary key,
  booking_id bigint not null references booking(id),
  catalog_item_id bigint not null references catalog_item(id),
  tooth varchar(2),
  notes varchar(2000) not null default '',
  recorded_by bigint not null references app_user(id),
  recorded_at timestamptz not null
);
create index ix_treatment_record_booking on treatment_record (booking_id);

create table treatment_plan (
  id bigint generated always as identity primary key,
  patient_id bigint not null references patient(id),
  dentist_user_id bigint not null references app_user(id),
  description varchar(2000) not null,
  status varchar(10) not null,
  created_at timestamptz not null
);
create index ix_treatment_plan_patient on treatment_plan (patient_id);
