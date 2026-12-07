# Where2Go 📍
### Find Your Vibe. Find Your Space.

Aplikasi Android untuk menemukan **tempat makan & minum** di Jabodetabek berdasarkan **vibe** (tenang, ramai, cocok nugas), fasilitas, dan budget. Datanya berasal dari **check-in komunitas**, jadi pengguna tahu suasana tempat sebelum berangkat.

- Kotlin + Jetpack Compose (Material 3, tema custom, dark mode)
- Arsitektur **MVVM** berlapis: UI → ViewModel → Repository → sumber data lokal (Room) & online (Supabase)
- **Offline-first**: fitur utama tetap jalan tanpa internet, lalu sinkron otomatis dengan WorkManager

---

## 1. Fitur

| Area | Fitur |
|---|---|
| Akun | Onboarding, Sign Up / Sign In, Lupa & Atur Password (deep link email), Setup Profil, Edit Profil, sesi tersimpan (DataStore) |
| Explore | Daftar tempat, cari, filter vibe, **range budget per orang**, Surprise Me (sesuai lokasi + preferensi), favorit |
| Map | Peta OpenStreetMap (ikut dark mode), lokasi pengguna dengan lencana maskot, cari tempat/tag, **petunjuk arah** langsung di aplikasi |
| Check-in | Vibe, tag, harga, nilai, komentar, **foto dari kamera/galeri**, poin berjenjang 10/15/20/25, tempat terdekat otomatis |
| Profil | Level & XP, badge, riwayat check-in (edit/hapus, status sinkron), favorit, Help |
| Ranking | Top Kontributor & Top Tempat mingguan |
| Pemilik usaha | Daftarkan tempat, Dashboard, nonaktifkan/hapus tempat, **Partner Pro** (statistik kunjungan & tag komunitas) |
| Admin | Tinjau pendaftaran, kelola/edit/nonaktifkan/hapus tempat, Kotak Masukan |
| Feedback | Kirim masukan + screenshot + info perangkat, lapor info tempat salah, ajakan menilai aplikasi, balasan developer |

## 2. Arsitektur (MVVM berlapis)

```
UI (Compose)                      ui/screen/*.kt, ui/components/*.kt
   │  membaca state, memanggil aksi ViewModel
   ▼
ViewModel                         viewmodel/*.kt
   │  Explore, CheckIn, Profile, Auth, Account, Business, Admin, Feedback, Ranking, PlaceDetail
   ▼
Repository                        data/repository/*.kt
   │  Offline-first : PlaceRepository, CheckInRepository, FavoriteRepository, ProfileRepository
   │  Butuh server  : AccountRepository, BusinessRepository, AdminRepository,
   │                  FeedbackRepository, RankingRepository, ReviewRepository
   ├──► Local data source  : Room            data/local/LocalDatabase.kt
   │                          (places, favorites, check_ins, profile)
   └──► Remote data source : Supabase        data/remote/*.kt  (Ktor + kotlinx.serialization + DTO)
                              data/Where2GoBackend.kt (Auth, RPC, Storage)

Sinkronisasi                      data/sync/Sync.kt
   SyncWorker (WorkManager) · SyncScheduler · ConnectivityObserver · SyncStatusRepository · SyncNotifier
Sesi login                        data/session/SessionStore.kt (Jetpack DataStore, migrasi dari SharedPreferences)
```

**Alur data searah:** aksi pengguna → ViewModel → Repository → Room/Supabase; data kembali sebagai `Flow` dari Room → `StateFlow`/state di ViewModel → UI.

**Alasan desain**
- **Room = single source of truth** untuk data utama (tempat, check-in, favorit, profil). UI tidak perlu tahu sedang online atau offline.
- **DTO terpisah dari Entity dan model UI** (`Dtos.kt` → `Mappers.kt` → `Models.kt`), jadi perubahan kolom server tidak merusak UI; `ignoreUnknownKeys` membuat kolom baru di server aman.
- **Data global yang dihitung server tidak di-cache** (ranking mingguan, statistik pemilik, menu admin). Data lama justru menyesatkan, jadi layarnya menampilkan "butuh internet" saat offline.
- **Aturan penting dijalankan di database** (poin, hak admin, langganan) lewat trigger, RPC, dan Row Level Security, supaya tidak bisa diakali dari HP.

## 3. Offline-first & sinkron otomatis

| Data utama | Create | Read | Update | Delete | Saat offline |
|---|---|---|---|---|---|
| Check-in (ulasan) | ✅ | ✅ | ✅ vibe, nilai, komentar | ✅ | Semua bisa |
| Favorit | ✅ | ✅ | – | ✅ | Semua bisa |
| Tempat | pemilik/admin | ✅ | admin | pemilik/admin | Baca dari cache |
| Profil | – | ✅ | online | – | Baca dari cache |

**Cara kerja**
1. Perubahan disimpan dulu ke Room dengan status `PENDING_CREATE` / `PENDING_UPDATE` / `PENDING_DELETE` (antrean). UI langsung berubah.
2. Repository memanggil `SyncScheduler.requestSync()`: WorkManager `OneTimeWorkRequest` dengan constraint `NetworkType.CONNECTED`. Selama offline pekerjaan ditahan; **begitu internet kembali, WorkManager menjalankannya otomatis** tanpa tombol.
3. `SyncWorker` mengirim antrean (push) lalu mengambil data terbaru (pull) ke Room. Ada juga sinkron berkala ±1 jam dan sinkron saat aplikasi dibuka.
4. Check-in yang dibuat offline memunculkan **notifikasi** saat sudah terkirim, lengkap dengan poin yang didapat.

