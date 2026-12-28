package com.santra.domain

import java.time.LocalDate
import java.time.ZoneId

/**
 * Sunucu bağlanmadan uygulamayı gezebilmek için kurgu veri. Takım, oyuncu ve maçların tamamı
 * uydurmadır, skorlar ilerlemez ve arayüz bu veriyi her ekranda "Demo verisi" şeridiyle gösterir.
 */
class DemoData(private val zone: ZoneId, private val now: () -> Long = { System.currentTimeMillis() / 1000 }) {

    private val names = mapOf(
        Sport.FOOTBALL to listOf("Kuzeyköy SK", "Limanspor", "Bozkır FK", "Yayla Gençlik", "Çınarlı SK", "Körfez 1919", "Ilgaz FK", "Pınarbaşı SK"),
        Sport.BASKETBALL to listOf("Kuzeyköy Basket", "Liman Potası", "Bozkır BK", "Yayla Basket"),
        Sport.TENNIS to listOf("D. Akıncı", "M. Soylu", "E. Tunalı", "K. Ersöz"),
        Sport.VOLLEYBALL to listOf("Körfez Voleybol", "Çınarlı VK", "Ilgaz Voleybol", "Pınar VK"),
        Sport.HANDBALL to listOf("Bozkır Hentbol", "Limanspor HK", "Yayla HK", "Kuzey Hentbol"),
        Sport.HOCKEY to listOf("Ayaz Kurtları", "Buzul HK", "Zirve HK", "Tipi Hokey"),
        Sport.AMERICAN_FOOTBALL to listOf("Poyrazlar", "Boğalar", "Atmacalar", "Kayalar"),
        Sport.BASEBALL to listOf("Sahil Vuruş", "Tepe Beyzbol", "Vadi BK", "Irmak BK"),
        Sport.RUGBY to listOf("Kale Ragbi", "Dalga RK", "Çelik Ragbi", "Orman RK"),
        Sport.AFL to listOf("Mercanlar", "Fırtına AF", "Güneydoğu AF", "Albatroslar"),
        Sport.MMA to listOf("T. Demirel", "O. Kaplan", "S. Yıldırım", "B. Aras"),
    )

    private fun teams(sport: Sport) = names.getValue(sport).mapIndexed { i, n -> Team("${900 + sport.ordinal * 20 + i}", n) }

    private fun league(sport: Sport, second: Boolean = false) = League(
        sport = sport.key, id = "${9000 + sport.ordinal * 2 + if (second) 1 else 0}",
        name = if (second) "Demo Kupası" else "Demo ${sport.title} Ligi", country = "Demo",
        season = "Demo", round = if (second) "Quarter-finals" else "17", priority = if (second) 2 else 1,
    )

    fun leagues(sport: Sport): List<League> = listOf(league(sport), league(sport, true)) +
        if (sport == Sport.FOOTBALL) CATALOG else emptyList()

    /** Ekranlar lige yalnızca kimliğiyle gelebilir; ad ve ülke buradan tamamlanır. */
    private fun resolve(l: League) = leagues(Sport.of(l.sport)).firstOrNull { it.id == l.id } ?: l

    fun matches(sport: Sport, date: LocalDate): List<Match> {
        val today = TurkishText.date(now(), zone)
        val t = teams(sport)
        val noon = date.atTime(13, 0).atZone(zone).toEpochSecond()
        fun make(n: Int, a: Int, b: Int, cup: Boolean, hour: Int) = Match(
            sport = sport.key, id = "${date.toEpochDay()}$n${"%02d".format(java.util.Locale.ROOT, sport.ordinal)}", startTs = noon + hour * 3600L,
            league = league(sport, cup), home = t[a], away = t[b],
        )
        val football = sport == Sport.FOOTBALL
        val slots = listOf(make(1, 0, 1, false, 0), make(2, 2, 3, false, 2)) +
            if (football) listOf(make(3, 4, 5, false, 4), make(4, 6, 7, true, 5), make(5, 1, 2, true, 6), make(6, 3, 0, true, 7)) else emptyList()
        return slots.mapIndexed { i, m ->
            when {
                date > today -> m
                date < today -> finish(m, i)
                i == 0 -> live(m.copy(startTs = now() - 55 * 60))
                i == 1 -> m.copy(startTs = maxOf(now() + 90 * 60, m.startTs))
                i == 2 -> finish(m.copy(startTs = now() - 4 * 3600), i)
                i == 3 -> live(m.copy(startTs = now() - 47 * 60)).copy(status = MatchStatus.BREAK, code = "HT", minute = 45, homeScore = 0, awayScore = 0, periods = listOf(Period("H1", 0, 0)), homeReds = 0)
                i == 4 -> m.copy(status = MatchStatus.POSTPONED, code = "PST")
                else -> m.copy(status = MatchStatus.CANCELLED, code = "CANC")
            }
        }
    }

