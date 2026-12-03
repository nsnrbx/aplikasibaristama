package com.example.data.firebase

import com.example.data.model.Achievement
import com.example.data.model.AgendaEvent
import com.example.data.model.Announcement
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.GalleryPhoto
import com.example.data.model.InventoryItem
import com.example.data.model.InventoryTransaction
import com.example.data.model.LearningMaterial
import com.example.data.model.MemberAssessment
import com.example.data.model.QuizAttempt
import com.example.data.model.QuizQuestion
import com.example.data.model.ScoutMember
import com.example.data.model.StaffAccount

object BaristamaSeedData {

    private const val OFFICIAL_AUTHOR = "Pembina Gudep 22.119-22.120"

    // Clean start: zero fictitious people, fake scores, or dummy operational records.
    fun staffAccounts(): List<Pair<String, StaffAccount>> = emptyList()

    fun members(): List<Pair<String, ScoutMember>> = emptyList()

    fun sessions(): List<Pair<String, AttendanceSession>> = emptyList()

    fun attendanceRecords(): List<Pair<String, AttendanceRecord>> = emptyList()

    fun quizAttempts(): List<Pair<String, QuizAttempt>> = emptyList()

    fun agendaEvents(): List<Pair<String, AgendaEvent>> = emptyList()

    fun assessments(): List<Pair<String, MemberAssessment>> = emptyList()

    fun achievements(): List<Pair<String, Achievement>> = emptyList()

    fun inventoryItems(): List<Pair<String, InventoryItem>> = emptyList()

    fun inventoryTransactions(): List<Pair<String, InventoryTransaction>> = emptyList()

    fun galleryPhotos(): List<Pair<String, GalleryPhoto>> = emptyList()

    fun announcements(): List<Pair<String, Announcement>> = emptyList()

    // Legacy fictitious demo document IDs to auto-clean from any previously seeded workspace.
    val LEGACY_DEMO_IDS: Map<String, List<String>> = mapOf(
        "staffAccounts" to listOf("staff_admin", "staff_pembina_1", "staff_pembina_2", "staff_anggota"),
        "members" to (1..12).map { "mem_%02d".format(it) },
        "attendanceSessions" to (1..5).map { "ses_%02d".format(it) },
        "attendanceRecords" to (1..5).flatMap { s ->
            (1..12).map { m -> "ses_%02d_mem_%02d".format(s, m) }
        },
        "quizAttempts" to (1..4).map { "qa_%02d".format(it) },
        "agendaEvents" to (1..5).map { "ag_%02d".format(it) },
        "assessments" to (1..3).map { "as_%02d".format(it) },
        "achievements" to (1..4).map { "ach_%02d".format(it) },
        "inventoryItems" to (1..7).map { "inv_%02d".format(it) },
        "inventoryTransactions" to (1..3).map { "tx_%02d".format(it) },
        "galleryPhotos" to (1..4).map { "gal_%02d".format(it) },
        "announcements" to (1..2).map { "ann_%02d".format(it) }
    )

