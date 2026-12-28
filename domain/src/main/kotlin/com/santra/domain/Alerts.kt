package com.santra.domain

/** Kullanıcının tek tek açıp kapatabildiği bildirim türleri. [key], sunucunun konu adındaki sondur. */
enum class AlertType(val key: String, val title: String) {
    GOAL("goal", "Gol"),
    START("start", "Maç başlangıcı"),
    HALFTIME("halftime", "Devre arası"),
    RED("red", "Kırmızı kart"),
    PENALTY("penalty", "Penaltı"),
    END("end", "Maçın bitmesi"),
    RESULT("result", "Maç sonucu");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key }
        fun decode(raw: String?): Set<AlertType> = raw.orEmpty().split(',').mapNotNull { of(it) }.toSet()
        fun encode(types: Set<AlertType>): String = entries.filter { it in types }.joinToString(",") { it.key }
        val DEFAULT = setOf(GOAL, START, RED, PENALTY, RESULT)
    }
}

data class AlertTarget(val sport: String, val id: String, val kind: Kind, val types: Set<AlertType>) {
    enum class Kind(val prefix: String) { TEAM("t"), MATCH("m") }
}

object AlertTopics {
    /** Sunucudaki `topicsFor` ile birebir aynı biçim: `t_football_645_goal`. */
    fun topics(targets: List<AlertTarget>): Set<String> =
        targets.flatMapTo(sortedSetOf()) { t -> t.types.map { "${t.kind.prefix}_${t.sport}_${t.id}_${it.key}" } }

    /** Abonelikleri baştan kurmak yerine yalnızca farkı uygular. */
    fun diff(current: Set<String>, wanted: Set<String>): Pair<Set<String>, Set<String>> = (wanted - current) to (current - wanted)
}

data class LocalAlert(val type: AlertType, val title: String, val body: String, val match: Match)

/**
 * Firebase kurulmamışken yedek: uygulama açıkken iki yenileme arasındaki farktan bildirim üretir.
 * Metinler sunucudaki `diffMatch` ile aynıdır.
 */
object LocalAlerts {
    fun diff(before: List<Match>, after: List<Match>, targets: List<AlertTarget>): List<LocalAlert> {
        if (before.isEmpty() || targets.isEmpty()) return emptyList()
        val old = before.associateBy { it.sport to it.id }
        return after.flatMap { m ->
            val prev = old[m.sport to m.id] ?: return@flatMap emptyList()
            val wanted = wantedTypes(m, targets)
            if (wanted.isEmpty()) emptyList() else changes(prev, m).filter { it.type in wanted }
        }
    }

    fun wantedTypes(m: Match, targets: List<AlertTarget>): Set<AlertType> = targets.filter {
        it.sport == m.sport && when (it.kind) {
            AlertTarget.Kind.TEAM -> it.id == m.home.id || it.id == m.away.id
            AlertTarget.Kind.MATCH -> it.id == m.id
        }
    }.flatMapTo(mutableSetOf()) { it.types }

    private fun changes(prev: Match, m: Match): List<LocalAlert> = buildList {
        val score = "${m.home.name} ${m.homeScore ?: 0}-${m.awayScore ?: 0} ${m.away.name}"
        val minute = m.minute?.let { if (m.extra != null) "$it+${m.extra}'" else "$it'" }.orEmpty()
        fun put(type: AlertType, title: String, body: String) = add(LocalAlert(type, title, body.trim(), m))

        if (prev.isUpcoming && m.isLive) put(AlertType.START, "Maç başladı", "${m.home.name} - ${m.away.name}")
        if (m.sportType == Sport.FOOTBALL || m.sportType == Sport.HOCKEY) {
            listOf(Triple(prev.homeScore, m.homeScore, m.home.name), Triple(prev.awayScore, m.awayScore, m.away.name)).forEach { (was, now, team) ->
                val a = was ?: 0
                val b = now ?: 0
                if (b > a) put(AlertType.GOAL, "GOL! $score", "$minute $team")
                if (b < a) put(AlertType.GOAL, "Gol iptal: $score", minute)
            }
            if (m.homeReds > prev.homeReds) put(AlertType.RED, "Kırmızı kart: ${m.home.name}", "$minute $score")
            if (m.awayReds > prev.awayReds) put(AlertType.RED, "Kırmızı kart: ${m.away.name}", "$minute $score")
        }
        if (m.code == "HT" && prev.code != "HT") put(AlertType.HALFTIME, "Devre arası", score)
        if ((prev.isLive || prev.isUpcoming) && m.status == MatchStatus.FINISHED) {
            put(AlertType.END, "Maç bitti", "${m.home.name} - ${m.away.name}")
            val winner = when (m.winner) { "home" -> "Kazanan: ${m.home.name}"; "away" -> "Kazanan: ${m.away.name}"; else -> "Berabere" }
            put(AlertType.RESULT, "Maç sonucu: $score", winner)
        }
    }
}

/** Skor yenileme sıklığı; ekran görünmüyorsa istek yapılmaz (bkz. ViewModel'ler). */
object RefreshPolicy {
    const val MANUAL = 0
    val OPTIONS = listOf(15, 30, 60, MANUAL)

    /** Saniye cinsinden bekleme; `null` otomatik yenileme olmadığını söyler. */
    fun delaySeconds(setting: Int, dataSaver: Boolean, hasLive: Boolean, isToday: Boolean): Int? {
        if (setting == MANUAL || !isToday) return null
        val base = if (hasLive) setting else maxOf(setting, 60)
        return if (dataSaver) base * 2 else base
    }
}

object ServerUrl {
    /** Kullanıcının yazdığı adresi düzeltir; güvenli olmayan veya bozuk adres için `null` döner. */
    fun normalize(raw: String, allowLocalHttp: Boolean = false): String? {
        val text = raw.trim().trimEnd('/')
        if (text.isEmpty()) return null
        val withScheme = if ("://" in text) text else "https://$text"
        val uri = runCatching { java.net.URI(withScheme) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        val local = host == "10.0.2.2" || host == "localhost" || host == "127.0.0.1"
        val ok = uri.scheme == "https" || (uri.scheme == "http" && local && allowLocalHttp)
        if (!ok || uri.userInfo != null || uri.query != null || uri.fragment != null) return null
        if (!local && '.' !in host) return null
        return "$withScheme/"
    }
}
