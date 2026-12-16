package com.ryhandd.kuotaku

import com.ryhandd.kuotaku.core.Bytes
import com.ryhandd.kuotaku.core.Kind
import com.ryhandd.kuotaku.core.QuotaParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Semua teks di sini disalin dari balasan asli operator (Desember 2026). */
class QuotaParserTest {

    private val now = cal(2026, 12, 17, 2, 0, 0)

    private val smartfrenPage1 = "Kuota Nonstop 15GB 28 Hari Expired Date 19/12/2026 23:59:59, " +
        "Nelpon ke SMARTFREN,XL,AXIS : Sepuasnya , Kuota Akumulatif 4Gö5G :\n1.Next\n0.Buy Package"
    private val smartfrenPage2 = "0.00,  Nelpon ke Semua Operator  Expired Date 19/12/2026, Info Hubungi:888\n" +
        "2.Back\n0.Buy Package"
    private val triSms = "AON 3.5GB + Kuota Lokal aktif s.d 02/09/2027. Cek sisa kuota di bima+ klik " +
        "http://bima-3.co/acc atau *888*8#"
    private val triUssdPromo = "PROMO hari ini !\n1. 5GB 6jam 5rb\n2. 12GB 1hr 10rb\n3. 15GB 28hr 30rb\n9. Menu Utama"

    @Test fun smartfren_twoPages() {
        val r = QuotaParser.parse(listOf(smartfrenPage1, smartfrenPage2), now)
        assertEquals("Kuota Nonstop 15GB 28 Hari", r.packageName)
        assertEquals(15 * Bytes.GB, r.packageTotal)
        assertEquals(cal(2026, 12, 19, 23, 59, 59), r.expiry)

        val main = r.items.single { it.kind == Kind.MAIN }
        assertEquals("Kuota Akumulatif 4G/5G", main.label)
        assertEquals(0L, main.remaining)
        assertEquals(15 * Bytes.GB, main.total)
        assertEquals(0f, main.fraction)

        val voice = r.items.single { it.kind == Kind.VOICE }
        assertEquals("Nelpon ke SMARTFREN,XL,AXIS", voice.label)
        assertTrue(voice.unlimited)
        assertEquals("Sepuasnya", voice.valueText)

        assertTrue(r.items.any { it.kind == Kind.APP && it.unlimited })
        // "Info Hubungi:888" bukan kuota
        assertTrue(r.items.none { it.label.contains("Hubungi") })
    }

    @Test fun smartfren_firstPageOnly_keepsExpiryButNoMainValue() {
        val r = QuotaParser.parse(listOf(smartfrenPage1), now)
        assertEquals(cal(2026, 12, 19, 23, 59, 59), r.expiry)
        assertNull(r.items.firstOrNull { it.kind == Kind.MAIN && it.hasRemaining })
    }

    @Test fun tri_sms() {
        val r = QuotaParser.parse(listOf(triSms), now)
        assertEquals("AON 3.5GB + Kuota Lokal", r.packageName)
        assertEquals((3.5 * Bytes.GB).toLong(), r.packageTotal)
        assertEquals(cal(2027, 9, 2, 23, 59, 59), r.expiry)
        val pkg = r.items.single()
        assertEquals(Kind.MAIN, pkg.kind)
        assertEquals(-1L, pkg.remaining)
        assertEquals((3.5 * Bytes.GB).toLong(), pkg.total)
    }

    @Test fun tri_promoMenu_isIgnored() {
        assertTrue(QuotaParser.parse(listOf(triUssdPromo), now).isEmpty)
    }

    @Test fun tri_promoPlusSms() {
        val r = QuotaParser.parse(listOf(triUssdPromo, triSms), now)
        assertEquals("AON 3.5GB + Kuota Lokal", r.packageName)
        assertEquals(1, r.items.size)
    }

    @Test fun generic_multipleQuotas() {
        val t = "Sisa kuota: Kuota Utama 2,5GB/10GB, Kuota Harian 750MB, WhatsApp Unlimited, " +
            "Nelpon 100 menit. Berlaku s.d 28 Des 2026 pk 23:59"
        val r = QuotaParser.parse(listOf(t), now)
        val main = r.items.first { it.kind == Kind.MAIN }
        assertEquals((2.5 * Bytes.GB).toLong(), main.remaining)
        assertEquals(10 * Bytes.GB, main.total)
        assertEquals(750 * Bytes.MB, r.items.first { it.kind == Kind.DAILY }.remaining)
        assertTrue(r.items.first { it.kind == Kind.APP }.unlimited)
        assertEquals("100 menit", r.items.first { it.kind == Kind.VOICE }.valueText)
        assertEquals(cal(2026, 12, 28, 23, 59, 0), r.expiry)
    }

    @Test fun findDate_variants() {
        assertNotNull(QuotaParser.findDate("aktif s.d 02-09-27", now))
        assertEquals(cal(2027, 9, 2, 23, 59, 59), QuotaParser.findDate("aktif s.d 02-09-27", now)!!.first)
        assertNull(QuotaParser.findDate("Kuota 3.5GB", now))
    }

    @Test fun bytes_format() {
        assertEquals("3,5 GB", Bytes.format((3.5 * Bytes.GB).toLong()))
        assertEquals("750 MB", Bytes.format(750 * Bytes.MB))
        assertEquals("0 GB", Bytes.format(0))
    }

    private fun cal(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int): Long =
        Calendar.getInstance().apply { clear(); set(y, mo - 1, d, h, mi, s) }.timeInMillis
}
