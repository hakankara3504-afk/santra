package com.santra.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LeagueOrganizerTest {
    private fun l(id: String, name: String, country: String, priority: Int? = null) = League("football", id, name, country, priority = priority)
    private val catalog = listOf(
        l("9", "Ligue 1", "France", 14), l("1", "Süper Lig", "Turkey", 1), l("2", "1. Lig", "Turkey", 2),
        l("3", "Premier League", "England", 10), l("4", "Eliteserien", "Norway"), l("5", "Allsvenskan", "Sweden"),
    )
    private fun ids(list: List<LeaguePref>) = list.map { it.league.id }
    private val start = LeagueOrganizer.merge(catalog, emptyList())

    @Test fun `ilk acilista oncelikli ligler sirali eklenir`() = assertEquals(listOf("1", "2", "3", "9"), ids(LeagueOrganizer.mine(start)))

    @Test fun `tasima iki yonde de dogru ve kayittan sonra korunur`() {
        val down = LeagueOrganizer.move(start, 0, 2)
        assertEquals(listOf("2", "3", "1", "9"), ids(LeagueOrganizer.mine(down)))
        assertEquals(listOf("9", "2", "3", "1"), ids(LeagueOrganizer.mine(LeagueOrganizer.move(down, 3, 0))))
        assertEquals(down, LeagueOrganizer.move(down, 0, 99))
        val restarted = LeagueOrganizer.merge(catalog.shuffled(), down.shuffled())
        assertEquals(listOf("2", "3", "1", "9"), ids(LeagueOrganizer.mine(restarted)))
    }

    @Test fun `ekleme sona gider kaldirma siralamayi bozmaz`() {
        val added = LeagueOrganizer.add(start, "4")
        assertEquals(listOf("1", "2", "3", "9", "4"), ids(LeagueOrganizer.mine(added)))
        val removed = LeagueOrganizer.remove(added, "2")
        assertEquals(listOf(0, 1, 2, 3), LeagueOrganizer.mine(removed).map { it.position })
        assertEquals(added, LeagueOrganizer.add(added, "4"))
    }

    @Test fun `kaldirilan lig yeniden acilista geri gelmez`() {
        val removed = LeagueOrganizer.remove(start, "1")
        assertFalse(LeagueOrganizer.merge(catalog, removed).first { it.league.id == "1" }.added)
    }

    @Test fun `katalogdan dusen favori lig korunur`() {
        val fav = LeagueOrganizer.setFavorite(start, "4", true)
        assertTrue("4" in ids(LeagueOrganizer.merge(catalog.filter { it.id != "4" }, fav)))
    }

    @Test fun `arama turkce harf ve ulke adiyla calisir`() {
        fun q(s: String, c: String? = null) = ids(LeagueOrganizer.view(start, LeagueScope.ALL, c, s))
        assertEquals(listOf("1"), q("super"))
        assertEquals(listOf("1"), q("SÜPER"))
        assertEquals(listOf("3"), q("ingiltere"))
        assertEquals(listOf("4"), q("norvec"))
        assertEquals(listOf("1", "2"), q("", "Turkey"))
        assertEquals("Turkey", LeagueOrganizer.countries(start).first())
    }

    @Test fun `sifirlama favorileri korur gizlenenleri acar`() {
        var x = LeagueOrganizer.move(start, 0, 3)
        x = LeagueOrganizer.setHidden(LeagueOrganizer.setFavorite(LeagueOrganizer.add(x, "5"), "5", true), "3", true)
        val r = LeagueOrganizer.reset(x)
        assertEquals(listOf("1", "2", "3", "9"), ids(LeagueOrganizer.mine(r)))
        assertEquals(listOf("5"), ids(LeagueOrganizer.view(r, LeagueScope.FAVORITES)))
        assertTrue(LeagueOrganizer.view(r, LeagueScope.HIDDEN).isEmpty())
    }

    @Test fun `mac listesi kullanici sirasini ve gizlemeyi uygular`() {
        fun m(id: String, league: League, status: MatchStatus = MatchStatus.LIVE) = Match("football", id, 100, status, league = league, home = Team("a", "A"), away = Team("b", "B"))
        val matches = listOf(m("m1", catalog[0]), m("m2", catalog[1]), m("m3", catalog[4]), m("m4", catalog[3], MatchStatus.FINISHED))
        fun order(p: List<LeaguePref>, f: MatchFilter = MatchFilter.ALL, mine: Boolean = false) = MatchBoard.sections(matches, p, f, mine).map { it.league.id }
        assertEquals(listOf("1", "3", "9", "4"), order(start))
        assertEquals(listOf("9", "1", "3", "4"), order(LeagueOrganizer.move(start, 3, 0)))
        assertEquals(listOf("3", "9", "4"), order(LeagueOrganizer.setHidden(start, "1", true)))
        assertEquals(listOf("3"), order(start, MatchFilter.FINISHED))
        assertEquals(listOf("1", "3", "9"), order(start, mine = true))
        assertEquals("lig listesi inmeden de oncelik calisir", listOf("1", "3", "9", "4"), order(emptyList()))
    }
}
