-- Where2Go: status aktif/nonaktif tempat, hapus tempat, dan langganan Partner Pro.
-- Aman dijalankan ulang. Jalankan sekali di Supabase SQL Editor
-- (setelah owner_insights_migration.sql dan admin_edit_places_migration.sql).
begin;

-- 1. Status tempat --------------------------------------------------------------------
-- is_active = false: tempat disembunyikan dari Explore & Map (misalnya tutup sementara/renovasi).
alter table public.places add column if not exists is_active boolean not null default true;

-- Boleh dipakai admin, atau pemilik tempat itu sendiri.
create or replace function public.can_manage_place(target_id bigint)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.places p
    where p.id = target_id
      and (p.owner_id = auth.uid()
           or exists (select 1 from public.profiles pr where pr.id = auth.uid() and pr.role = 'admin'))
  );
$$;

create or replace function public.set_place_active(target_id bigint, active boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not public.can_manage_place(target_id) then
    raise exception 'Hanya admin atau pemilik tempat yang bisa mengubah status ini.' using errcode = '42501';
  end if;
  update public.places set is_active = active where id = target_id;
end;
$$;

-- Hapus permanen (tempat tutup selamanya). Check-in & favorit ikut terhapus (ON DELETE CASCADE).
create or replace function public.delete_place(target_id bigint)
returns void language plpgsql security definer set search_path = '' as $$
declare p public.places%rowtype;
begin
  if not public.can_manage_place(target_id) then
    raise exception 'Hanya admin atau pemilik tempat yang bisa menghapus tempat ini.' using errcode = '42501';
  end if;
  select * into p from public.places where id = target_id;
  delete from public.places where id = target_id;
  -- Pendaftaran asalnya ikut dihapus supaya tidak muncul lagi di Dashboard pemilik.
  delete from public.place_submissions s
  where s.owner_id = p.owner_id and s.name = p.name and s.status = 'APPROVED';
end;
$$;

grant execute on function public.can_manage_place(bigint) to authenticated;
grant execute on function public.set_place_active(bigint, boolean) to authenticated;
grant execute on function public.delete_place(bigint) to authenticated;
revoke all on function public.set_place_active(bigint, boolean) from public, anon;
revoke all on function public.delete_place(bigint) from public, anon;

-- Pemilik boleh membatalkan pendaftaran yang masih menunggu / ditolak.
grant delete on public.place_submissions to authenticated;
drop policy if exists submissions_delete_own on public.place_submissions;
create policy submissions_delete_own on public.place_submissions for delete to authenticated
  using ((select auth.uid()) = owner_id and status <> 'APPROVED');

-- 2. Langganan Partner Pro --------------------------------------------------------------
create table if not exists public.partner_subscriptions (
  user_id uuid primary key references auth.users(id) on delete cascade,
  plan text not null check (plan in ('MONTHLY', 'YEARLY')),
  started_at timestamptz not null default now(),
  expires_at timestamptz not null
);
alter table public.partner_subscriptions enable row level security;
grant select on public.partner_subscriptions to authenticated;
drop policy if exists subscriptions_read_own on public.partner_subscriptions;
create policy subscriptions_read_own on public.partner_subscriptions for select to authenticated
  using ((select auth.uid()) = user_id);

create or replace function public.has_partner_subscription()
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.partner_subscriptions s where s.user_id = auth.uid() and s.expires_at > now())
      or exists (select 1 from public.profiles p where p.id = auth.uid() and p.role = 'admin');
$$;

-- MODE DEMO: langganan langsung aktif tanpa pembayaran.
-- Untuk produksi, ganti dengan verifikasi pembayaran (Google Play Billing / payment gateway).
create or replace function public.start_partner_subscription(plan_code text)
returns timestamptz language plpgsql security definer set search_path = '' as $$
declare
  span interval := case plan_code when 'YEARLY' then interval '1 year' else interval '1 month' end;
  result timestamptz;
begin
  if auth.uid() is null then raise exception 'Silakan masuk dulu.' using errcode = '42501'; end if;
  if plan_code not in ('MONTHLY', 'YEARLY') then raise exception 'Paket tidak dikenal.'; end if;
  insert into public.partner_subscriptions as s (user_id, plan, started_at, expires_at)
  values (auth.uid(), plan_code, now(), now() + span)
  on conflict (user_id) do update
    set plan = excluded.plan,
        expires_at = greatest(s.expires_at, now()) + span
  returning s.expires_at into result;
  return result;
end;
$$;

grant execute on function public.has_partner_subscription() to authenticated;
grant execute on function public.start_partner_subscription(text) to authenticated;
revoke all on function public.start_partner_subscription(text) from public, anon;

-- Statistik & Tag Komunitas hanya untuk pelanggan Partner Pro (dicek di server).
create or replace function public.owner_place_checkins()
returns table (
  place_id bigint, place_name text, created_at timestamptz, vibe text, tags text[],
  place_rating smallint, comment text, author text, visitor_key text
)
language plpgsql stable security definer set search_path = '' as $$
#variable_conflict use_column
begin
  if not public.has_partner_subscription() then
    raise exception 'Fitur ini khusus pelanggan Partner Pro.' using errcode = '42501';
  end if;
  return query
  select p.id::bigint, p.name::text, c.created_at, c.vibe::text,
    (coalesce(c.comfort_tags, '{}'::text[]) || coalesce(c.activity_tags, '{}'::text[]))::text[],
    c.place_rating, coalesce(c.comment, '')::text,
    coalesce(nullif(pr.username, ''), nullif(pr.display_name, ''), 'Pengguna Where2Go')::text,
    md5(c.user_id::text || ':' || p.id::text)
  from public.places p
  join public.check_ins c on c.place_id = p.id
  left join public.profiles pr on pr.id = c.user_id
  where p.owner_id = auth.uid()
  order by c.created_at desc
  limit 1000;
end;
$$;
grant execute on function public.owner_place_checkins() to authenticated;
revoke all on function public.owner_place_checkins() from public, anon;

notify pgrst, 'reload schema';
commit;
