-- Where2Go: data halaman Ranking (foto, level, jumlah tag, posisi "kamu", foto tempat).
-- Aman dijalankan ulang. Jalankan sekali di Supabase SQL Editor.
begin;

-- Top Kontributor minggu ini: diurutkan dari jumlah check-in (jumlah tag hanya untuk penentu seri).
-- Mengembalikan 50 teratas + baris milik pengguna yang sedang login (is_me) walau di luar 50 besar.
create or replace function public.weekly_contributor_board()
returns table (rank bigint, display_name text, avatar_url text, points integer, tags bigint, check_ins bigint, is_me boolean)
language sql stable security definer set search_path = '' as $$
  with agg as (
    select c.user_id,
      count(*)::bigint as check_ins,
      sum(coalesce(cardinality(c.comfort_tags), 0) + coalesce(cardinality(c.activity_tags), 0))::bigint as tags
    from public.check_ins c
    where c.created_at >= date_trunc('week', now())
    group by c.user_id
  ), ranked as (
    select a.*, row_number() over (order by a.check_ins desc, a.tags desc, a.user_id) as rnk
    from agg a
  )
  select r.rnk,
    coalesce(nullif(pr.display_name, ''), nullif(pr.username, ''), 'Pengguna Where2Go')::text,
    coalesce(pr.avatar_url, '')::text,
    coalesce(pr.points, 0),
    r.tags, r.check_ins,
    r.user_id = auth.uid()
  from ranked r
  left join public.profiles pr on pr.id = r.user_id
  where r.rnk <= 50 or r.user_id = auth.uid()
  order by r.rnk;
$$;
grant execute on function public.weekly_contributor_board() to authenticated;
revoke all on function public.weekly_contributor_board() from public, anon;

-- Top Tempat minggu ini, lengkap dengan foto tempat.
create or replace function public.weekly_place_board()
returns table (rank bigint, place_id bigint, name text, address text, image_url text, check_ins bigint)
language sql stable security definer set search_path = '' as $$
  select row_number() over (order by count(c.id) desc, p.name),
    p.id::bigint, p.name::text, coalesce(p.address, '')::text, coalesce(p.image_url, '')::text, count(c.id)::bigint
  from public.places p
  join public.check_ins c on c.place_id = p.id
  where c.created_at >= date_trunc('week', now())
  group by p.id, p.name, p.address, p.image_url
  order by 1
  limit 50;
$$;
grant execute on function public.weekly_place_board() to authenticated;
revoke all on function public.weekly_place_board() from public, anon;

notify pgrst, 'reload schema';
commit;
