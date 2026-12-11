-- NimStream community backend for Supabase. Run the whole file once in the SQL editor.
--
-- Before you run it:
--   Authentication > Providers > Email: keep "Confirm email" ON. The owner role below is granted when the
--   owner's address is confirmed; with confirmation off, anyone could register that address first.
--
-- Security model: the app only ever holds the public anon key plus the signed-in user's token. Everything is
-- enforced here by row level security and security definer functions, never in the app.

-- ---------------------------------------------------------------------------------------------------------
-- Owner

create or replace function public.nim_owner_email() returns text
language sql immutable as $$ select 'kupretnaim828@gmail.com'::text $$;

-- ---------------------------------------------------------------------------------------------------------
-- Profiles

create table if not exists public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  username text not null check (username ~ '^[A-Za-z0-9_]{3,20}$'),
  display_name text not null default '' check (char_length(display_name) <= 40),
  avatar_seed int not null default floor(random() * 360)::int,
  role text not null default 'user' check (role in ('user', 'moderator', 'owner')),
  banned boolean not null default false,
  streak_current int not null default 0,
  streak_best int not null default 0,
  streak_last_day int not null default 0,
  last_seen timestamptz not null default now(),
  created_at timestamptz not null default now()
);
-- Picture versions: 0 = none, otherwise the unix time of the upload. The app builds the public URL itself from
-- the user id, so a profile can never point at someone else's server (no tracking pixels).
alter table public.profiles add column if not exists avatar_v int not null default 0;
alter table public.profiles add column if not exists banner_v int not null default 0;
create unique index if not exists profiles_username_lower on public.profiles (lower(username));
create index if not exists profiles_last_seen on public.profiles (last_seen desc);

create or replace function public.handle_new_user() returns trigger
language plpgsql security definer set search_path = public as $$
declare
  uname text := coalesce(nullif(new.raw_user_meta_data ->> 'username', ''), 'user' || substr(replace(new.id::text, '-', ''), 1, 8));
begin
  insert into public.profiles (id, username, display_name, role)
  values (
    new.id, uname, uname,
    case when lower(new.email) = lower(public.nim_owner_email()) and new.email_confirmed_at is not null then 'owner' else 'user' end
  );
  return new;
end $$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created after insert on auth.users
  for each row execute function public.handle_new_user();

-- The owner registers first and confirms by email later: promote at confirmation.
create or replace function public.promote_owner_on_confirm() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if lower(new.email) = lower(public.nim_owner_email()) then
    update public.profiles set role = 'owner' where id = new.id;
  end if;
  return new;
end $$;

drop trigger if exists on_auth_user_confirmed on auth.users;
create trigger on_auth_user_confirmed after update of email_confirmed_at on auth.users
  for each row when (old.email_confirmed_at is null and new.email_confirmed_at is not null)
  execute function public.promote_owner_on_confirm();

-- Role helpers (security definer so policies can ask without reading profiles themselves).
create or replace function public.is_staff() returns boolean
language sql stable security definer set search_path = public as $$
  select coalesce((select role in ('owner', 'moderator') from public.profiles where id = auth.uid()), false)
$$;

create or replace function public.can_post() returns boolean
language sql stable security definer set search_path = public as $$
  select coalesce((select not banned from public.profiles where id = auth.uid()), false)
$$;

alter table public.profiles enable row level security;
revoke all on public.profiles from anon, authenticated;
grant select on public.profiles to authenticated;
-- Members change only these columns of their own row; role, ban and streak are never writable from the app.
grant update (display_name, avatar_seed, avatar_v, banner_v) on public.profiles to authenticated;
drop policy if exists profiles_read on public.profiles;
create policy profiles_read on public.profiles for select to authenticated using (true);
drop policy if exists profiles_update_own on public.profiles;
create policy profiles_update_own on public.profiles for update to authenticated
  using (id = auth.uid()) with check (id = auth.uid());

-- Registration form: is this username free? Callable before signing up.
create or replace function public.username_available(p_username text) returns boolean
language sql stable security definer set search_path = public as $$
  select not exists (select 1 from public.profiles where lower(username) = lower(p_username))
$$;

-- ---------------------------------------------------------------------------------------------------------
-- Presence: the app calls this every minute while it is open; "online" means seen in the last 3 minutes.

create or replace function public.touch_presence() returns void
language sql security definer set search_path = public as $$
  update public.profiles set last_seen = now() where id = auth.uid()
$$;

create or replace function public.online_users() returns setof public.profiles
language sql stable security definer set search_path = public as $$
  select * from public.profiles
  where last_seen > now() - interval '3 minutes' and not banned
  order by (role = 'owner') desc, (role = 'moderator') desc, last_seen desc
  limit 100
