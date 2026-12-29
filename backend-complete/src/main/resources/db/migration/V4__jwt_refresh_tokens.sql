-- Login moved from server sessions to JWT (decision 0007), so the session tables are not needed any more.
drop table spring_session_attributes;
drop table spring_session;

-- One row per refresh token. Only the SHA-256 hash is stored: a stolen database gives nobody a login.
-- family_id is the same for all tokens that came from one login.
create table refresh_token (
  id bigint generated always as identity primary key,
  user_id bigint not null references app_user(id),
  family_id uuid not null,
  token_hash varchar(64) not null,
  expires_at timestamptz not null,
  replaced_at timestamptz,
  constraint uq_refresh_token_hash unique (token_hash)
);
create index ix_refresh_token_user on refresh_token (user_id);
create index ix_refresh_token_family on refresh_token (family_id);
