package com.santra.domain

import java.text.Collator
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object TurkishText {
    val locale: Locale = Locale.forLanguageTag("tr-TR")
    val collator: Comparator<String> = Collator.getInstance(locale).let { c -> Comparator { a, b -> synchronized(c) { c.compare(a, b) } } }

    /** Arama için: büyük/küçük harf ve Türkçe karakter farkını yok sayar. */
    fun fold(s: String): String = Normalizer.normalize(s.replace('ı', 'i').replace('İ', 'i'), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)

    private val time = DateTimeFormatter.ofPattern("HH:mm", locale)
    private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", locale)
    private val dayName = DateTimeFormatter.ofPattern("EEE", locale)
    private val full = DateTimeFormatter.ofPattern("d MMMM yyyy", locale)

    fun time(ts: Long, zone: ZoneId): String = Instant.ofEpochSecond(ts).atZone(zone).format(time)
    fun date(ts: Long, zone: ZoneId): LocalDate = Instant.ofEpochSecond(ts).atZone(zone).toLocalDate()
    fun shortDay(d: LocalDate): String = d.format(dayName)
    fun dayMonth(d: LocalDate): String = d.format(dayMonth)
    fun fullDate(d: LocalDate): String = d.format(full)

    fun relativeDay(d: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(today, d)) {
        0L -> "Bugün"
        1L -> "Yarın"
        -1L -> "Dün"
        else -> if (d.year == today.year) dayMonth(d) else fullDate(d)
    }
}

/** Skor kutusunun yanındaki kısa durum ve detaydaki uzun durum metinleri. */
object MatchText {
    fun short(m: Match, zone: ZoneId): String = when (m.status) {
        MatchStatus.SCHEDULED -> if (m.code == "TBD") "Belirsiz" else TurkishText.time(m.startTs, zone)
        MatchStatus.LIVE, MatchStatus.BREAK -> live(m)
        MatchStatus.FINISHED -> when (m.code) {
            "AET", "AOT" -> "Uzt."
            "PEN", "AP" -> "Pen."
            else -> "MS"
        }
        MatchStatus.POSTPONED -> "Ert."
        MatchStatus.CANCELLED -> "İptal"
        MatchStatus.SUSPENDED -> "Durdu"
        MatchStatus.ABANDONED -> "Yarıda"
        MatchStatus.AWARDED -> "Hük."
    }

    private fun live(m: Match): String {
        if (m.code == "HT") return "DA"
        if (m.code == "P") return "Pen."
        m.minute?.let { return if (m.extra != null && m.extra > 0) "$it+${m.extra}'" else "$it'" }
        val period = period(m.code)
        val clock = m.clock?.takeIf { it.isNotBlank() } ?: return period.ifEmpty { "Canlı" }
        return if (m.sportType == Sport.TENNIS) clock else "$period $clock".trim()
    }

    private fun period(code: String): String = when {
        code == "1H" -> "1Y"
        code == "2H" -> "2Y"
        code == "ET" || code == "OT" -> "Uzt."
        code == "BT" || code == "QT" -> "Ara"
        code == "PT" -> "Pen."
        code.matches(Regex("Q\\d")) -> "${code.last()}.Ç"
        code.matches(Regex("S\\d")) -> "${code.last()}.Set"
        code.matches(Regex("P\\d")) -> "${code.last()}.P"
        code.startsWith("IN") -> "${code.drop(2)}.B"
        else -> ""
    }

    fun long(m: Match, zone: ZoneId, today: LocalDate): String = when (m.status) {
        MatchStatus.SCHEDULED -> {
            val day = TurkishText.relativeDay(TurkishText.date(m.startTs, zone), today)
            if (m.code == "TBD") "$day · Saat belli değil" else "$day ${TurkishText.time(m.startTs, zone)}"
        }
        MatchStatus.LIVE -> when (m.code) {
            "1H" -> "1. yarı · ${live(m)}"
            "2H" -> "2. yarı · ${live(m)}"
            "ET" -> "Uzatma · ${live(m)}"
            "P" -> "Penaltı atışları"
            else -> when {
                m.sportType == Sport.TENNIS && m.clock != null -> "${m.code.removePrefix("S")}. set · ${m.clock}"
                else -> longPeriod(m.code) + (m.clock?.let { " · $it" } ?: "")
            }
        }
        MatchStatus.BREAK -> if (m.code == "HT") "Devre arası" else "Ara"
        MatchStatus.FINISHED -> when (m.code) {
            "AET", "AOT" -> "Uzatmalarda bitti"
            "PEN", "AP" -> "Penaltılarla bitti"
            else -> "Maç bitti"
        }
        MatchStatus.POSTPONED -> "Ertelendi"
        MatchStatus.CANCELLED -> "İptal edildi"
        MatchStatus.SUSPENDED -> "Maç durdu"
        MatchStatus.ABANDONED -> "Yarıda kaldı"
        MatchStatus.AWARDED -> "Hükmen sonuçlandı"
    }