$$;

-- ---------------------------------------------------------------------------------------------------------
-- Streak leaderboard. The app reports the epoch days it was active; the server derives the streak.
-- Days are client-reported, so this is a friendly ranking and not an anti-cheat one.

create table if not exists public.active_days (
  user_id uuid not null references public.profiles (id) on delete cascade,
  day int not null,
  primary key (user_id, day)
);
alter table public.active_days enable row level security;
revoke all on public.active_days from anon, authenticated;

create or replace function public.report_days(p_days int[]) returns void
language plpgsql security definer set search_path = public as $$
declare
  today int := floor(extract(epoch from now()) / 86400)::int;
  uid uuid := auth.uid();
  cur int;
  best int;
  last_day int;
begin
  if uid is null then raise exception 'not authenticated'; end if;
  if cardinality(p_days) > 200 then raise exception 'too many days'; end if;

  insert into public.active_days (user_id, day)
  select uid, d from unnest(p_days) as d where d between today - 120 and today + 1
  on conflict do nothing;

  with runs as (
    select day, day - row_number() over (order by day) as grp from public.active_days where user_id = uid
  ), agg as (
    select count(*)::int as n, max(day) as last_day from runs group by grp
  )
  select coalesce(max(n), 0), coalesce(max(n) filter (where agg.last_day >= today - 1), 0), coalesce(max(agg.last_day), 0)
  into best, cur, last_day from agg;

  update public.profiles
  set streak_current = cur, streak_best = greatest(streak_best, best), streak_last_day = last_day
  where id = uid;
end $$;

drop function if exists public.leaderboard(int);
create function public.leaderboard(p_limit int default 50)
returns table (
  id uuid, username text, display_name text, avatar_seed int, role text,
  streak_current int, streak_best int, last_seen timestamptz, avatar_v int, banner_v int
)
language sql stable security definer set search_path = public as $$
  select p.id, p.username, p.display_name, p.avatar_seed, p.role,
         case when p.streak_last_day >= floor(extract(epoch from now()) / 86400)::int - 1 then p.streak_current else 0 end,
         p.streak_best, p.last_seen, p.avatar_v, p.banner_v
  from public.profiles p
  where not p.banned and p.streak_best > 0
  order by 6 desc, p.streak_best desc, p.username
  limit least(greatest(p_limit, 1), 100)
$$;

-- ---------------------------------------------------------------------------------------------------------
-- Friends (follow)

create table if not exists public.follows (
  follower uuid not null references public.profiles (id) on delete cascade,
  followee uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (follower, followee),
  check (follower <> followee)
);
alter table public.follows enable row level security;
revoke all on public.follows from anon, authenticated;
grant select, insert, delete on public.follows to authenticated;
drop policy if exists follows_read on public.follows;
create policy follows_read on public.follows for select to authenticated using (follower = auth.uid() or followee = auth.uid());
drop policy if exists follows_add on public.follows;
create policy follows_add on public.follows for insert to authenticated with check (follower = auth.uid() and public.can_post());
drop policy if exists follows_remove on public.follows;
create policy follows_remove on public.follows for delete to authenticated using (follower = auth.uid());

-- ---------------------------------------------------------------------------------------------------------
-- Chat: receiver is null for the public lobby, a user id for a direct message.

create table if not exists public.messages (
  id bigint generated always as identity primary key,
  sender uuid not null references public.profiles (id) on delete cascade,
  receiver uuid references public.profiles (id) on delete cascade,
  body text not null check (char_length(body) between 1 and 500),
  created_at timestamptz not null default now()
);
create index if not exists messages_lobby on public.messages (id desc) where receiver is null;
create index if not exists messages_dm on public.messages (sender, receiver, id desc);
alter table public.messages enable row level security;
revoke all on public.messages from anon, authenticated;
grant select, insert, delete on public.messages to authenticated;
drop policy if exists messages_read on public.messages;
create policy messages_read on public.messages for select to authenticated
  using (receiver is null or sender = auth.uid() or receiver = auth.uid());
drop policy if exists messages_send on public.messages;
create policy messages_send on public.messages for insert to authenticated
  with check (sender = auth.uid() and public.can_post());
drop policy if exists messages_remove on public.messages;
create policy messages_remove on public.messages for delete to authenticated
  using (sender = auth.uid() or public.is_staff());

-- One message per second per member: enough to stop a flood, invisible to people typing.
create or replace function public.throttle_messages() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if exists (select 1 from public.messages where sender = new.sender and created_at > now() - interval '1 second') then
    raise exception 'slow down' using errcode = 'P0001';
  end if;
  return new;