    private fun live(m: Match): Match = when (m.sportType) {
        Sport.FOOTBALL -> m.copy(status = MatchStatus.LIVE, code = "2H", minute = 63, homeScore = 2, awayScore = 1, periods = listOf(Period("H1", 1, 1), Period("H2", 1, 0)), awayReds = 1)
        Sport.BASKETBALL -> m.copy(status = MatchStatus.LIVE, code = "Q3", clock = "6", homeScore = 58, awayScore = 61, periods = listOf(Period("Q1", 22, 19), Period("Q2", 21, 28), Period("Q3", 15, 14)))
        Sport.TENNIS -> m.copy(status = MatchStatus.LIVE, code = "S2", clock = "40-30", homeScore = 1, awayScore = 0, periods = listOf(Period("S1", 6, 4), Period("S2", 3, 2)))
        Sport.VOLLEYBALL -> m.copy(status = MatchStatus.LIVE, code = "S3", homeScore = 1, awayScore = 1, periods = listOf(Period("S1", 25, 21), Period("S2", 23, 25), Period("S3", 14, 12)))
        Sport.HANDBALL -> m.copy(status = MatchStatus.LIVE, code = "2H", homeScore = 21, awayScore = 19, periods = listOf(Period("H1", 13, 12), Period("H2", 8, 7)))
        Sport.HOCKEY -> m.copy(status = MatchStatus.LIVE, code = "P2", clock = "11", homeScore = 2, awayScore = 1, periods = listOf(Period("P1", 1, 1), Period("P2", 1, 0)))
        Sport.AMERICAN_FOOTBALL -> m.copy(status = MatchStatus.LIVE, code = "Q2", clock = "04:12", homeScore = 10, awayScore = 7, periods = listOf(Period("Q1", 7, 0), Period("Q2", 3, 7)))
        Sport.BASEBALL -> m.copy(status = MatchStatus.LIVE, code = "IN4", homeScore = 3, awayScore = 2, periods = listOf(Period("I1", 1, 0), Period("I2", 0, 2), Period("I3", 2, 0), Period("I4", 0, 0)))
        Sport.RUGBY -> m.copy(status = MatchStatus.LIVE, code = "2H", homeScore = 17, awayScore = 13, periods = listOf(Period("H1", 10, 13), Period("H2", 7, 0)))
        Sport.AFL -> m.copy(status = MatchStatus.LIVE, code = "Q3", homeScore = 61, awayScore = 54)
        Sport.MMA -> m.copy(status = MatchStatus.LIVE, code = "LIVE")
    }

    private fun finish(m: Match, seed: Int): Match {
        val home = seed % 2 == 0
        val won = if (home) "home" else "away"
        fun score(high: Int, low: Int, periods: List<Pair<String, Pair<Int, Int>>>) = m.copy(
            status = MatchStatus.FINISHED, code = "FT", minute = if (m.sportType == Sport.FOOTBALL) 90 else null,
            homeScore = if (home) high else low, awayScore = if (home) low else high, winner = won,
            periods = periods.map { (k, v) -> if (home) Period(k, v.first, v.second) else Period(k, v.second, v.first) },
        )
        return when (m.sportType) {
            Sport.FOOTBALL -> score(2, 1, listOf("H1" to (1 to 1), "H2" to (1 to 0)))
            Sport.BASKETBALL -> score(84, 77, listOf("Q1" to (20 to 18), "Q2" to (22 to 21), "Q3" to (19 to 20), "Q4" to (23 to 18)))
            Sport.TENNIS -> score(2, 1, listOf("S1" to (6 to 4), "S2" to (3 to 6), "S3" to (7 to 5)))
            Sport.VOLLEYBALL -> score(3, 1, listOf("S1" to (25 to 20), "S2" to (22 to 25), "S3" to (25 to 18), "S4" to (25 to 23)))
            Sport.HANDBALL -> score(31, 28, listOf("H1" to (16 to 14), "H2" to (15 to 14)))
            Sport.HOCKEY -> score(4, 2, listOf("P1" to (1 to 1), "P2" to (2 to 0), "P3" to (1 to 1)))
            Sport.AMERICAN_FOOTBALL -> score(24, 17, listOf("Q1" to (7 to 3), "Q2" to (7 to 7), "Q3" to (3 to 0), "Q4" to (7 to 7)))
            Sport.RUGBY -> score(24, 19, listOf("H1" to (14 to 9), "H2" to (10 to 10)))
            Sport.AFL -> score(88, 79, emptyList())
            Sport.MMA -> m.copy(status = MatchStatus.FINISHED, code = "FT", winner = won)
            Sport.BASEBALL -> score(5, 3, (1..9).map { "I$it" to ((if (it % 3 == 1) 1 else if (it == 5) 2 else 0) to (if (it % 4 == 2 || it == 9) 1 else 0)) })
        }
    }

