-- Where2Go: ulasan berfoto + poin berjenjang, range budget per orang, dan feedback ke developer.
-- Aman dijalankan ulang. Jalankan sekali di Supabase SQL Editor
-- (setelah file-file migration sebelumnya).
begin;

-- =====================================================================================
-- 1. ULASAN BERFOTO & POIN BERJENJANG
--    Tag saja = 10 poin, + komentar (min. 15 huruf) = +5, + foto = +10  → maks. 25 poin.
--    Poin dihitung di SERVER (trigger), jadi tidak bisa diakali dari aplikasi.
-- =====================================================================================
alter table public.check_ins add column if not exists photo_url text;

alter table public.check_ins drop constraint if exists check_ins_points_earned_fixed;
alter table public.check_ins drop constraint if exists check_ins_points_earned_range;
alter table public.check_ins alter column points_earned drop default;
alter table public.check_ins alter column points_earned set default 10;
alter table public.check_ins
  add constraint check_ins_points_earned_range check (points_earned between 0 and 25);

create or replace function public.compute_checkin_points()
returns trigger language plpgsql set search_path = '' as $$
begin
  new.points_earned := 10
    + case when length(btrim(coalesce(new.comment, ''))) >= 15 then 5 else 0 end
    + case when nullif(btrim(coalesce(new.photo_url, '')), '') is not null then 10 else 0 end;
  return new;
end;
$$;
drop trigger if exists checkin_compute_points on public.check_ins;
create trigger checkin_compute_points
  before insert on public.check_ins
  for each row execute function public.compute_checkin_points();
-- Trigger lama award_checkin_points_and_count (AFTER INSERT) menambahkan new.points_earned ke profil.

-- Bucket foto ulasan: siapa pun boleh melihat, upload hanya ke folder akun sendiri.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('checkin-photos', 'checkin-photos', true, 5242880, array['image/jpeg', 'image/png'])
on conflict (id) do update set public = true, file_size_limit = 5242880,
  allowed_mime_types = array['image/jpeg', 'image/png'];
drop policy if exists checkin_photo_public_read on storage.objects;
create policy checkin_photo_public_read on storage.objects
  for select to anon, authenticated using (bucket_id = 'checkin-photos');
drop policy if exists checkin_photo_owner_insert on storage.objects;
create policy checkin_photo_owner_insert on storage.objects
  for insert to authenticated with check (
    bucket_id = 'checkin-photos' and (storage.foldername(name))[1] = (select auth.uid())::text
  );

-- Ulasan di detail tempat sekarang ikut membawa foto & poin; ulasan berfoto tanpa komentar juga tampil.
drop function if exists public.place_reviews(integer);
create function public.place_reviews(requested_place_id integer)
returns table (review_id bigint, author text, vibe text, comment text, created_at timestamptz,
               photo_url text, points_earned integer, place_rating smallint)
language sql stable security definer set search_path = '' as $$
  select c.id,
    coalesce(nullif(pr.username, ''), nullif(pr.display_name, ''), 'Pengguna Where2Go')::text,
    c.vibe::text, coalesce(c.comment, '')::text, c.created_at,
    c.photo_url::text, c.points_earned, c.place_rating
  from public.check_ins c
  left join public.profiles pr on pr.id = c.user_id
  where c.place_id = requested_place_id
    and (nullif(btrim(c.comment), '') is not null or c.photo_url is not null)
  order by (c.photo_url is not null) desc, c.created_at desc
  limit 100;
$$;
grant execute on function public.place_reviews(integer) to authenticated;
revoke all on function public.place_reviews(integer) from public, anon;

-- =====================================================================================
-- 2. RANGE BUDGET PER ORANG (Rupiah)
-- =====================================================================================
alter table public.places add column if not exists price_min integer check (price_min is null or price_min >= 0);
alter table public.places add column if not exists price_max integer check (price_max is null or price_max >= 0);
alter table public.place_submissions add column if not exists price_min integer check (price_min is null or price_min >= 0);
alter table public.place_submissions add column if not exists price_max integer check (price_max is null or price_max >= 0);

-- Admin bisa mengubah range budget lewat fungsi edit yang sama.
create or replace function public.admin_update_place(target_id bigint, changes jsonb)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin') then
    raise exception 'Hanya admin yang bisa mengubah tempat.' using errcode = '42501';
  end if;
  update public.places set
    name          = coalesce(nullif(btrim(changes->>'name'), ''), name),
    address       = coalesce(changes->>'address', address),
    phone         = coalesce(changes->>'phone', phone),
    category      = coalesce(nullif(changes->>'category', ''), category),
    description   = coalesce(changes->>'description', description),
    opening_hours = coalesce(changes->>'opening_hours', opening_hours),
    image_url     = case when changes ? 'image_url' then nullif(changes->>'image_url', '') else image_url end,
    facilities    = case when changes ? 'facilities'
                      then array(select jsonb_array_elements_text(changes->'facilities')) else facilities end,
    card_tags     = case when changes ? 'card_tags'
                      then array(select jsonb_array_elements_text(changes->'card_tags')) else card_tags end,
    min_order     = coalesce((changes->>'min_order')::integer, min_order),
    price_level   = coalesce(nullif(changes->>'price_level', ''), price_level),
    price_min     = case when changes ? 'price_min' then (changes->>'price_min')::integer else price_min end,
    price_max     = case when changes ? 'price_max' then (changes->>'price_max')::integer else price_max end,
    latitude      = case when changes ? 'latitude' then (changes->>'latitude')::double precision else latitude end,
    longitude     = case when changes ? 'longitude' then (changes->>'longitude')::double precision else longitude end
  where id = target_id;
  if not found then raise exception 'Tempat tidak ditemukan.'; end if;