end $$;
drop trigger if exists messages_throttle on public.messages;
create trigger messages_throttle before insert on public.messages for each row execute function public.throttle_messages();

-- ---------------------------------------------------------------------------------------------------------
-- Comments and likes. target is a content key made by the app, e.g. anime:{id}:{episodeId}, manga:{id}:{chapterId}.

create table if not exists public.comments (
  id bigint generated always as identity primary key,
  target text not null check (char_length(target) between 1 and 200),
  user_id uuid not null references public.profiles (id) on delete cascade,
  parent_id bigint references public.comments (id) on delete cascade,
  body text not null check (char_length(body) between 1 and 1000),
  like_count int not null default 0,
  created_at timestamptz not null default now()
);
create index if not exists comments_target on public.comments (target, id desc);
alter table public.comments enable row level security;
revoke all on public.comments from anon, authenticated;
grant select, insert, delete on public.comments to authenticated;
drop policy if exists comments_read on public.comments;
create policy comments_read on public.comments for select to authenticated using (true);
drop policy if exists comments_write on public.comments;
create policy comments_write on public.comments for insert to authenticated
  with check (user_id = auth.uid() and public.can_post());
drop policy if exists comments_remove on public.comments;
create policy comments_remove on public.comments for delete to authenticated
  using (user_id = auth.uid() or public.is_staff());

create or replace function public.throttle_comments() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if exists (select 1 from public.comments where user_id = new.user_id and created_at > now() - interval '3 seconds') then
    raise exception 'slow down' using errcode = 'P0001';
  end if;
  return new;
end $$;
drop trigger if exists comments_throttle on public.comments;
create trigger comments_throttle before insert on public.comments for each row execute function public.throttle_comments();

create table if not exists public.comment_likes (
  comment_id bigint not null references public.comments (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  primary key (comment_id, user_id)
);
alter table public.comment_likes enable row level security;
revoke all on public.comment_likes from anon, authenticated;
grant select, insert, delete on public.comment_likes to authenticated;
drop policy if exists comment_likes_read on public.comment_likes;
create policy comment_likes_read on public.comment_likes for select to authenticated using (user_id = auth.uid());
drop policy if exists comment_likes_add on public.comment_likes;
create policy comment_likes_add on public.comment_likes for insert to authenticated
  with check (user_id = auth.uid() and public.can_post());
drop policy if exists comment_likes_remove on public.comment_likes;
create policy comment_likes_remove on public.comment_likes for delete to authenticated using (user_id = auth.uid());

create or replace function public.count_comment_like() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if tg_op = 'INSERT' then
    update public.comments set like_count = like_count + 1 where id = new.comment_id;
  else
    update public.comments set like_count = greatest(like_count - 1, 0) where id = old.comment_id;
  end if;
  return null;
end $$;
drop trigger if exists comment_likes_count on public.comment_likes;
create trigger comment_likes_count after insert or delete on public.comment_likes
  for each row execute function public.count_comment_like();

-- Likes on the title, episode or chapter itself.
create table if not exists public.target_likes (
  target text not null check (char_length(target) between 1 and 200),
  user_id uuid not null references public.profiles (id) on delete cascade,
  primary key (target, user_id)
);
alter table public.target_likes enable row level security;
revoke all on public.target_likes from anon, authenticated;
grant select, insert, delete on public.target_likes to authenticated;
drop policy if exists target_likes_read on public.target_likes;
create policy target_likes_read on public.target_likes for select to authenticated using (true);
drop policy if exists target_likes_add on public.target_likes;
create policy target_likes_add on public.target_likes for insert to authenticated
  with check (user_id = auth.uid() and public.can_post());
drop policy if exists target_likes_remove on public.target_likes;
create policy target_likes_remove on public.target_likes for delete to authenticated using (user_id = auth.uid());

-- ---------------------------------------------------------------------------------------------------------
-- Reports and moderation

create table if not exists public.reports (
  id bigint generated always as identity primary key,
  reporter uuid not null references public.profiles (id) on delete cascade,
  kind text not null check (kind in ('comment', 'message', 'user')),
  ref text not null check (char_length(ref) <= 200),
  reason text not null default '' check (char_length(reason) <= 300),
  created_at timestamptz not null default now()
);
alter table public.reports enable row level security;
revoke all on public.reports from anon, authenticated;
grant select, insert on public.reports to authenticated;
drop policy if exists reports_send on public.reports;
create policy reports_send on public.reports for insert to authenticated with check (reporter = auth.uid());
drop policy if exists reports_read on public.reports;
create policy reports_read on public.reports for select to authenticated using (public.is_staff());

-- Staff ban members; a moderator cannot touch another moderator or the owner.
create or replace function public.set_banned(p_user uuid, p_banned boolean) returns void
language plpgsql security definer set search_path = public as $$
declare
  caller text := (select role from public.profiles where id = auth.uid());
  target text := (select role from public.profiles where id = p_user);
begin
  if caller is null or caller not in ('owner', 'moderator') then raise exception 'forbidden'; end if;
  if target is null or target = 'owner' or (target = 'moderator' and caller <> 'owner') then raise exception 'forbidden'; end if;
  update public.profiles set banned = p_banned where id = p_user;
end $$;

-- Only the owner appoints or removes moderators.
create or replace function public.set_role(p_user uuid, p_role text) returns void
language plpgsql security definer set search_path = public as $$
declare
  caller text := (select role from public.profiles where id = auth.uid());
  target text := (select role from public.profiles where id = p_user);
begin
  if caller is distinct from 'owner' then raise exception 'forbidden'; end if;
  if p_role not in ('user', 'moderator') or target is null or target = 'owner' then raise exception 'forbidden'; end if;
  update public.profiles set role = p_role where id = p_user;
end $$;

-- ---------------------------------------------------------------------------------------------------------
-- Profile pictures. Two public buckets; a member writes only <own id>/avatar.jpg or <own id>/banner.jpg.
-- Public read means the app shows them with a plain image URL. Size and type are enforced by the bucket.

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types) values
  ('avatars', 'avatars', true, 307200, array['image/jpeg']),
  ('banners', 'banners', true, 819200, array['image/jpeg'])