    private fun longPeriod(code: String) = when {
        code.matches(Regex("Q\\d")) -> "${code.last()}. çeyrek"
        code.matches(Regex("S\\d")) -> "${code.last()}. set"
        code.matches(Regex("P\\d")) -> "${code.last()}. periyot"
        code.startsWith("IN") -> "${code.drop(2)}. bölüm"
        code == "OT" -> "Uzatma"
        code == "PT" -> "Penaltı atışları"
        else -> "Canlı"
    }

    fun periodTitle(key: String): String = when (key) {
        "H1" -> "1. yarı"
        "H2" -> "2. yarı"
        "ET", "OT" -> "Uzatma"
        "ET2" -> "2. uzatma"
        "PEN" -> "Penaltılar"
        "EX" -> "Ek"
        else -> key.drop(1)
    }

    fun eventMinute(e: MatchEvent): String = when {
        e.minute == null -> e.period.orEmpty()
        e.extra != null && e.extra > 0 -> "${e.minute}+${e.extra}'"
        else -> "${e.minute}'"
    }

    fun round(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        Regex("^Regular Season - (\\d+)$").find(raw)?.let { return "${it.groupValues[1]}. hafta" }
        Regex("^(?:Group|League) Stage - (\\d+)$").find(raw)?.let { return "Grup · ${it.groupValues[1]}. maç" }
        Regex("^Round of (\\d+)$").find(raw)?.let { return "Son ${it.groupValues[1]}" }
        Regex("^Week (\\d+)$").find(raw)?.let { return "${it.groupValues[1]}. hafta" }
        raw.toIntOrNull()?.let { return "$it. hafta" }
        return when (raw) {
            "Quarter-finals" -> "Çeyrek final"
            "Semi-finals" -> "Yarı final"
            "Final" -> "Final"
            "3rd Place Final" -> "Üçüncülük maçı"
            else -> raw
        }
    }

    fun statTitle(key: String): String = STATS[key] ?: key

    private val STATS = mapOf(
        "possession" to "Topla oynama", "shots" to "Toplam şut", "shots_on" to "İsabetli şut",
        "shots_off" to "İsabetsiz şut", "shots_blocked" to "Engellenen şut", "corners" to "Korner",
        "fouls" to "Faul", "offsides" to "Ofsayt", "yellow" to "Sarı kart", "red" to "Kırmızı kart",
        "saves" to "Kurtarış", "passes" to "Toplam pas", "pass_accuracy" to "Pas isabeti", "xg" to "Gol beklentisi (xG)",
        "field_goals" to "Saha içi isabet", "three_points" to "Üçlük", "free_throws" to "Serbest atış",
        "rebounds" to "Ribaund", "assists" to "Asist", "steals" to "Top çalma", "blocks" to "Blok",
        "turnovers" to "Top kaybı", "personal_fouls" to "Faul", "first_downs" to "First down",
        "total_yards" to "Toplam yarda", "plays" to "Oyun sayısı", "passing_yards" to "Pas yardası",
        "rushing_yards" to "Koşu yardası", "possession_time" to "Topa sahip olma süresi", "penalties" to "Ceza",
        "aces" to "Ace", "double_faults" to "Çift hata", "first_serve" to "İlk servis yüzdesi",
        "first_serve_won" to "İlk serviste kazanılan", "second_serve_won" to "İkinci serviste kazanılan",
        "break_points" to "Servis kırma", "points_won" to "Kazanılan puan",
    )

    /** "58%", "20/41", "31:12" ve "14" biçimlerini çubuk uzunluğu için sayıya çevirir. */
    fun statValue(s: String): Double = when {
        "/" in s -> s.substringBefore('/').trim().toDoubleOrNull()
        ":" in s -> s.split(":").let { p -> (p[0].toDoubleOrNull() ?: 0.0) * 60 + (p.getOrNull(1)?.toDoubleOrNull() ?: 0.0) }
        else -> s.trim().removeSuffix("%").toDoubleOrNull()
    } ?: 0.0

    fun position(raw: String?): String = when (raw?.trim()?.lowercase(Locale.ROOT)) {
        "g", "goalkeeper" -> "Kaleci"
        "d", "defender" -> "Defans"
        "m", "midfielder" -> "Orta saha"
        "f", "attacker", "forward" -> "Forvet"
        else -> raw.orEmpty()
    }

    fun varText(raw: String?): String {
        val s = raw.orEmpty().lowercase(Locale.ROOT)
        return when {
            "goal cancelled" in s || "goal disallowed" in s -> if ("offside" in s) "Gol iptal (ofsayt)" else "Gol iptal"
            "penalty confirmed" in s || "penalty awarded" in s -> "Penaltı verildi"
            "penalty cancelled" in s -> "Penaltı iptal"
            "goal confirmed" in s -> "Gol geçerli"
            "card upgrade" in s -> "Kart kırmızıya çevrildi"
            "red card cancelled" in s -> "Kırmızı kart iptal"
            s.isBlank() -> "VAR incelemesi"
            else -> raw.orEmpty()
        }
    }
}