end;
$$;
grant execute on function public.admin_update_place(bigint, jsonb) to authenticated;

-- Saat admin menyetujui pendaftaran, range budget ikut disalin ke tempat.
create or replace function public.review_place_submission(submission_id bigint, approved boolean)
returns void language plpgsql security definer set search_path = '' as $$
declare s public.place_submissions%rowtype;
begin
  if not exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin') then
    raise exception 'Akses hanya untuk admin.' using errcode = '42501';
  end if;
  select * into s from public.place_submissions where id = submission_id and status = 'PENDING' for update;
  if not found then raise exception 'Pendaftaran tidak ditemukan atau sudah ditinjau.'; end if;
  update public.place_submissions
  set status = case when approved then 'APPROVED' else 'REJECTED' end, updated_at = now()
  where id = submission_id;
  if approved then
    insert into public.places (
      name, address, latitude, longitude, description, opening_hours, image_url, facilities, card_tags,
      owner_id, category, phone, vibe, price_level, rating, min_order, price_min, price_max
    ) values (
      s.name, s.address, s.latitude, s.longitude, s.description, s.opening_hours, s.image_url, s.facilities,
      array[s.category] || coalesce(s.card_tags, '{}'::text[]),
      s.owner_id, s.category, s.phone, 'QUIET',
      case when coalesce(s.price_max, 0) >= 100000 then 'HIGH' when coalesce(s.price_max, 0) between 1 and 35000 then 'LOW' else 'MEDIUM' end,
      0, s.min_order, s.price_min, s.price_max
    );
  end if;
end;
$$;
grant execute on function public.review_place_submission(bigint, boolean) to authenticated;
revoke all on function public.review_place_submission(bigint, boolean) from public, anon;

-- =====================================================================================
-- 3. FEEDBACK KE DEVELOPER
-- =====================================================================================
create table if not exists public.app_feedback (
  id bigint generated by default as identity primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  category text not null check (category in ('BUG', 'IDEA', 'PLACE_DATA', 'RATING', 'OTHER')),
  rating smallint check (rating is null or rating between 1 and 5),
  message text not null default '',
  screenshot_url text,
  place_id integer references public.places(id) on delete set null,
  app_version text not null default '',
  device_info text not null default '',
  status text not null default 'NEW' check (status in ('NEW', 'IN_PROGRESS', 'DONE')),
  admin_reply text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists app_feedback_created_idx on public.app_feedback (created_at desc);
alter table public.app_feedback enable row level security;
grant select, insert on public.app_feedback to authenticated;
do $$
declare seq regclass;
begin
  seq := pg_get_serial_sequence('public.app_feedback', 'id');
  if seq is not null then execute format('grant usage, select on sequence %s to authenticated', seq); end if;
end $$;

drop policy if exists feedback_insert_own on public.app_feedback;
create policy feedback_insert_own on public.app_feedback for insert to authenticated
  with check ((select auth.uid()) = user_id and status = 'NEW' and admin_reply is null);
drop policy if exists feedback_read_own_or_admin on public.app_feedback;
create policy feedback_read_own_or_admin on public.app_feedback for select to authenticated
  using ((select auth.uid()) = user_id
         or exists (select 1 from public.profiles p where p.id = (select auth.uid()) and p.role = 'admin'));

-- Admin mengubah status & membalas.
create or replace function public.admin_respond_feedback(feedback_id bigint, new_status text, reply text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin') then
    raise exception 'Hanya admin yang bisa membalas masukan.' using errcode = '42501';
  end if;
  update public.app_feedback
  set status = coalesce(nullif(new_status, ''), status),
      admin_reply = coalesce(nullif(btrim(reply), ''), admin_reply),
      updated_at = now()
  where id = feedback_id;
end;
$$;
grant execute on function public.admin_respond_feedback(bigint, text, text) to authenticated;
revoke all on function public.admin_respond_feedback(bigint, text, text) from public, anon;

-- Ringkasan untuk admin: jumlah per kategori/status & rata-rata rating aplikasi.
create or replace function public.feedback_summary()
returns table (total bigint, new_count bigint, bug_count bigint, idea_count bigint, place_count bigint,
               avg_rating numeric, rating_count bigint)
language plpgsql stable security definer set search_path = '' as $$
begin
  if not exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin') then
    raise exception 'Hanya admin.' using errcode = '42501';
  end if;
  return query
  select count(*), count(*) filter (where f.status = 'NEW'),
         count(*) filter (where f.category = 'BUG'), count(*) filter (where f.category = 'IDEA'),
         count(*) filter (where f.category = 'PLACE_DATA'),
         round(avg(f.rating)::numeric, 2), count(f.rating)
  from public.app_feedback f;
end;
$$;
grant execute on function public.feedback_summary() to authenticated;

-- Screenshot masukan: path acak di folder akun sendiri.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('feedback-screenshots', 'feedback-screenshots', true, 5242880, array['image/jpeg', 'image/png'])
on conflict (id) do update set public = true, file_size_limit = 5242880,
  allowed_mime_types = array['image/jpeg', 'image/png'];
drop policy if exists feedback_shot_read on storage.objects;
create policy feedback_shot_read on storage.objects
  for select to authenticated using (bucket_id = 'feedback-screenshots');
drop policy if exists feedback_shot_insert on storage.objects;
create policy feedback_shot_insert on storage.objects
  for insert to authenticated with check (
    bucket_id = 'feedback-screenshots' and (storage.foldername(name))[1] = (select auth.uid())::text
  );

notify pgrst, 'reload schema';
commit;
