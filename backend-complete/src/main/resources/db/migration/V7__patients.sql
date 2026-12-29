-- name_search and phone_search are cleaned copies, so a search finds the patient however it is typed.
create table patient (
  id bigint generated always as identity primary key,
  full_name varchar(120) not null,
  phone varchar(40) not null,
  birth_date date,
  notes varchar(2000) not null default '',
  name_search text not null,
  phone_search varchar(40) not null,
  created_at timestamptz not null default now()
);

create table medical_alert (
  patient_id bigint not null references patient(id),
  position int not null,
  text varchar(1000) not null,
  primary key (patient_id, position)
);
