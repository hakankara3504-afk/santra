import { num, str, orNull } from './status.js';

const S = 'mma';
const HOUR = 3600;
const DAY = 24 * HOUR;
const LEAGUE = { sport: S, id: '1', name: 'MMA', country: 'World', logo: null, flag: null, season: null, round: null, priority: 5 };

// Burada "WO" hükmen değil, dövüşçülerin ringe yürüyüşüdür; bu yüzden ortak tablo kullanılmaz.
const STATUS = {
  NS: 'SCHEDULED', TBD: 'SCHEDULED', IN: 'SCHEDULED', PF: 'SCHEDULED', WO: 'SCHEDULED', LIVE: 'LIVE', EOR: 'LIVE',
  FT: 'FINISHED', CANC: 'CANCELLED', PST: 'POSTPONED', POST: 'POSTPONED', ABD: 'ABANDONED',
};

export function normalizeFight(x) {
  const short = str(x.status?.short).toUpperCase();
  const side = (f) => ({ id: str(f?.id), name: str(f?.name) || '-', logo: orNull(f?.logo) });
  return {
    sport: S, id: str(x.id),
    startTs: num(x.timestamp) ?? (Math.floor(Date.parse(x.date || 0) / 1000) || 0),
    status: STATUS[short] || 'SCHEDULED', code: short, minute: null, extra: null, clock: null,
    league: { ...LEAGUE, round: orNull([x.slug, x.category].filter(Boolean).join(' · ')) },
    home: side(x.fighters?.first), away: side(x.fighters?.second),
    // Dövüşlerde skor yoktur; yalnızca kazanan bildirilir.
    homeScore: null, awayScore: null, periods: [], homeReds: 0, awayReds: 0,
    winner: x.fighters?.first?.winner === true ? 'home' : x.fighters?.second?.winner === true ? 'away' : null,
  };
}

const pack = (r) => ({ at: r.at, stale: r.stale, matches: r.data.map(normalizeFight) });
const isLive = (m) => m.status === 'LIVE';

export class Mma {
  constructor(up, config) { this.up = up; this.config = config; }

  async byDate(date, tz, today) {
    const params = { date, timezone: tz };
    if (date !== today) return pack(await this.up.get(S, 'fights', params, HOUR));
    const r = pack(await this.up.get(S, 'fights', params, 5 * 60));
    const now = this.up.now() / 1000;
    const busy = r.matches.some((m) => isLive(m) || (m.status === 'SCHEDULED' && m.startTs < now + 60));
    return busy ? pack(await this.up.get(S, 'fights', params, Math.max(30, this.config.liveTtl))) : r;
  }

  async live(today, tz) {
    const r = await this.byDate(today, tz, today);
    return { ...r, matches: r.matches.filter(isLive) };
  }

  async detail(id) {
    let r = await this.up.get(S, 'fights', { id }, 10 * 60);
    if (!r.data[0]) return null;
    let match = normalizeFight(r.data[0]);
    if (match.status !== 'FINISHED' && match.startTs * 1000 - this.up.now() < 30 * 60 * 1000) {
      r = await this.up.get(S, 'fights', { id }, 30);
      match = normalizeFight(r.data[0]);
    }
    return { at: r.at, stale: r.stale, match, venue: null, referee: null, events: [], statistics: [], lineups: [], ratings: [] };
  }

  async #fights(fighter) {
    const y = new Date(this.up.now()).getUTCFullYear();
    const lists = await Promise.all([y - 1, y].map((season) => this.up.get(S, 'fights', { fighter, season }, 6 * HOUR).catch(() => null)));
    const good = lists.filter(Boolean);
    return { at: good[0]?.at ?? this.up.now(), stale: good.some((r) => r.stale), matches: good.flatMap((r) => pack(r).matches) };
  }

  async h2h(home, away) {
    const r = await this.#fights(home);
    return { ...r, matches: r.matches.filter((m) => m.home.id === away || m.away.id === away) };
  }

  async leagues() { return [{ ...LEAGUE, season: String(new Date(this.up.now()).getUTCFullYear()) }]; }
  async leagueMatches(_, season) { return pack(await this.up.get(S, 'fights', { season }, HOUR)); }
  async standings() { return []; }
  async scorers() { return []; }
  async teams() { return []; }
  async player() { return null; }

  async team(id) {
    const [info, fights] = await Promise.all([this.up.get(S, 'fighters', { id }, DAY), this.#fights(id)]);
    const x = info.data[0];
    if (!x) return null;
    const all = fights.matches.sort((a, b) => a.startTs - b.startTs);
    return {
      at: fights.at, stale: fights.stale, team: { id: str(x.id), name: str(x.name), logo: orNull(x.photo ?? x.logo) },
      country: orNull(typeof x.country === 'object' ? x.country?.name : x.country), founded: null, venue: orNull(x.category),
      recent: all.filter((m) => m.status !== 'SCHEDULED').slice(-10).reverse(),
      upcoming: all.filter((m) => m.status === 'SCHEDULED').slice(0, 10), squad: [],
    };
  }

  async search(q) {
    const r = await this.up.get(S, 'fighters', { search: q }, DAY);
    return { teams: r.data.slice(0, 25).map((x) => ({ id: str(x.id), name: str(x.name), logo: orNull(x.photo ?? x.logo), country: null })), players: [] };
  }
}
