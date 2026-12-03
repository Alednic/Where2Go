-- Where2Go: data untuk halaman Statistik Kunjungan & Tag Komunitas pemilik usaha.
-- Aman dijalankan ulang. Jalankan sekali di Supabase SQL Editor.
begin;

-- Pemilik hanya melihat check-in di tempat miliknya sendiri.
-- visitor_key = hash (pengunjung + tempat), dipakai untuk menghitung repeat visitor tanpa membuka user_id.
create or replace function public.owner_place_checkins()
returns table (
  place_id bigint, place_name text, created_at timestamptz, vibe text, tags text[],
  place_rating smallint, comment text, author text, visitor_key text
)
language sql stable security definer set search_path = '' as $$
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
$$;
grant execute on function public.owner_place_checkins() to authenticated;
revoke all on function public.owner_place_checkins() from public, anon;

notify pgrst, 'reload schema';
commit;
