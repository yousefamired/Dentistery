-- What the clinic offers. Never deleted: old visits and receipts still point to it.
create table catalog_item (
  id bigint generated always as identity primary key,
  name_ar varchar(120) not null,
  name_en varchar(120) not null,
  default_price numeric(12,2) not null,
  default_minutes int not null,
  active boolean not null default true,
  constraint ck_catalog_item_price check (default_price >= 0),
  constraint ck_catalog_item_minutes check (default_minutes between 5 and 480)
);
