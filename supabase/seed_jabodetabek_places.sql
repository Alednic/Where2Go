-- Where2Go: isi awal TEMPAT MAKAN & MINUM populer di Jabodetabek.
-- Koordinat diambil dari OpenStreetMap (Photon geocoder), bukan tebakan.
-- Foto (image_url), jam buka, minimum order, dan info halal sengaja dikosongkan:
-- isi lewat Profil > Setting > Kelola Tempat (Admin) supaya sesuai kenyataan.
-- Aman dijalankan ulang: tempat yang namanya sudah ada tidak dimasukkan lagi.
begin;

alter table public.places add column if not exists is_active boolean not null default true;

-- Bersihkan tempat non-kuliner dari versi seed sebelumnya (hanya yang dibuat seed: tanpa pemilik).
delete from public.places
where owner_id is null
  and name in ('Taman Suropati', 'Taman Menteng', 'Lapangan Banteng', 'Hutan Kota Gelora Bung Karno',
               'Taman Kota 1 BSD', 'Scientia Square Park', 'Kebun Raya Bogor', 'Danau Kenanga UI',
               'Perpustakaan Nasional RI', 'Perpustakaan Jakarta Cikini', 'Taman Literasi Martha Christina Tiahahu',
               'Taman Ismail Marzuki', 'Kota Tua Jakarta', 'Monumen Nasional', 'Pos Bloc Jakarta',
               'The Breeze BSD City', 'QBig BSD City', 'Living World Alam Sutera', 'Mall @ Alam Sutera',
               'Bintaro Jaya Xchange Mall', 'Summarecon Mall Bekasi', 'PIK Avenue');

insert into public.places (name, address, latitude, longitude, category, vibe, price_level,
                           card_tags, facilities, description, opening_hours, min_order, rating, is_active)
select v.name, v.address, v.lat, v.lon, v.category, v.vibe, v.price_level,
       v.card_tags, v.facilities, v.description, '', 0, 0, true
