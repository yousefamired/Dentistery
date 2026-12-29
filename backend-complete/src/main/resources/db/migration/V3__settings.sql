-- Values that differ from clinic to clinic. Kept as data (not code) so the app can be resold
-- without code changes. Exactly one row, id = 1.
create table clinic_settings (
  id int primary key,
  clinic_name varchar(120) not null,
  currency varchar(3) not null,
  default_language varchar(2) not null,
  overtime_multiplier numeric(4,2) not null,
  pending_too_long_hours int not null,
  late_cancellation_hours int not null,
  constraint ck_clinic_settings_single_row check (id = 1)
);

insert into clinic_settings (id, clinic_name, currency, default_language, overtime_multiplier,
                             pending_too_long_hours, late_cancellation_hours)
values (1, 'My Clinic', 'EGP', 'ar', 1.00, 2, 2);