    /** Kimlik günü de taşır, böylece her demo maçı yeniden üretilebilir. */
    private fun find(sport: Sport, id: String): Match? {
        val day = id.dropLast(3).toLongOrNull() ?: return null
        return matches(sport, LocalDate.ofEpochDay(day)).firstOrNull { it.id == id }
    }

    fun detail(sport: Sport, id: String): MatchDetail? {
        val m = find(sport, id) ?: return null
        val played = m.hasScore
        val football = sport == Sport.FOOTBALL
        val lineups = if (football && played) listOf(lineup("home", m.home, "4-3-3"), lineup("away", m.away, "4-4-2")) else emptyList()
        return MatchDetail(
            updatedAt = now() * 1000, match = m, venue = "Demo Stadı", referee = if (football) "Demo Hakem" else null,
            events = if (football && played) footballEvents(m, lineups) else emptyList(),
            statistics = if (played) stats(sport) else emptyList(), lineups = lineups,
            ratings = lineups.map { ratings(it, m) },
        )
    }

    private fun lineup(side: String, team: Team, formation: String): Lineup {
        val rows = listOf(1) + formation.split('-').map { it.toInt() }
        var n = 0
        val starters = rows.flatMapIndexed { r, count ->
            (1..count).map { c ->
                val number = ++n
                LineupPlayer("${team.id}$number", player(team, number), number, listOf("G", "D", "M", "F")[r], "${r + 1}:$c")
            }
        }
        val subs = (12..18).map { LineupPlayer("${team.id}$it", player(team, it), it, listOf("G", "D", "M", "F")[it % 4]) }
        return Lineup(side, formation, "Demo Teknik Direktör", starters, subs)
    }

    private fun player(team: Team, n: Int): String =
        "${"ABCDEFGHKLMNOPRSTY"[(n + team.id.toInt()) % 18]}. ${SURNAMES[(n * 7 + team.id.toInt()) % SURNAMES.size]}"

    private fun footballEvents(m: Match, lineups: List<Lineup>): List<MatchEvent> {
        val h = lineups[0].starters
        val a = lineups[1].starters
        val limit = m.minute ?: 90
        val firstHome = (m.homeScore ?: 0) > 0
        val base = buildList {
            if (firstHome) add(MatchEvent(EventType.GOAL, "home", minute = 14, player = h[9].name, playerId = h[9].id, assist = h[6].name, homeScore = 1, awayScore = 0))
            add(MatchEvent(EventType.YELLOW, "away", minute = 27, player = a[3].name, playerId = a[3].id))
            if ((m.awayScore ?: 0) > 0) add(MatchEvent(EventType.PENALTY_GOAL, "away", minute = 38, player = a[10].name, playerId = a[10].id, homeScore = if (firstHome) 1 else 0, awayScore = 1))
            if (m.awayReds > 0) add(MatchEvent(EventType.SECOND_YELLOW, "away", minute = 51, player = a[3].name, playerId = a[3].id))
            add(MatchEvent(EventType.VAR, "home", minute = 55, player = h[8].name, detail = "Goal Disallowed - offside"))
            val late = if ((m.homeScore ?: 0) > 1) "home" else "away"
            val scorer = if (late == "home") h[10] else a[9]
            if ((m.homeScore ?: 0) + (m.awayScore ?: 0) == 3) add(MatchEvent(EventType.GOAL, late, minute = 58, player = scorer.name, playerId = scorer.id, homeScore = m.homeScore, awayScore = m.awayScore))
            add(MatchEvent(EventType.SUBSTITUTION, "home", minute = 61, player = h[7].name, playerId = h[7].id, assist = lineups[0].substitutes[2].name))
        }
        return base.filter { (it.minute ?: 0) <= limit }
    }

