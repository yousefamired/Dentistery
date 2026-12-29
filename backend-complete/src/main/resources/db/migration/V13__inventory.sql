create table supply (
  id bigint generated always as identity primary key,
  name varchar(120) not null,
  unit varchar(40) not null,
  quantity numeric(12,2) not null,
  low_stock_limit numeric(12,2) not null,
  active boolean not null default true,
  constraint ck_supply_quantity check (quantity >= 0)
);
create table stock_movement (
  id bigint generated always as identity primary key,
  supply_id bigint not null references supply(id),
  change numeric(12,2) not null,
  reason varchar(200) not null default '',
  by_user bigint not null references app_user(id),
  at timestamptz not null
);
create index ix_stock_movement_supply on stock_movement (supply_id, id desc);

create table instrument (
  id bigint generated always as identity primary key,
  name varchar(120) not null,
  status varchar(20) not null,
  changed_by bigint not null references app_user(id),
  changed_at timestamptz not null
);
-- from_status is empty for the first row: the day the instrument was added.
create table instrument_status_change (
  id bigint generated always as identity primary key,
  instrument_id bigint not null references instrument(id),
  from_status varchar(20),
  to_status varchar(20) not null,
  by_user bigint not null references app_user(id),
  at timestamptz not null
);
create index ix_instrument_status_change on instrument_status_change (instrument_id, id desc);
