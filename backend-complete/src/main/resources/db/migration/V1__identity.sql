-- Staff accounts. Never deleted: "remove" means active = false.
create table app_user (
  id bigint generated always as identity primary key,
  username varchar(60) not null,
  full_name varchar(120) not null,
  password_hash varchar(100) not null,
  language varchar(2) not null,
  active boolean not null default true,
  failed_login_count int not null default 0,
  locked_until timestamptz,
  created_at timestamptz not null default now(),
  constraint uq_app_user_username unique (username),
  constraint ck_app_user_username_lower check (username = lower(username))
);

-- One account can hold several roles.
create table user_role (
  user_id bigint not null references app_user(id),
  role varchar(20) not null,
  primary key (user_id, role)
);

create table user_permission (
  user_id bigint not null references app_user(id),
  permission varchar(40) not null,
  primary key (user_id, permission)
);