    private fun stats(sport: Sport): List<Stat> = when (sport) {
        Sport.FOOTBALL -> listOf(
            Stat("possession", "54%", "46%"), Stat("shots", "13", "8"), Stat("shots_on", "5", "3"), Stat("shots_off", "6", "4"),
            Stat("corners", "6", "2"), Stat("fouls", "9", "13"), Stat("offsides", "2", "1"), Stat("yellow", "0", "2"), Stat("red", "0", "1"), Stat("saves", "2", "3"),
        )
        Sport.BASKETBALL -> listOf(Stat("field_goals", "22/47", "24/50"), Stat("three_points", "7/19", "8/22"), Stat("free_throws", "7/9", "5/8"), Stat("rebounds", "28", "31"), Stat("assists", "15", "17"), Stat("turnovers", "9", "11"))
        Sport.TENNIS -> listOf(Stat("aces", "6", "3"), Stat("double_faults", "1", "4"), Stat("first_serve", "64%", "58%"))
        Sport.AMERICAN_FOOTBALL -> listOf(Stat("first_downs", "11", "9"), Stat("total_yards", "186", "159"), Stat("passing_yards", "121", "104"), Stat("rushing_yards", "65", "55"), Stat("turnovers", "0", "1"))
        else -> emptyList()
    }

    private fun ratings(l: Lineup, m: Match): TeamRatings {
        val players = l.starters.mapIndexed { i, p ->
            val scorer = if (l.side == "home") i == 9 || i == 10 else i == 10
            RatedPlayer(p.id, p.name, null, p.number, p.position, 6.2 + ((i * 7) % 11) / 10.0 + if (scorer) 1.1 else 0.0, m.minute ?: 90, if (scorer) 1 else 0)
        }.sortedByDescending { it.rating }
        return TeamRatings(l.side, Math.round(players.map { it.rating }.average() * 100) / 100.0, players)
    }

    fun headToHead(sport: Sport, home: String, away: String): HeadToHead {
        val t = teams(sport)
        val a = t.firstOrNull { it.id == home } ?: return HeadToHead()
        val b = t.firstOrNull { it.id == away } ?: return HeadToHead()
        val today = TurkishText.date(now(), zone)
        val list = (1..5).map { i ->
            val day = today.minusDays(i * 120L)
            val swap = i % 2 == 0
            finish(
                Match(sport.key, "", day.atTime(19, 0).atZone(zone).toEpochSecond(), league = league(sport), home = if (swap) b else a, away = if (swap) a else b),
                if (i < 4) 0 else 1,
            )
        }
        fun wins(id: String) = list.count { (if (it.winner == "home") it.home.id else it.away.id) == id }
        return HeadToHead(wins(home), 0, wins(away), list)
    }

    fun standings(ref: League): Standings {
        val league = resolve(ref)
        val sport = Sport.of(league.sport)
        if (!league.isDemo) return Standings(league)
        val rows = teams(sport).mapIndexed { i, t ->
            val win = 11 - i
            val draw = if (sport == Sport.FOOTBALL) 3 else 0
            StandingRow(
                rank = i + 1, team = t, played = 17, win = win, draw = draw, lose = 17 - win - draw, scored = 34 - i * 3, conceded = 14 + i * 2,
                points = "${win * 3 + draw}", form = listOf("WWDWW", "WLWWD", "DWLWL", "LWLDW")[i % 4],
            )
        }
        return Standings(league, listOf(StandingGroup("", rows)))
    }

    fun leagueMatches(ref: League): LeagueMatches {
        val league = resolve(ref)
        val sport = Sport.of(league.sport)
        val today = TurkishText.date(now(), zone)
        val days = if (league.isDemo) (-7L..7L step 3).map { today.plusDays(it) } + today else emptyList()
        val list = days.distinct().sorted().flatMap { matches(sport, it) }.filter { it.league.id == league.id }
        return LeagueMatches(league, now() * 1000, false, list.sortedBy { it.startTs })
    }

    fun leagueTeams(ref: League) = resolve(ref).let { LeagueTeams(it, if (it.isDemo) teams(Sport.of(it.sport)) else emptyList()) }

