package com.santra.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TextAndAlertsTest {
    private val zone = ZoneId.of("Europe/Istanbul")
    private val base = Match("football", "1", 1798390800, league = League("football", "1", "L"), home = Team("10", "Kuzey"), away = Team("20", "Liman"))
    private fun live(h: Int, a: Int, min: Int = 30, code: String = "1H") = base.copy(status = MatchStatus.LIVE, code = code, minute = min, homeScore = h, awayScore = a)

    @Test fun `kisa durum metinleri`() {
        fun s(m: Match) = MatchText.short(m, zone)
        assertEquals("20:00", s(base))
        assertEquals("45+2'", s(live(0, 0, 45).copy(extra = 2)))
        assertEquals("DA", s(live(0, 0).copy(status = MatchStatus.BREAK, code = "HT")))
        assertEquals("MS", s(base.copy(status = MatchStatus.FINISHED, code = "FT")))
        assertEquals("Pen.", s(base.copy(status = MatchStatus.FINISHED, code = "PEN")))
        assertEquals("Ert.", s(base.copy(status = MatchStatus.POSTPONED)))
        assertEquals("İptal", s(base.copy(status = MatchStatus.CANCELLED)))
        assertEquals("3.Ç 7", s(base.copy(sport = "basketball", status = MatchStatus.LIVE, code = "Q3", clock = "7")))
        assertEquals("40-30", s(base.copy(sport = "tennis", status = MatchStatus.LIVE, code = "S2", clock = "40-30")))
        assertEquals("2.Set", s(base.copy(sport = "volleyball", status = MatchStatus.LIVE, code = "S2")))
        assertEquals("3.B", s(base.copy(sport = "baseball", status = MatchStatus.LIVE, code = "IN3")))
    }

    @Test fun `tarih ve hafta metinleri`() {
        val today = LocalDate.of(2026, 12, 28)
        assertEquals("Bugün", TurkishText.relativeDay(today, today))
        assertEquals("Dün", TurkishText.relativeDay(today.minusDays(1), today))
        assertEquals("2 Ocak 2027", TurkishText.relativeDay(LocalDate.of(2027, 1, 2), today))
        assertEquals("17. hafta", MatchText.round("Regular Season - 17"))
        assertEquals("Son 16", MatchText.round("Round of 16"))
        assertEquals("Çeyrek final", MatchText.round("Quarter-finals"))
        assertNull(MatchText.round(null))
        assertEquals("istanbul", TurkishText.fold("İSTANBUL"))
    }

    @Test fun `istatistik degerleri sayiya cevrilir`() {
        assertEquals(58.0, MatchText.statValue("58%"), 0.0)
        assertEquals(20.0, MatchText.statValue("20/41"), 0.0)
        assertEquals(1872.0, MatchText.statValue("31:12"), 0.0)
        assertEquals(0.0, MatchText.statValue("-"), 0.0)
    }

    @Test fun `yerel bildirim yalniz secilen tur ve takima gider`() {
        val team = AlertTarget("football", "10", AlertTarget.Kind.TEAM, setOf(AlertType.GOAL, AlertType.RESULT))
        fun run(a: Match, b: Match, vararg t: AlertTarget) = LocalAlerts.diff(listOf(a), listOf(b), t.toList()).map { it.type }
        assertEquals(listOf(AlertType.GOAL), run(live(0, 0), live(1, 0), team))
        assertEquals(emptyList<AlertType>(), run(live(0, 0), live(0, 0).copy(homeReds = 1), team))
        assertEquals(emptyList<AlertType>(), run(live(0, 0), live(1, 0), team.copy(id = "99")))
        assertEquals(listOf(AlertType.RESULT), run(live(1, 0, 90, "2H"), live(1, 0).copy(status = MatchStatus.FINISHED, code = "FT", winner = "home"), team))
        assertEquals(emptyList<AlertType>(), LocalAlerts.diff(emptyList(), listOf(live(1, 0)), listOf(team)).map { it.type })
        assertEquals("GOL! Kuzey 1-0 Liman", LocalAlerts.diff(listOf(live(0, 0)), listOf(live(1, 0)), listOf(team))[0].title)
    }

    @Test fun `konu adlari sunucu bicimiyle ayni`() {
        val topics = AlertTopics.topics(listOf(AlertTarget("american-football", "10", AlertTarget.Kind.TEAM, setOf(AlertType.START)), AlertTarget("football", "5", AlertTarget.Kind.MATCH, setOf(AlertType.GOAL))))
        assertEquals(setOf("t_american-football_10_start", "m_football_5_goal"), topics)
        assertEquals(setOf("b") to setOf("a"), AlertTopics.diff(setOf("a", "c"), setOf("b", "c")))
        assertEquals(AlertType.DEFAULT, AlertType.decode(AlertType.encode(AlertType.DEFAULT)))
    }

    @Test fun `yenileme ve sunucu adresi kurallari`() {
        assertEquals(15, RefreshPolicy.delaySeconds(15, false, true, true))
        assertEquals(60, RefreshPolicy.delaySeconds(15, false, false, true))
        assertEquals(30, RefreshPolicy.delaySeconds(15, true, true, true))
        assertNull(RefreshPolicy.delaySeconds(RefreshPolicy.MANUAL, false, true, true))
        assertNull(RefreshPolicy.delaySeconds(15, false, true, false))
        assertEquals("https://a.onrender.com/", ServerUrl.normalize(" a.onrender.com/ "))
        assertNull(ServerUrl.normalize("http://a.com"))
        assertNull(ServerUrl.normalize("http://10.0.2.2:8080"))
        assertEquals("http://10.0.2.2:8080/", ServerUrl.normalize("http://10.0.2.2:8080", allowLocalHttp = true))
        assertNull(ServerUrl.normalize("merhaba"))
        assertNull(ServerUrl.normalize("https://a.com?x=1"))
    }

    @Test fun `demo verisi her sporda tutarli`() {
        val now = 1798390800L
        val demo = DemoData(zone) { now }
        val today = TurkishText.date(now, zone)
        for (s in Sport.entries) for (d in -2L..2L) for (m in demo.matches(s, today.plusDays(d))) {
            assertEquals(m, demo.detail(s, m.id)?.match)
            if (s == Sport.FOOTBALL && m.hasScore) {
                assertEquals(m.homeScore, m.periods.sumOf { it.home ?: 0 })
                val goals = demo.detail(s, m.id)!!.events.filter { it.homeScore != null }
                assertEquals("${m.homeScore}-${m.awayScore}", goals.lastOrNull()?.let { "${it.homeScore}-${it.awayScore}" } ?: "0-0")
            } else if (m.hasScore && s !in setOf(Sport.TENNIS, Sport.VOLLEYBALL, Sport.AFL)) {
                assertEquals("$s ${m.id}", m.homeScore, m.periods.sumOf { it.home ?: 0 })
                assertEquals("$s ${m.id}", m.awayScore, m.periods.sumOf { it.away ?: 0 })
            }
        }
        val m = demo.matches(Sport.FOOTBALL, today).first()
        assertNotNull(demo.detail(Sport.FOOTBALL, m.id)?.bestPlayer)
        assertEquals(5, demo.headToHead(Sport.FOOTBALL, m.home.id, m.away.id).let { it.homeWins + it.awayWins })
        assertTrue(demo.liveCounts().counts.values.all { it > 0 })
        assertTrue(demo.leagues(Sport.FOOTBALL).size >= 16)
        assertNotNull(demo.player(demo.team(Sport.FOOTBALL, m.home.id)!!.squad.first().id))
    }
}