    // Official Scout curriculum library (Pusat Belajar Pramuka)
    fun learningMaterials(): List<Pair<String, LearningMaterial>> = listOf(
        "mat_01" to LearningMaterial(
            title = "Dasa Darma & Tri Satya Pramuka",
            category = "A. Pengetahuan Kepramukaan",
            description = "Memahami kode kehormatan Penggalang berupa Tri Satya dan sepuluh Dasa Darma.",
            objectives = "Anggota hafal dan mampu menerapkan nilai Tri Satya serta Dasa Darma di sekolah.",
            content = "Tri Satya adalah janji Pramuka Penggalang yang terdiri atas tiga kewajiban suci kepada Tuhan, Negara Kesatuan Republik Indonesia, dan sesama.\n\nDasa Darma Pramuka:\n1. Takwa kepada Tuhan Yang Maha Esa\n2. Cinta alam dan kasih sayang sesama manusia\n3. Patriot yang sopan dan kesatria\n4. Patuh dan suka bermusyawarah\n5. Rela menolong dan tabah\n6. Rajin, terampil, dan gembira\n7. Hemat, cermat, dan bersahaja\n8. Disiplin, berani, dan setia\n9. Bertanggung jawab dan dapat dipercaya\n10. Suci dalam pikiran, perkataan, dan perbuatan.",
            videoUrl = "https://www.youtube.com/results?search_query=dasa+darma+pramuka+penggalang",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_02" to LearningMaterial(
            title = "Sejarah Gerakan Pramuka & Baden-Powell",
            category = "A. Pengetahuan Kepramukaan",
            description = "Mengenal Bapak Pandu Dunia Lord Robert Baden-Powell dan lahirnya Gerakan Pramuka Indonesia.",
            objectives = "Menjelaskan hari Pramuka 14 Agustus 1961 dan riwayat kepanduan dunia.",
            content = "Lord Robert Stephenson Smyth Baden-Powell lahir 22 Februari 1857 di London. Pada 1907 ia mengadakan perkemahan pertama di Pulau Brownsea dan menulis buku Scouting for Boys (1908).\n\nDi Indonesia, Presiden Soekarno meresmikan Gerakan Pramuka pada 14 Agustus 1961 (Hari Pramuka) dengan Sri Sultan Hamengkubuwono IX sebagai Bapak Pramuka Indonesia.",
            videoUrl = "https://www.youtube.com/results?search_query=sejarah+gerakan+pramuka",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_03" to LearningMaterial(
            title = "Lambang Tunas Kelapa & Struktur Organisasi",
            category = "A. Pengetahuan Kepramukaan",
            description = "Makna filosofis Tunas Kelapa karya Soenardjo Atmodipurwo dan tingkatan Siaga-Penggalang.",
            objectives = "Menyebutkan 6 arti lambang Tunas Kelapa dan tingkatan Penggalang (Ramu, Rakit, Terap).",
            content = "Lambang Gerakan Pramuka berbentuk bayangan Tunas Kelapa melambangkan:\n• Buah nyiur tumbuh (cikal): Pramuka sebagai inti kelangsungan hidup bangsa.\n• Tahan lama: jasmani & rohani kuat.\n• Tumbuh di mana saja: mudah menyesuaikan diri.\n• Menjulang lurus: cita-cita tinggi.\n• Akar kuat: berpegang pada dasar kokoh.\n• Serbaguna: bermanfaat bagi tanah air.\n\nStruktur Basis: Gudep 22.119 (Putra - Regu Meong Congkok) & 22.120 (Putri - Regu Bougenville), Kwarran Rancaekek.",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_04" to LearningMaterial(
            title = "Semaphore: Teknik Mengirim & Menerima",
            category = "B. Keterampilan Kepramukaan",
            description = "Menguasai posisi jarum jam bendera semaphore huruf A sampai Z untuk komunikasi jarak jauh.",
            objectives = "Mengirim dan membaca minimal 5 kata semaphore dengan cepat dan tepat.",
            content = "Semaphore menggunakan sepasang bendera berukuran 45x45 cm berwarna merah-kuning.\n\nPosisi Lingkaran 1 (A–G):\n• A: Tangan kanan ke bawah-kiri (arah jam 7-8), kiri lurus bawah\n• B: Kanan mendatar kiri, kiri lurus bawah\n• C: Kanan miring atas-kiri, kiri lurus bawah\n• D: Kanan lurus atas, kiri lurus bawah\n\nTips: Lakukan gerakan tegas, siku lurus, dan beri jeda spasi dengan posisi silang di bawah.",
            videoUrl = "https://www.youtube.com/results?search_query=belajar+semaphore+pramuka",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_05" to LearningMaterial(
            title = "Sandi Morse, Sandi Kotak & Sandi Rumput",
            category = "B. Keterampilan Kepramukaan",
            description = "Dasar titik (.) dan garis (-) Morse serta konversinya ke Sandi Rumput dan Sandi Angka.",
            objectives = "Memecahkan pesan sandi Morse, Sandi Kotak I, dan Sandi Rumput.",
            content = "Kode Morse terdiri dari titik (.) pendek dan garis (-) panjang:\nA = .-\nB = -...\nC = -.-.\nD = -..\nE = .\nI = ..\nM = --\nO = ---\nS = ...\nT = -\n\nSandi Rumput: Titik (.) digambar rumput pendek, garis (-) digambar rumput tinggi, pemisah huruf berupa garis datar pendek.",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_06" to LearningMaterial(
            title = "Tali-Temali, Pioneering & Kompas Peta Pita",
            category = "B. Keterampilan Kepramukaan",
            description = "Simpul mati, simpul pangkal, ikatan palang, pioneering kaki tiga, serta membaca arah kompas 8 penjuru.",
            objectives = "Membuat rak piring mini/kaki tiga dan menentukan azimuth kompas.",
            content = "Simpul Wajib Penggalang:\n1. Simpul Mati: menyambung dua tali sama besar.\n2. Simpul Pangkal: memulai dan mengakhiri ikatan pada tongkat.\n3. Simpul Jangkar: membuat tandu darurat.\n4. Ikatan Palang: mengikat dua tongkat bersilangan tegak lurus.\n5. Kompas Bidik: Utara (0°/360°), Timur (90°), Selatan (180°), Barat (270°).",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_07" to LearningMaterial(
            title = "Peraturan Baris-Berbaris (PBB) Dasar",
            category = "B. Keterampilan Kepramukaan",
            description = "Aba-aba petunjuk, peringatan, pelaksanaan serta gerakan di tempat dan berjalan.",
            objectives = "Melakukan sikap sempurna, hadap kanan/kiri, balik kanan, dan langkah tegap kompak.",
            content = "Aba-aba PBB terbagi 3: Petunjuk (Untuk perhatian), Peringatan (Siap), dan Pelaksanaan (Gerak/Jalan/Mulai).\n\nSikap Sempurna: Tumit rapat, ujung kaki dibuka 45°, tangan mengepal lurus di jahitan celana/rok, pandangan lurus ke depan.",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_08" to LearningMaterial(
            title = "Pancasila, Wawasan Kebangsaan & ASEAN",
            category = "C. Pengetahuan Umum",
            description = "Mengamalkan sila Pancasila, mengenal lagu nasional Indonesia, dan 10 negara sahabat ASEAN.",
            objectives = "Menghafal lambang sila Pancasila dan ibu kota negara ASEAN.",
            content = "Lambang Sila Pancasila:\n1. Bintang Emas (Ketuhanan YME)\n2. Rantai Emas (Kemanusiaan)\n3. Pohon Beringin (Persatuan Indonesia)\n4. Kepala Banteng (Kerakyatan)\n5. Padi & Kapas (Keadilan Sosial)\n\nASEAN didirikan 8 Agustus 1967 di Bangkok oleh Indonesia, Malaysia, Filipina, Singapura, dan Thailand.",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_09" to LearningMaterial(
            title = "Pelestarian Lingkungan & Sosial Budaya",
            category = "C. Pengetahuan Umum",
            description = "Cinta alam sesuai Dasa Darma ke-2, pemilahan sampah 3R, dan budaya Jawa Barat.",
            objectives = "Menerapkan Reduce-Reuse-Recycle dan mengenal budaya Sunda Rancaekek.",
            content = "Gerakan 3R: Reduce (kurangi plastik sekali pakai), Reuse (gunakan ulang botol minum/tumbler saat latihan), Recycle (daur ulang kertas/kardus untuk hasta karya regu).",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_10" to LearningMaterial(
            title = "P3K Dasar & Keselamatan Luar Ruangan",
            category = "D. Kesehatan dan Keselamatan",
            description = "Pertolongan pertama pada luka ringan, mimisan, pingsan, dan mitigasi bencana gempa.",
            objectives = "Melakukan langkah aman P3K dan evakuasi gempa (Drop, Cover, Hold On).",
            content = "Langkah P3K Luka Ringan:\n1. Cuci tangan atau gunakan sarung tangan bersih.\n2. Bersihkan luka dengan air mengalir.\n3. Oleskan antiseptik dan tutup dengan kasa steril.\n\nKesiapsiagaan Gempa: Lindungi kepala di bawah meja kokoh, jauhi kaca, keluar tertib ke titik kumpul lapangan SDN Kencana Indah 02.",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_11" to LearningMaterial(
            title = "Pola Hidup Sehat & Kebersihan Perkemahan",
            category = "D. Kesehatan dan Keselamatan",
            description = "Gizi seimbang isi piringku, cuci tangan 6 langkah, dan sanitasi area perkemahan.",
            objectives = "Menjaga kebersihan tenda, alat makan, dan kebugaran sebelum berkegiatan.",
            content = "Selalu bawa botol minum pribadi, sarapan sebelum latihan atau perkemahan, dan jaga parit drainase di sekitar tenda tetap bersih.",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        ),
        "mat_12" to LearningMaterial(
            title = "Kepemimpinan Regu, Disiplin & Kemandirian",
            category = "E. Pendidikan Karakter",
            description = "Membangun jiwa pemimpin Pinru/Wapinru, kerja sama tim, tanggung jawab, dan kepedulian.",
            objectives = "Setiap anggota mampu memimpin doa/yel-yel dan bekerja sama menyelesaikan tugas regu.",
            content = "Sistem Beregu melatih anggota bertanggung jawab atas tugas masing-masing: Pinru memimpin koordinasi, Wapinru membantu kesiapan barisan, Logistik menjaga alat, dan semua anggota saling menolong dengan gembira.",
            completed = false,
            createdBy = OFFICIAL_AUTHOR
        )
    )