**Strategi konflik & duplikasi**
- Check-in baru punya `client_request_id` (UUID dibuat di HP). Server punya *unique index* `(user_id, client_request_id)` dan insert memakai `on_conflict` + `ignore-duplicates`, jadi **sinkron yang diulang tidak membuat data ganda**.
- Update/Delete data milik sendiri memakai **last-write-wins**. Kalau baris sudah dihapus di server, perubahan lokal dibuang.
- Favorit: tambah & hapus idempoten.
- Saat pull, baris lokal yang masih `PENDING_*` **tidak ditimpa** data server.
- Error jaringan, server 5xx, atau sesi habis → `Result.retry()` dengan *exponential backoff*. Ditolak server (4xx lain) → status `FAILED`, ditampilkan di Profil dengan tombol "Coba kirim lagi".
- Token login kedaluwarsa saat offline tidak membuat pengguna ter-logout; sesi baru dianggap habis kalau server benar-benar menolaknya.

**Indikator status sinkron** di Explore & Profil: *Tersinkron*, *Menyinkronkan…*, *N menunggu sinkron*, *Offline · N menunggu*, *N gagal sinkron*. Setiap item riwayat check-in juga menampilkan statusnya.

## 4. Fitur native perangkat

| Fitur | Dipakai untuk | Izin & penanganan |
|---|---|---|
| **GPS / lokasi** | Jarak ke tempat, Check-in ke tempat terdekat, peta, petunjuk arah | Runtime permission; ditolak → pilih lokasi manual; lokasi dari jaringan + GPS dengan batas waktu |
| **Kamera** | Foto ulasan saat check-in (`TakePicture` + `FileProvider`) | Memakai aplikasi kamera, tidak perlu izin CAMERA |
| **Notifikasi** | Kabar check-in offline sudah tersinkron (+poin) | `POST_NOTIFICATIONS` (Android 13+), diminta sekali |
| **WorkManager** | Sinkron latar belakang saat koneksi kembali | – |

**Dampak ke performa/baterai:** lokasi diminta sekali per halaman, bukan terus-menerus (kecuali saat navigasi aktif); sinkron hanya berjalan saat ada jaringan dan dijadwalkan WorkManager (digabung, dengan backoff); foto disalin ke penyimpanan aplikasi maks. 5 MB agar tetap bisa dikirim walau izin galeri sudah habis.

## 5. Database online (Supabase)

Tabel: `profiles`, `user_preferences`, `places`, `place_submissions`, `check_ins`, `favorite_places`, `partner_subscriptions`, `app_feedback`. Semua memakai **Row Level Security**.

**Jalankan file di folder `supabase/` lewat SQL Editor, urut:**
1. `where2go_full_setup.sql`
2. `check_ins_setup.sql`
3. `map_places_setup.sql`
4. `community_profile_features_migration.sql`
5. `business_location_tags_migration.sql`
6. `owner_insights_migration.sql`
7. `ranking_board_migration.sql`
8. `admin_edit_places_migration.sql`
9. `places_status_subscription_migration.sql`
10. `reviews_budget_feedback_migration.sql`
11. `offline_sync_migration.sql`
12. `seed_jabodetabek_places.sql` (data awal tempat makan)

Supabase Auth: tambahkan `where2go://reset-password` di **Authentication → URL Configuration → Redirect URLs**.

**Konfigurasi kunci** di `local.properties` (tidak masuk kode):

```properties
supabase.url=https://<project>.supabase.co
supabase.publishableKey=<publishable key>
```

Hanya publishable key yang dipakai (memang untuk aplikasi klien dan dibatasi RLS). Jangan pernah memasukkan `service_role` key.

## 6. Materi kuliah yang dipakai

Compose Layout · UI Theming (Material 3 custom + dark mode) · State Management · Navigation · MVVM · Room & SQLite · Ktor/Serialization/Coil · GPS & Camera · database online (Supabase) · Auth & Data Persistence (DataStore) · WorkManager & Notifications.

## 7. Checklist video demo (maks. 5 menit), dipetakan ke rubrik

1. **Fitur lengkap**: onboarding → sign up → setup profil → Explore (filter, budget, Surprise Me) → detail → check-in berfoto → profil & badge → ranking → dashboard usaha.
2. **Fitur native**: izin lokasi (tolak → lokasi manual), jarak & tempat terdekat, petunjuk arah, foto dari kamera, notifikasi sinkron.
3. **CRUD online**: tunjukkan tabel di Supabase Table Editor berubah saat check-in dibuat, diedit, dan dihapus.
4. **Offline-first**: mode pesawat → indikator "Offline" → buat, edit, hapus check-in & ubah favorit → status "menunggu" → mode pesawat dimatikan → indikator jadi "Tersinkron" tanpa menekan tombol, notifikasi muncul, data muncul di Supabase. Ulangi untuk menunjukkan tidak ada data ganda.
5. **Arsitektur**: tunjukkan folder `ui` / `viewmodel` / `data/repository` / `data/local` / `data/remote` / `data/sync`.
6. **UI/UX**: dark mode, state loading / kosong / error.

## 8. Checklist pengumpulan

- Zip `[NamaKelompok]_Where2Go.zip` berisi project (tanpa folder `build/` dan `app/build/`), APK, video demo, video showcase, dokumen HKI.
- APK: **Build → Build App Bundle(s) / APK(s) → Build APK(s)**, hasil di `app/build/outputs/apk/debug/app-debug.apk` (salin dulu sebelum menghapus folder build).
