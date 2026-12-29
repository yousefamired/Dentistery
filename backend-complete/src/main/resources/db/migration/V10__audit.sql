-- Who changed what, when, and what it was before. Rows are only added.
create table audit_entry (
  id bigint generated always as identity primary key,
  record_type varchar(30) not null,
  record_id bigint not null,
  changed_by bigint not null references app_user(id),
  changed_at timestamptz not null,
  before jsonb,
  after jsonb
);
create index ix_audit_entry_record on audit_entry (record_type, record_id, id desc);

-- "Only added" is not left to the Java code: the database refuses to change or delete history.
create function refuse_audit_change() returns trigger language plpgsql as $$
begin
  raise exception 'audit_entry is append-only';
end $$;
create trigger tr_audit_entry_append_only before update or delete on audit_entry
  for each row execute function refuse_audit_change();