    // Official Scout Quiz Question Bank
    fun quizQuestions(): List<Pair<String, QuizQuestion>> = listOf(
        "q_01" to QuizQuestion(
            category = "Pengetahuan kepramukaan",
            questionType = "Pilihan Ganda",
            prompt = "Siapakah Bapak Pandu Dunia yang mendirikan gerakan kepanduan?",
            options = listOf("Lord Robert Baden-Powell", "Sri Sultan Hamengkubuwono IX", "Ki Hajar Dewantara", "Jenderal Soedirman"),
            correctAnswer = "Lord Robert Baden-Powell",
            explanation = "Lord Robert Baden-Powell mendirikan gerakan kepanduan pada 1907 lewat perkemahan Pulau Brownsea."
        ),
        "q_02" to QuizQuestion(
            category = "Pengetahuan kepramukaan",
            questionType = "Pilihan Ganda",
            prompt = "Tanggal berapakah diperingati sebagai Hari Pramuka Indonesia?",
            options = listOf("14 Agustus", "17 Agustus", "20 Mei", "28 Oktober"),
            correctAnswer = "14 Agustus",
            explanation = "Gerakan Pramuka diresmikan oleh Presiden Soekarno pada tanggal 14 Agustus 1961."
        ),
        "q_03" to QuizQuestion(
            category = "Pengetahuan kepramukaan",
            questionType = "Benar atau Salah",
            prompt = "Regu putri di Basis SDN Kencana Indah 02 bernama Regu Bougenville dengan nomor Gudep 22.120.",
            options = listOf("Benar", "Salah"),
            correctAnswer = "Benar",
            explanation = "Gudep 22.119 untuk putra (Meong Congkok) dan 22.120 untuk putri (Bougenville)."
        ),
        "q_04" to QuizQuestion(
            category = "Semaphore",
            questionType = "Tebak Gambar",
            prompt = "Perhatikan isyarat bendera Semaphore berikut: tangan kanan di posisi jam 7-8 (miring bawah kiri) dan tangan kiri lurus ke bawah. Huruf apakah itu?",
            options = listOf("A", "B", "C", "D"),
            correctAnswer = "A",
            explanation = "Huruf A dalam Semaphore ditandai satu bendera miring 45° ke kiri bawah dan satu lurus ke bawah.",
            symbolHint = "SEMAPHORE_A"
        ),
        "q_05" to QuizQuestion(
            category = "Semaphore",
            questionType = "Tebak Gambar",
            prompt = "Isyarat Semaphore dengan satu tangan lurus tepat ke atas (jam 12) dan tangan lainnya lurus ke bawah (jam 6) menunjukkan huruf?",
            options = listOf("C", "D", "K", "L"),
            correctAnswer = "D",
            explanation = "Huruf D memiliki posisi bendera kanan tegak lurus ke atas (jam 12) dan kiri lurus ke bawah.",
            symbolHint = "SEMAPHORE_D"
        ),
        "q_06" to QuizQuestion(
            category = "Morse",
            questionType = "Tebak Sandi",
            prompt = "Terjemahkan kode Morse berikut:  ...  ---  ...",
            options = listOf("SOS", "OK", "PBB", "SDN"),
            correctAnswer = "SOS",
            explanation = "S = ... (tiga titik) dan O = --- (tiga garis), sehingga ... --- ... dibaca SOS.",
            symbolHint = "MORSE:... --- ..."
        ),
        "q_07" to QuizQuestion(
            category = "Morse",
            questionType = "Tebak Sandi",
            prompt = "Dalam Sandi Angka (A=1, B=2, ..., Z=26), kata apakah yang dibentuk oleh kode: 16 - 18 - 1 - 13 - 21 - 11 - 1?",
            options = listOf("PRAMUKA", "PEMBINA", "PENGGALANG", "PANCASILA"),
            correctAnswer = "PRAMUKA",
            explanation = "16=P, 18=R, 1=A, 13=M, 21=U, 11=K, 1=A -> PRAMUKA.",
            symbolHint = "SANDI:16-18-1-13-21-11-1"
        ),
        "q_08" to QuizQuestion(
            category = "Tali-temali",
            questionType = "Pilihan Ganda",
            prompt = "Simpul apakah yang digunakan untuk memulai dan mengakhiri ikatan pada sebatang tongkat?",
            options = listOf("Simpul Pangkal", "Simpul Mati", "Simpul Kembar", "Simpul Nelayan"),
            correctAnswer = "Simpul Pangkal",
            explanation = "Simpul pangkal berfungsi mengikat tali pada tiang atau tongkat sebagai awal/akhir ikatan pioneering."
        ),
        "q_09" to QuizQuestion(
            category = "PBB",
            questionType = "Pilihan Ganda",
            prompt = "Aba-aba 'Siap!' atau 'Jalan di tempat!' termasuk jenis aba-aba?",
            options = listOf("Aba-aba Peringatan", "Aba-aba Pelaksanaan", "Aba-aba Petunjuk", "Aba-aba Bebas"),
            correctAnswer = "Aba-aba Peringatan",
            explanation = "Aba-aba peringatan memberi tahu gerakan apa yang akan dilakukan sebelum kata pelaksanaan seperti 'Gerak!'."
        ),
        "q_10" to QuizQuestion(
            category = "Kesehatan",
            questionType = "Pilihan Ganda",
            prompt = "Tindakan pertama yang paling tepat saat teman mengalami luka gores ringan di lapangan adalah?",
            options = listOf("Mencuci luka dengan air bersih mengalir lalu memberi antiseptik", "Menutup luka dengan tanah", "Mengolesi pasta gigi", "Membiarkannya tanpa dibersihkan"),
            correctAnswer = "Mencuci luka dengan air bersih mengalir lalu memberi antiseptik",
            explanation = "Membersihkan luka dengan air mengalir mencegah infeksi sebelum diberi antiseptik dan kasa steril."
        ),
        "q_11" to QuizQuestion(
            category = "Wawasan kebangsaan",
            questionType = "Isian Singkat",
            prompt = "Tuliskan nama lambang sila ke-4 Pancasila (dua kata)!",
            options = emptyList(),
            correctAnswer = "Kepala Banteng",
            explanation = "Sila ke-4 Kerakyatan yang Dipimpin oleh Hikmat Kebijaksanaan dalam Permusyawaratan/Perwakilan dilambangkan Kepala Banteng."
        ),
        "q_12" to QuizQuestion(
            category = "Pengetahuan umum",
            questionType = "Benar atau Salah",
            prompt = "Arah Timur pada kompas bidik memiliki nilai azimuth 90 derajat.",
            options = listOf("Benar", "Salah"),
            correctAnswer = "Benar",
            explanation = "Utara = 0°/360°, Timur = 90°, Selatan = 180°, Barat = 270°."
        )
    )
}
