-- Spring Modulith's own table (its documented schema): an event waits here until its listener has finished,
-- so it is not lost if the app stops in between.
create table event_publication (
  id uuid primary key,
  listener_id text not null,
  event_type text not null,
  serialized_event text not null,
  publication_date timestamptz not null,
  completion_date timestamptz,
  status text,
  completion_attempts int,
  last_resubmission_date timestamptz
);
create index ix_event_publication_completion on event_publication (completion_date);

-- One row per person and message: a type and its values, not a sentence, so each person reads it in their language.
create table notification (
  id bigint generated always as identity primary key,
  user_id bigint not null references app_user(id),
  type varchar(30) not null,
  params jsonb not null,
  created_at timestamptz not null,
  read_at timestamptz
);
create index ix_notification_user on notification (user_id, id desc);
create index ix_notification_unread on notification (user_id) where read_at is null;
