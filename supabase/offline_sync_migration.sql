-- Where2Go: dukungan CRUD penuh untuk check-in milik sendiri (dipakai sinkronisasi offline-first).
-- Aman dijalankan ulang. Jalankan sekali di Supabase SQL Editor
-- (setelah reviews_budget_feedback_migration.sql).
begin;

-- Kapan baris terakhir diubah (dipakai strategi konflik last-write-wins).
alter table public.check_ins add column if not exists updated_at timestamptz not null default now();

-- Pengguna boleh MENGUBAH dan MENGHAPUS check-in miliknya sendiri.
grant update (vibe, comfort_tags, activity_tags, price_level, comment, place_rating, photo_url)
  on public.check_ins to authenticated;
grant delete on public.check_ins to authenticated;

drop policy if exists check_ins_update_own on public.check_ins;
create policy check_ins_update_own on public.check_ins for update to authenticated
  using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
drop policy if exists check_ins_delete_own on public.check_ins;
create policy check_ins_delete_own on public.check_ins for delete to authenticated
  using ((select auth.uid()) = user_id);

-- Poin dihitung ulang juga saat check-in diubah (mis. foto/komentar ditambahkan belakangan).
create or replace function public.compute_checkin_points()
returns trigger language plpgsql set search_path = '' as $$
begin
  new.points_earned := 10
    + case when length(btrim(coalesce(new.comment, ''))) >= 15 then 5 else 0 end
    + case when nullif(btrim(coalesce(new.photo_url, '')), '') is not null then 10 else 0 end;
  if tg_op = 'UPDATE' then new.updated_at := now(); end if;
  return new;
end;
$$;
drop trigger if exists checkin_compute_points on public.check_ins;
create trigger checkin_compute_points
  before insert or update on public.check_ins
  for each row execute function public.compute_checkin_points();

-- Rating rata-rata tempat dihitung ulang dari semua check-in yang tersisa.
create or replace function public.refresh_place_rating(target_place integer)
returns void language sql security definer set search_path = '' as $$
  update public.places p
  set rating = coalesce((select round(avg(c.place_rating)::numeric, 2) from public.check_ins c
                         where c.place_id = target_place and c.place_rating is not null), 0)
  where p.id = target_place;
$$;

-- Setelah UPDATE: selisih poin diterapkan ke profil, rating tempat dihitung ulang.
create or replace function public.adjust_after_checkin_update()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.points_earned <> old.points_earned then
    update public.profiles set points = greatest(0, coalesce(points, 0) + new.points_earned - old.points_earned), updated_at = now()
    where id = new.user_id;
  end if;
  if new.place_rating is distinct from old.place_rating then
    perform public.refresh_place_rating(new.place_id);
  end if;
  return new;
end;
$$;
drop trigger if exists checkin_after_update on public.check_ins;
create trigger checkin_after_update
  after update on public.check_ins
  for each row execute function public.adjust_after_checkin_update();

-- Setelah DELETE: poin dikurangi, jumlah check-in tempat dikurangi, rating dihitung ulang.
create or replace function public.adjust_after_checkin_delete()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  update public.profiles set points = greatest(0, coalesce(points, 0) - coalesce(old.points_earned, 10)), updated_at = now()
  where id = old.user_id;
  update public.places set check_in_count = greatest(0, coalesce(check_in_count, 0) - 1)
  where id = old.place_id;
  perform public.refresh_place_rating(old.place_id);
  return old;
end;
$$;
drop trigger if exists checkin_after_delete on public.check_ins;
create trigger checkin_after_delete
  after delete on public.check_ins
  for each row execute function public.adjust_after_checkin_delete();

notify pgrst, 'reload schema';
commit;