on conflict (id) do update
  set public = excluded.public, file_size_limit = excluded.file_size_limit, allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists nim_media_read on storage.objects;
create policy nim_media_read on storage.objects for select to public
  using (bucket_id in ('avatars', 'banners'));

drop policy if exists nim_media_insert on storage.objects;
create policy nim_media_insert on storage.objects for insert to authenticated
  with check (
    public.can_post() and (
      (bucket_id = 'avatars' and name = auth.uid()::text || '/avatar.jpg') or
      (bucket_id = 'banners' and name = auth.uid()::text || '/banner.jpg')
    )
  );

drop policy if exists nim_media_update on storage.objects;
create policy nim_media_update on storage.objects for update to authenticated
  using (
    (bucket_id = 'avatars' and name = auth.uid()::text || '/avatar.jpg') or
    (bucket_id = 'banners' and name = auth.uid()::text || '/banner.jpg')
  )
  with check (
    public.can_post() and (
      (bucket_id = 'avatars' and name = auth.uid()::text || '/avatar.jpg') or
      (bucket_id = 'banners' and name = auth.uid()::text || '/banner.jpg')
    )
  );

drop policy if exists nim_media_delete on storage.objects;
create policy nim_media_delete on storage.objects for delete to authenticated
  using (
    (bucket_id = 'avatars' and name = auth.uid()::text || '/avatar.jpg') or
    (bucket_id = 'banners' and name = auth.uid()::text || '/banner.jpg')
  );

-- Staff take a picture down: the profile stops pointing at it (the app then shows the default avatar and no
-- banner). A moderator cannot do this to the owner or another moderator.
create or replace function public.moderate_media(p_user uuid) returns void
language plpgsql security definer set search_path = public as $$
declare
  caller text := (select role from public.profiles where id = auth.uid());
  target text := (select role from public.profiles where id = p_user);
begin
  if caller is null or caller not in ('owner', 'moderator') then raise exception 'forbidden'; end if;
  if target is null or target = 'owner' or (target = 'moderator' and caller <> 'owner') then raise exception 'forbidden'; end if;
  update public.profiles set avatar_v = 0, banner_v = 0 where id = p_user;
end $$;

-- ---------------------------------------------------------------------------------------------------------
-- Function permissions: functions are executable by everyone unless revoked.

revoke execute on all functions in schema public from public, anon;
grant execute on function public.username_available(text) to anon, authenticated;
grant execute on function public.touch_presence() to authenticated;
grant execute on function public.online_users() to authenticated;
grant execute on function public.report_days(int[]) to authenticated;
grant execute on function public.leaderboard(int) to authenticated;
grant execute on function public.set_banned(uuid, boolean) to authenticated;
grant execute on function public.set_role(uuid, text) to authenticated;
grant execute on function public.moderate_media(uuid) to authenticated;
grant execute on function public.is_staff() to authenticated;
grant execute on function public.can_post() to authenticated;
