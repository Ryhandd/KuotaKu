package com.ryhandd.kuotaku.core

/**
 * Preset kode cek kuota per operator.
 * [steps] = balasan menu yang dikirim berurutan (butuh Mode menu / Aksesibilitas).
 * [verified] = sudah dicoba di kartu asli.
 */
enum class Provider(
    val title: String,
    val mccMnc: Set<String>,
    val names: List<String>,
    val code: String,
    val steps: List<String>,
    val verified: Boolean,
    val note: String,
) {
    SMARTFREN(
        "Smartfren", setOf("51009", "51028"), listOf("smartfren", "smart"),
        "*995#", listOf("1"), true,
        "Halaman 1: paket & masa aktif. Halaman 2 (balas 1): sisa kuota 4G/5G."
    ),
    TRI(
        "Tri", setOf("51089"), listOf("tri", "three", "3"),
        "*123#", emptyList(), true,
        "Tri mengirim paket & masa aktif lewat SMS. Sisa kuota tidak dikirim, jadi dihitung dari pemakaian."
    ),
    TELKOMSEL(
        "Telkomsel", setOf("51010"), listOf("telkomsel", "tsel", "simpati", "kartu as", "loop"),
        "*888#", emptyList(), false, "Belum diuji. Sesuaikan kode bila perlu."
    ),
    BYU(
        "by.U", emptySet(), listOf("by.u", "byu"),
        "*123#", emptyList(), false, "Belum diuji. by.U biasanya hanya lewat aplikasi."
    ),
    INDOSAT(
        "Indosat IM3", setOf("51001", "51021"), listOf("indosat", "im3", "ooredoo", "mentari"),
        "*123#", emptyList(), false, "Belum diuji. Sesuaikan kode bila perlu."
    ),
    XL(
        "XL", setOf("51011"), listOf("xl"),
        "*808#", emptyList(), false, "Belum diuji. Sesuaikan kode bila perlu."
    ),
    AXIS(
        "AXIS", setOf("51008"), listOf("axis"),
        "*123#", emptyList(), false, "Belum diuji. Sesuaikan kode bila perlu."
    ),
    CUSTOM(
        "Lainnya (kode sendiri)", emptySet(), emptyList(),
        "", emptyList(), false, "Isi kode USSD sendiri. Parser otomatis membaca GB/MB dan tanggal."
    );

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name }

        fun detect(mccMnc: String?, carrier: String?): Provider {
            val c = carrier?.trim()?.lowercase().orEmpty()
            // by.U memakai jaringan Telkomsel, jadi cek nama dulu.
            if (BYU.names.any { c.contains(it) }) return BYU
            entries.firstOrNull { mccMnc != null && mccMnc in it.mccMnc }?.let { return it }
            entries.firstOrNull { p -> p.names.any { n -> if (n.length <= 2) c == n || c.startsWith("$n ") else c.contains(n) } }
                ?.let { return it }
            return CUSTOM
        }
    }
}
