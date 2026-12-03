-- Where2Go: hanya admin yang boleh mengubah data tempat (jam buka, harga, foto, dll).
-- Aman dijalankan ulang. Jalankan sekali di Supabase SQL Editor.
begin;

-- Pengguna biasa tetap tidak punya izin UPDATE langsung ke tabel places.
-- Perubahan hanya lewat fungsi ini, yang mengecek role admin di server.
create or replace function public.admin_update_place(target_id bigint, changes jsonb)
returns void
language plpgsql
security definer
set search_path = ''
as $$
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
    latitude      = case when changes ? 'latitude' then (changes->>'latitude')::double precision else latitude end,
    longitude     = case when changes ? 'longitude' then (changes->>'longitude')::double precision else longitude end
  where id = target_id;

  if not found then
    raise exception 'Tempat tidak ditemukan.';
  end if;
end;
$$;

grant execute on function public.admin_update_place(bigint, jsonb) to authenticated;
revoke all on function public.admin_update_place(bigint, jsonb) from public, anon;

notify pgrst, 'reload schema';
commit;
