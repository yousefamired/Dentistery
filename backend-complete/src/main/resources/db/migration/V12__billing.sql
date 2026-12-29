-- What is owed. Never deleted: a wrong receipt is cancelled and a new one is issued.
create table receipt (
  id bigint generated always as identity primary key,
  number varchar(20),
  booking_id bigint not null references booking(id),
  patient_id bigint not null references patient(id),
  dentist_user_id bigint not null references app_user(id),
  status varchar(10) not null,
  discount_type varchar(10) not null,
  discount_value numeric(12,2) not null,
  tax_rate_percent numeric(5,2) not null,
  total numeric(12,2) not null,
  issued_by bigint references app_user(id),
  issued_at timestamptz,
  cancel_reason varchar(500),
  created_at timestamptz not null,
  constraint uq_receipt_number unique (number),
  constraint ck_receipt_issued check (status = 'DRAFT' or (number is not null and issued_by is not null and issued_at is not null)),
  constraint ck_receipt_cancelled check ((status = 'CANCELLED') = (cancel_reason is not null)),
  constraint ck_receipt_total check (total >= 0)
);
-- A visit has at most one receipt that is not cancelled.
create unique index uq_receipt_visit on receipt (booking_id) where status <> 'CANCELLED';
create index ix_receipt_patient on receipt (patient_id);
create index ix_receipt_issued_at on receipt (issued_at);

-- default_price is copied, so a new price list never changes an old receipt.
create table receipt_line (
  id bigint generated always as identity primary key,
  receipt_id bigint not null references receipt(id),
  treatment_id bigint not null,
  catalog_item_id bigint not null references catalog_item(id),
  tooth varchar(2),
  default_price numeric(12,2) not null,
  price numeric(12,2) not null,
  price_changed_by bigint references app_user(id),
  constraint ck_receipt_line_price check (price >= 0)
);
create index ix_receipt_line_receipt on receipt_line (receipt_id);

-- What was received. Today one payment pays the whole receipt; installments would only add rows here.
create table payment (
  id bigint generated always as identity primary key,
  receipt_id bigint not null references receipt(id),
  amount numeric(12,2) not null,
  method varchar(10) not null,
  received_by bigint not null references app_user(id),
  received_at timestamptz not null
);
create index ix_payment_receipt on payment (receipt_id);
create index ix_payment_receiver on payment (received_by, received_at);

-- The next receipt number. The row is locked while a number is taken, so there are no gaps and no doubles.
create table receipt_counter (
  id int primary key,
  next_number bigint not null,
  constraint ck_receipt_counter_single_row check (id = 1)
);
insert into receipt_counter (id, next_number) values (1, 1);