from (values
  -- ===== Gading Serpong, BSD, Alam Sutera (dekat UMN) =====
  ('Bakmi Sedjuk', 'Jl. Scientia Boulevard, Gading Serpong', -6.2578219, 106.6161977, 'Restoran', 'LIVELY', 'LOW',
     array['Mie & Bakso','Budget','Makan Siang'], array['AC'], 'Bakmi di Scientia Boulevard, dekat kampus UMN.'),
  ('Bakmi Along', 'Ruko Pisa Grande Blok E, Gading Serpong', -6.2594069, 106.6309687, 'Restoran', 'LIVELY', 'LOW',
     array['Mie & Bakso','Budget','Sarapan'], array[]::text[], 'Bakmi di Ruko Pisa Grande, Gading Serpong.'),
  ('Bakmi CongKee', 'Maggiore Square, Summarecon Serpong', -6.2732882, 106.6381997, 'Restoran', 'LIVELY', 'LOW',
     array['Mie & Bakso','Budget'], array[]::text[], 'Bakmi di kawasan Maggiore Square, Summarecon Serpong.'),
  ('Bakmi Palu', 'Jl. Sutera Olivia III, Alam Sutera', -6.2376515, 106.6588636, 'Restoran', 'LIVELY', 'LOW',
     array['Mie & Bakso','Budget'], array[]::text[], 'Bakmi di Alam Sutera.'),
  ('Bakmi Bangka Asli 17', 'Jl. Griya Loka Raya, Rawa Buntu, Tangerang Selatan', -6.3057612, 106.6799579, 'Restoran', 'LIVELY', 'LOW',
     array['Mie & Bakso','Budget','Sarapan'], array[]::text[], 'Bakmi bangka di Griya Loka, BSD.'),
  ('Pempek Golden 18', 'Jl. Raya Serpong, Lengkong Karya, Tangerang Selatan', -6.2749389, 106.6599889, 'Restoran', 'LIVELY', 'LOW',
     array['Masakan Nusantara','Budget','Pedas'], array[]::text[], 'Pempek di Jalan Raya Serpong.'),
  ('Pempek Kenari', 'Jl. BSD Grand Boulevard, Rawa Buntu, Tangerang Selatan', -6.2997159, 106.6694094, 'Restoran', 'LIVELY', 'MEDIUM',
     array['Masakan Nusantara','Pedas','Makan Siang'], array['AC','Parkir'], 'Pempek di BSD Grand Boulevard.'),
  ('Sate Mak Syukur', 'Simpang Susun BSD, BSD City', -6.3046267, 106.6437721, 'Restoran', 'LIVELY', 'MEDIUM',
     array['Sate','Masakan Nusantara','Makan Malam'], array['Parkir'], 'Sate padang di kawasan Simpang Susun BSD.'),
  ('Sate Pasar Lama', 'Jl. Boulevard Gading Serpong, Pakulonan Barat', -6.2336931, 106.6321459, 'Restoran', 'LIVELY', 'MEDIUM',
     array['Sate','Non-Halal','Makan Malam'], array['Parkir'], 'Sate khas Pasar Lama Tangerang di Gading Serpong (non-halal).'),
  ('Soto Betawi H. Mamat BSD', 'Simpang Susun BSD, BSD City', -6.304736, 106.6442656, 'Restoran', 'LIVELY', 'MEDIUM',
     array['Masakan Nusantara','Porsi Besar','Makan Siang'], array['Parkir'], 'Soto betawi di Simpang Susun BSD.'),
  ('Nasi Uduk Kebon Kacang', 'Jl. BSD Raya Utama, BSD City', -6.3047627, 106.6432357, 'Warung Makan', 'LIVELY', 'LOW',
     array['Masakan Nusantara','Sarapan','Budget'], array['Parkir'], 'Nasi uduk di kawasan Simpang Susun BSD.'),
  ('Martabak Aro Kelapa Dua', 'Jl. Kano Raya, Cibogo, Kelapa Dua', -6.2408449, 106.6241897, 'Street Food', 'LIVELY', 'LOW',
     array['Martabak','Buka Malam','Budget'], array[]::text[], 'Martabak manis dan telur di Kelapa Dua, dekat Gading Serpong.'),
  ('Bakso Soeltan Djawa', 'Jl. Kalimantan, Rawa Mekar Jaya, Tangerang Selatan', -6.3006462, 106.6851417, 'Restoran', 'LIVELY', 'LOW',
     array['Mie & Bakso','Budget','Porsi Besar'], array['Parkir'], 'Bakso di Jalan Kalimantan, BSD.'),
  ('Ramen for the Soul', 'Jl. BSD Boulevard Utara, Lengkong Kulon', -6.2852033, 106.6241531, 'Restoran', 'QUIET', 'MEDIUM',
     array['Jepang','Makan Malam','Date'], array['AC'], 'Ramen di BSD Boulevard Utara.'),
  ('Roti Bakar Eddy Ciater', 'Jl. Ciater Raya, Rawa Mekar Jaya, Tangerang Selatan', -6.3125416, 106.6911204, 'Street Food', 'LIVELY', 'LOW',
     array['Roti & Kue','Buka Malam','Nongkrong','Budget'], array['Parkir'], 'Roti bakar legendaris dari Blok M, cabang Ciater.'),

  -- ===== Kafe & kedai kopi Jakarta / Depok =====
  ('Tanamera Coffee', 'Jl. Teluk Betung, Tanah Abang, Jakarta Pusat', -6.1955736, 106.8168132, 'Kafe', 'STUDY', 'MEDIUM',
     array['Ngopi','Kopi Enak','Nugas','Wi-Fi Kencang'], array['Wi-Fi','AC','Colokan'], 'Kedai kopi roastery lokal di kawasan Thamrin.'),
  ('Toko Kopi TUKU Cipete', 'Jl. Cipete Raya, Cilandak, Jakarta Selatan', -6.2776487, 106.8014764, 'Kafe', 'LIVELY', 'LOW',
     array['Ngopi','Budget','Nongkrong','Kopi Enak'], array['Parkir'], 'Kedai kopi susu tetangga yang legendaris di Cipete.'),
  ('Filosofi Kopi', 'Jl. M.H. Thamrin, Menteng, Jakarta Pusat', -6.1875876, 106.8234765, 'Kafe', 'LIVELY', 'MEDIUM',
     array['Ngopi','Kopi Enak','Nongkrong','Instagramable'], array['Wi-Fi','AC'], 'Kedai kopi yang terkenal dari film Filosofi Kopi.'),
  ('Anomali Coffee Senopati', 'Jl. Senopati, Kebayoran Baru, Jakarta Selatan', -6.2307194, 106.8081821, 'Kafe', 'STUDY', 'MEDIUM',
     array['Ngopi','Kopi Enak','Nugas','Colokan Banyak'], array['Wi-Fi','AC','Colokan'], 'Kopi nusantara single origin di Senopati.'),
  ('Kopi Kalyan', 'Jl. Cikajang, Kebayoran Baru, Jakarta Selatan', -6.2432385, 106.8091607, 'Kafe', 'STUDY', 'MEDIUM',
     array['Ngopi','Nugas','Tenang','Kopi Enak'], array['Wi-Fi','AC','Colokan'], 'Kafe tenang yang sering dipakai untuk kerja dan nugas.'),
  ('Kopi Nako Tanah Abang', 'Jl. Tanah Abang I, Gambir, Jakarta Pusat', -6.1725077, 106.8209186, 'Kafe', 'LIVELY', 'LOW',
     array['Ngopi','Budget','Nongkrong','Instagramable'], array['Wi-Fi','Parkir'], 'Kafe kopi dengan area semi-outdoor.'),
  ('Kopi Nako Margonda', 'Jl. Raya Margonda, Depok', -6.3969628, 106.8205295, 'Kafe', 'LIVELY', 'LOW',
     array['Ngopi','Budget','Nongkrong','Buka Malam'], array['Wi-Fi','Parkir'], 'Tempat nongkrong mahasiswa di Margonda.'),
  ('Kopi Oey Sabang', 'Jl. Haji Agus Salim, Menteng, Jakarta Pusat', -6.183771, 106.8245414, 'Kafe', 'LIVELY', 'MEDIUM',
     array['Ngopi','Masakan Nusantara','Sarapan'], array['AC'], 'Kedai kopi bernuansa Indonesia tempo dulu di Jalan Sabang.'),
  ('Cafe Batavia', 'Jl. Pintu Besar Utara No. 14, Kota Tua, Jakarta Barat', -6.1344159, 106.812774, 'Kafe', 'LIVELY', 'HIGH',
     array['Western','Date','Instagramable','Live Music'], array['AC'], 'Kafe di gedung kolonial menghadap Taman Fatahillah.'),

  -- ===== Kuliner legendaris Jakarta =====
  ('Gado-gado Boplo Cikini', 'Jl. Cikini Raya, Menteng, Jakarta Pusat', -6.1958463, 106.8403972, 'Restoran', 'LIVELY', 'MEDIUM',
     array['Masakan Nusantara','Vegetarian','Makan Siang'], array['AC'], 'Gado-gado legendaris Jakarta, cabang Cikini.'),
  ('Sate Padang Ajo Ramon', 'Jl. Cikajang, Kebayoran Baru, Jakarta Selatan', -6.241668, 106.8104485, 'Restoran', 'LIVELY', 'LOW',
     array['Sate','Pedas','Makan Malam'], array[]::text[], 'Sate padang terkenal di Jakarta Selatan.'),
  ('Soto Betawi H. Mamat', 'Jl. Mandala Raya, Grogol Petamburan, Jakarta Barat', -6.1760949, 106.7993532, 'Restoran', 'LIVELY', 'MEDIUM',
     array['Masakan Nusantara','Porsi Besar','Makan Siang'], array['Parkir'], 'Soto betawi legendaris di Tomang.'),
  ('Nasi Goreng Kambing Kebon Sirih', 'Jl. Kebon Sirih Barat I, Menteng, Jakarta Pusat', -6.1841851, 106.8262002, 'Street Food', 'LIVELY', 'LOW',
     array['Masakan Nusantara','Buka Malam','Porsi Besar'], array[]::text[], 'Nasi goreng kambing kaki lima yang legendaris.'),
  ('Martabak Pecenongan 65A', 'Jl. Tanjung Duren Raya, Grogol Petamburan, Jakarta Barat', -6.1792269, 106.7838146, 'Street Food', 'LIVELY', 'MEDIUM',
     array['Martabak','Buka Malam','Dessert'], array['Parkir'], 'Martabak manis dan telur, cabang Tanjung Duren.'),
  ('Bakso Lapangan Tembak Senayan', 'Jl. Gerbang Pemuda, Senayan, Jakarta Pusat', -6.2141134, 106.8019235, 'Restoran', 'LIVELY', 'LOW',
     array['Mie & Bakso','Budget','Makan Siang'], array['Parkir'], 'Bakso legendaris dari kawasan Senayan.'),
  ('Warung Tekko Rasuna Said', 'Jl. H.R. Rasuna Said, Setiabudi, Jakarta Selatan', -6.2216971, 106.8328855, 'Restoran', 'LIVELY', 'MEDIUM',
     array['Masakan Nusantara','Makan Siang','Porsi Besar'], array['AC'], 'Masakan rumahan Indonesia di Kuningan.'),
  ('Bebek Kaleyo Tomang', 'Jl. Tomang Raya, Palmerah, Jakarta Barat', -6.1762035, 106.8018232, 'Restoran', 'LIVELY', 'MEDIUM',
     array['Masakan Nusantara','Pedas','Makan Malam'], array['Parkir'], 'Bebek goreng dengan sambal khas.'),
  ('Bakmi Gang Kelinci', 'Jl. Kelinci Raya, Pasar Baru, Jakarta Pusat', -6.1626704, 106.8337321, 'Restoran', 'LIVELY', 'MEDIUM',
     array['Mie & Bakso','Makan Siang'], array['AC'], 'Bakmi legendaris dari Pasar Baru.'),
  ('Bakmi Alok', 'Jl. Pintu Air, Sawah Besar, Jakarta Pusat', -6.1625846, 106.8288288, 'Restoran', 'LIVELY', 'LOW',
     array['Mie & Bakso','Sarapan'], array[]::text[], 'Bakmi di kawasan Pintu Air, Pasar Baru.'),
  ('Sate Khas Senayan Kebon Sirih', 'Jl. Kebon Sirih, Gambir, Jakarta Pusat', -6.1831412, 106.8299216, 'Restoran', 'QUIET', 'MEDIUM',
     array['Sate','Masakan Nusantara','Ramah Anak'], array['AC','Parkir'], 'Restoran sate dan masakan Indonesia.'),
  ('Lara Djonggrang', 'Jl. Teuku Cik Ditiro No. 4, Menteng, Jakarta Pusat', -6.1942131, 106.8361732, 'Restoran', 'QUIET', 'HIGH',
     array['Masakan Nusantara','Date','Instagramable'], array['AC'], 'Restoran masakan Nusantara dengan interior bernuansa candi.'),
  ('Sate Taichan Goreng Tebet', 'Jl. Tebet Raya, Tebet, Jakarta Selatan', -6.2285003, 106.8556056, 'Street Food', 'LIVELY', 'LOW',
     array['Sate','Pedas','Buka Malam','Nongkrong'], array[]::text[], 'Sate taichan goreng di Tebet.'),
  ('Ayam Goreng Suharti', 'Jl. KH. Mas Mansyur, Tanah Abang, Jakarta Pusat', -6.1975659, 106.8147563, 'Restoran', 'QUIET', 'MEDIUM',
     array['Masakan Nusantara','Ramah Anak','Makan Siang'], array['AC','Parkir'], 'Ayam goreng kremes khas Yogyakarta.'),
  ('Holycow Steakhouse Senopati', 'Jl. Senopati, Kebayoran Baru, Jakarta Selatan', -6.2329487, 106.812977, 'Restoran', 'LIVELY', 'HIGH',
     array['Western','Date','Makan Malam'], array['AC'], 'Steakhouse lokal di Senopati.'),
  ('Toko Roti Tegal', 'Jl. Matraman Raya, Matraman, Jakarta Timur', -6.2040574, 106.8571987, 'Bakery & Dessert', 'QUIET', 'LOW',
     array['Roti & Kue','Dessert','Budget'], array[]::text[], 'Toko roti dan kue jadul di Matraman.'),

  -- ===== Depok & Bogor =====
  ('Mie Ayam Berkat Margonda', 'Jl. Margonda Raya, Pondok Cina, Depok', -6.3608589, 106.8335997, 'Warung Makan', 'LIVELY', 'LOW',
     array['Mie & Bakso','Budget','Porsi Besar'], array[]::text[], 'Mie ayam dekat kampus UI di Margonda.'),
  ('Waroeng Steak and Shake Depok', 'Jl. Komjen Pol. M. Jasin, Pasir Gunung Selatan, Depok', -6.3556361, 106.8490557, 'Restoran', 'LIVELY', 'LOW',
     array['Western','Budget','Nongkrong'], array['Parkir'], 'Steak terjangkau favorit mahasiswa.'),
  ('Soto Kuning Pak Yusup', 'Jl. Surya Kencana, Bogor Tengah, Kota Bogor', -6.6098736, 106.8040388, 'Warung Makan', 'LIVELY', 'LOW',
     array['Masakan Nusantara','Sarapan','Porsi Besar'], array[]::text[], 'Soto kuning khas Bogor di Surya Kencana.'),
  ('Macaroni Panggang Bogor', 'Jl. Bina Marga, Bogor Timur, Kota Bogor', -6.6039879, 106.8093355, 'Restoran', 'QUIET', 'MEDIUM',
     array['Western','Date','Dessert'], array['AC','Parkir'], 'Makaroni panggang legendaris di Bogor.')
) as v(name, address, lat, lon, category, vibe, price_level, card_tags, facilities, description)
where not exists (select 1 from public.places p where lower(p.name) = lower(v.name));

commit;
