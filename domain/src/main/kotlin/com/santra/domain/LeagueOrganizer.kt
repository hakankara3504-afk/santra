package com.santra.domain

/**
 * Bir ligin kullanıcıya özel durumu.
 * [added]: "Listem"de mi; ana ekranda kendi sırasıyla en üstte gösterilir.
 * [position]: yalnızca [added] olan liglerde anlamlıdır.
 */
data class LeaguePref(
    val league: League,
    val added: Boolean = false,
    val favorite: Boolean = false,
    val hidden: Boolean = false,
    val position: Int = Int.MAX_VALUE,
)

enum class LeagueScope(val title: String) {
    MINE("Listem"), ALL("Tüm ligler"), FAVORITES("Favoriler"), HIDDEN("Gizlenen")
}

/** Lig düzenleme kurallarının tamamı; Android'e bağımlı değildir ve birim testleri vardır. */
object LeagueOrganizer {

    private val catalogOrder: Comparator<LeaguePref> =
        compareBy<LeaguePref> { it.league.priority ?: Int.MAX_VALUE }
            .thenBy(TurkishText.collator) { CountryNames.turkish(it.league.country) }
            .thenBy(TurkishText.collator) { it.league.name }

    /** Sunucudan gelen ligleri kullanıcının kayıtlı tercihleriyle birleştirir. */
    fun merge(catalog: List<League>, saved: List<LeaguePref>): List<LeaguePref> {
        val byId = saved.associateBy { it.league.id }
        // Daha önce hiç görülmemiş öncelikli lig listeye kendiliğinden girer;
        // kullanıcının kaldırdığı lig kayıtlı olduğu için geri gelmez.
        val fresh = catalog.map { league -> byId[league.id]?.copy(league = league) ?: LeaguePref(league, added = league.priority != null) }
        val catalogIds = catalog.mapTo(HashSet()) { it.id }
        // Sezon arasında katalogdan düşen lig, kullanıcının listesinden silinmez.
        val missing = saved.filter { it.league.id !in catalogIds && (it.added || it.favorite || it.hidden) }
        return renumber((fresh + missing).sortedWith(compareBy<LeaguePref> { it.position }.then(catalogOrder)))
    }

    fun mine(all: List<LeaguePref>): List<LeaguePref> = all.filter { it.added }.sortedBy { it.position }

    fun view(all: List<LeaguePref>, scope: LeagueScope, country: String? = null, query: String = ""): List<LeaguePref> {
        val needle = TurkishText.fold(query.trim())
        val scoped = when (scope) {
            LeagueScope.MINE -> mine(all)
            LeagueScope.ALL -> all.sortedWith(catalogOrder)
            LeagueScope.FAVORITES -> all.filter { it.favorite }.sortedWith(compareBy<LeaguePref> { it.position }.then(catalogOrder))
            LeagueScope.HIDDEN -> all.filter { it.hidden }.sortedWith(catalogOrder)
        }
        return scoped.filter { p ->
            (country == null || p.league.country == country) &&
                (needle.isEmpty() || TurkishText.fold("${p.league.name} ${CountryNames.turkish(p.league.country)} ${p.league.country}").contains(needle))
        }
    }

    fun countries(all: List<LeaguePref>): List<String> =
        all.map { it.league.country }.filter { it.isNotBlank() }.distinct()
            .sortedWith(compareBy<String> { if (it == "Turkey") 0 else 1 }.thenBy(TurkishText.collator) { CountryNames.turkish(it) })

    fun add(all: List<LeaguePref>, id: String): List<LeaguePref> {
        val end = (mine(all).lastOrNull()?.position ?: -1) + 1
        return all.map { if (it.league.id == id && !it.added) it.copy(added = true, hidden = false, position = end) else it }
    }

    fun remove(all: List<LeaguePref>, id: String): List<LeaguePref> =
        renumber(all.map { if (it.league.id == id) it.copy(added = false, position = Int.MAX_VALUE) else it })

    fun setFavorite(all: List<LeaguePref>, id: String, favorite: Boolean): List<LeaguePref> =
        all.map { if (it.league.id == id) it.copy(favorite = favorite) else it }

    fun setHidden(all: List<LeaguePref>, id: String, hidden: Boolean): List<LeaguePref> =
        all.map { if (it.league.id == id) it.copy(hidden = hidden) else it }

    /** "Listem" içindeki [from] sırasındaki ligi [to] sırasına taşır. */
    fun move(all: List<LeaguePref>, from: Int, to: Int): List<LeaguePref> {
        val list = mine(all).toMutableList()
        if (from !in list.indices || to !in list.indices || from == to) return all
        list.add(to, list.removeAt(from))
        val positions = list.withIndex().associate { (i, p) -> p.league.id to i }
        return all.map { p -> positions[p.league.id]?.let { p.copy(position = it) } ?: p }
    }

    /** Sıralamayı ve listeyi ilk hâline getirir; yıldızlara dokunmaz, gizlenenleri geri açar. */
    fun reset(all: List<LeaguePref>): List<LeaguePref> = renumber(
        all.map { it.copy(added = it.league.priority != null, hidden = false, position = Int.MAX_VALUE) }.sortedWith(catalogOrder),
    )

    private fun renumber(all: List<LeaguePref>): List<LeaguePref> {
        val positions = all.filter { it.added }.sortedBy { it.position }.withIndex().associate { (i, p) -> p.league.id to i }
        return all.map { it.copy(position = positions[it.league.id] ?: Int.MAX_VALUE) }
    }
}

enum class MatchFilter(val title: String) { ALL("Tümü"), LIVE("Canlı"), UPCOMING("Başlamamış"), FINISHED("Biten") }

data class LeagueSection(val league: League, val matches: List<Match>, val favorite: Boolean, val mine: Boolean)

/** Günün maçlarını kullanıcının lig düzenine göre gruplar. */
object MatchBoard {
    fun sections(
        matches: List<Match>,
        prefs: List<LeaguePref>,
        filter: MatchFilter = MatchFilter.ALL,
        onlyMine: Boolean = false,
    ): List<LeagueSection> {
        val byId = prefs.associateBy { it.league.id }
        return matches.asSequence()
            .filter { accepts(filter, it) }
            .groupBy { it.league.id }
            .filterKeys { id -> byId[id]?.hidden != true && (!onlyMine || byId[id]?.added == true) }
            .map { (id, list) ->
                val pref = byId[id]
                LeagueSection(
                    league = list.first().league,
                    matches = list.sortedWith(compareBy({ it.startTs }, { it.home.name })),
                    favorite = pref?.favorite == true,
                    mine = if (prefs.isEmpty()) list.first().league.priority != null else pref?.added == true,
                )
            }
            .sortedWith(
                compareBy<LeagueSection> { if (it.mine) 0 else 1 }
                    .thenBy { byId[it.league.id]?.takeIf { p -> p.added }?.position ?: Int.MAX_VALUE }
                    .thenBy { it.league.priority ?: Int.MAX_VALUE }
                    .thenBy(TurkishText.collator) { CountryNames.turkish(it.league.country) }
                    .thenBy(TurkishText.collator) { it.league.name },
            )
    }

    fun accepts(filter: MatchFilter, m: Match) = when (filter) {
        MatchFilter.ALL -> true
        MatchFilter.LIVE -> m.isLive
        MatchFilter.UPCOMING -> m.isUpcoming
        MatchFilter.FINISHED -> m.isFinished
    }
}