    fun scorers(ref: League): Scorers {
        val league = resolve(ref)
        if (!league.isDemo || Sport.of(league.sport) != Sport.FOOTBALL) return Scorers(league)
        return Scorers(league, teams(Sport.FOOTBALL).mapIndexed { i, t -> Scorer("${t.id}10", player(t, 10), null, t, 14 - i, 5 - i / 2, i % 3, 17) })
    }

    fun team(sport: Sport, id: String): TeamDetail? {
        val t = teams(sport).firstOrNull { it.id == id } ?: return null
        val today = TurkishText.date(now(), zone)
        val all = (-9L..9L).flatMap { matches(sport, today.plusDays(it)) }.filter { it.home.id == id || it.away.id == id }
        val squad = if (sport == Sport.FOOTBALL) lineup("home", t, "4-3-3").let { it.starters + it.substitutes }
            .map { SquadPlayer(it.id.orEmpty(), it.name, null, it.number, it.position, 19 + (it.number ?: 0) % 14) } else emptyList()
        return TeamDetail(
            now() * 1000, false, t, "Demo", 1950, "Demo Stadı",
            recent = all.filter { it.isFinished || it.isLive }.sortedByDescending { it.startTs }.take(6),
            upcoming = all.filter { it.isUpcoming }.sortedBy { it.startTs }.take(6), squad = squad,
        )
    }

    fun player(id: String): PlayerDetail? {
        val t = teams(Sport.FOOTBALL).firstOrNull { id.startsWith(it.id) } ?: return null
        val n = id.removePrefix(t.id).toIntOrNull() ?: return null
        return PlayerDetail(
            now() * 1000, false, id, player(t, n), null, "Demo", 19 + n % 14, "180 cm", "75 kg", if (n == 1) "Goalkeeper" else "Midfielder",
            listOf(PlayerSeason(league(Sport.FOOTBALL).name, "Demo", t, 17, n % 6, n % 4, n % 3, 0, 6.9)),
        )
    }

    fun search(sport: Sport, query: String): SearchResult {
        val q = TurkishText.fold(query.trim())
        val people = if (sport == Sport.FOOTBALL) teams(sport).flatMap { t -> (1..18).map { PlayerRef("${t.id}$it", player(t, it), null, t.name) } } else emptyList()
        return SearchResult(
            teams(sport).filter { q in TurkishText.fold(it.name) }.map { it.copy(country = "Demo") },
            people.filter { q in TurkishText.fold(it.name) }.take(20),
            leagues(sport).filter { q in TurkishText.fold("${it.name} ${CountryNames.turkish(it.country)}") },
        )
    }

    fun liveCounts() = LiveCounts(Sport.entries.associate { s -> s.key to matches(s, TurkishText.date(now(), zone)).count { it.isLive } })

    private val League.isDemo get() = country == "Demo"

    private companion object {
        val SURNAMES = listOf("Akça", "Boran", "Cevher", "Duman", "Erdem", "Fidan", "Güneş", "Hazar", "Irmak", "Koray", "Leven", "Mert", "Oral", "Pala", "Serin", "Toprak", "Uçar", "Varol", "Yurt", "Zorlu", "Çelen", "Şener", "Öktem")

        /** Lig düzenleme ekranını denemek için yalnızca ad listesi; bu liglere ait maç üretilmez. */
        val CATALOG = listOf(
            Triple("203", "Süper Lig", "Turkey"), Triple("204", "1. Lig", "Turkey"), Triple("205", "2. Lig", "Turkey"), Triple("552", "3. Lig", "Turkey"), Triple("206", "Türkiye Kupası", "Turkey"),
            Triple("39", "Premier League", "England"), Triple("140", "La Liga", "Spain"), Triple("78", "Bundesliga", "Germany"), Triple("135", "Serie A", "Italy"), Triple("61", "Ligue 1", "France"),
            Triple("2", "UEFA Şampiyonlar Ligi", "Europe"), Triple("3", "UEFA Avrupa Ligi", "Europe"), Triple("848", "UEFA Konferans Ligi", "Europe"),
            Triple("1", "Dünya Kupası", "World"), Triple("4", "Avrupa Şampiyonası", "Europe"), Triple("9", "Copa America", "World"),
        ).mapIndexed { i, (id, name, country) -> League("football", id, name, country, priority = 10 + i) }
    }
}
