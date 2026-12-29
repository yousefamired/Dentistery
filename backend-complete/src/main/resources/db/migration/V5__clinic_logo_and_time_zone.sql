alter table clinic_settings
  add column time_zone varchar(60) not null default 'Africa/Cairo',
  add column logo bytea,
  add column logo_type varchar(40);
