import { leaguePriority } from './priority.js';
import { num, str, orNull } from './status.js';

const S = 'tennis';
const HOUR = 3600;
const DAY = 24 * HOUR;

const code = (ts) => new Date(ts).toISOString().slice(0, 10);
const shift = (ts, days) => code(ts + days * DAY * 1000);

function statusOf(x) {
  const s = str(x.event_status).toLowerCase();
  if (/finished|retired|walk ?over|w\.?o/.test(s)) return /walk|w\.?o/.test(s) ? 'AWARDED' : 'FINISHED';
  if (/cancel/.test(s)) return 'CANCELLED';
  if (/postpon/.test(s)) return 'POSTPONED';
  if (/interrupt|suspend|delay/.test(s)) return 'SUSPENDED';
  if (/abandon/.test(s)) return 'ABANDONED';
  if (str(x.event_live) === '1' || /^set \d/.test(s)) return 'LIVE';
  return 'SCHEDULED';
}

/** İstekler UTC ile yapılır, bu yüzden tarih + saat doğrudan UTC'dir. */
export function normalizeTennis(x) {
  const status = statusOf(x);
  const live = status === 'LIVE';
  const [hs, as] = str(x.event_final_result).split('-').map((v) => num(v.trim()));
  const started = status !== 'SCHEDULED' && status !== 'POSTPONED' && status !== 'CANCELLED';
  const league = {
    sport: S, id: str(x.tournament_key), name: str(x.tournament_name), country: str(x.event_type_type),
    logo: null, flag: null, season: orNull(x.tournament_season),
    round: orNull(str(x.tournament_round).split(' - ').at(-1)),
  };
  const set = str(x.event_status).match(/set (\d)/i);
  const points = str(x.event_game_result).trim();
  return {
    sport: S,
    id: str(x.event_key),
    startTs: Math.floor(Date.parse(`${x.event_date}T${x.event_time || '00:00'}:00Z`) / 1000) || 0,
    status,
    code: set ? `S${set[1]}` : status === 'FINISHED' ? 'FT' : str(x.event_status),
    minute: null,
    extra: null,
    clock: live && points && points !== '-' ? points.replace(/\s*-\s*/, '-') : null,
    league: { ...league, priority: leaguePriority(S, league) },
    home: { id: str(x.first_player_key), name: str(x.event_first_player), logo: orNull(x.event_first_player_logo) },
    away: { id: str(x.second_player_key), name: str(x.event_second_player), logo: orNull(x.event_second_player_logo) },
    homeScore: started ? hs ?? null : null,
    awayScore: started ? as ?? null : null,
    // Tiebreak "7.5" gibi gelir; oyun sayısı ondalıktan önceki kısımdır.
    periods: (x.scores || []).map((s) => ({
      key: `S${s.score_set}`, home: num(str(s.score_first).split('.')[0]), away: num(str(s.score_second).split('.')[0]),
    })),
    homeReds: 0,
    awayReds: 0,
    winner: x.event_winner === 'First Player' ? 'home' : x.event_winner === 'Second Player' ? 'away' : null,
  };
}

const TENNIS_STATS = {
  Aces: 'aces', 'Double Faults': 'double_faults', '1st serve percentage': 'first_serve',
  '1st serve points won': 'first_serve_won', '2nd serve points won': 'second_serve_won',
  'Break Points Converted': 'break_points', 'Break points converted': 'break_points',
  'Total Points Won': 'points_won', 'Total points won': 'points_won',
};

export class Tennis {
  constructor(up, config) {
    this.up = up;
    this.config = config;
  }

  async live() {
    const r = await this.up.get(S, 'get_livescore', { timezone: 'UTC' }, this.config.liveTtl);
    return { at: r.at, stale: r.stale, matches: r.data.map(normalizeTennis).filter((m) => m.status === 'LIVE') };
  }

  async byDate(date, tz, today) {
    // Kullanıcının günü iki UTC gününe yayılabilir; ikisi de istenip süzülür.
    const base = Date.parse(date);
    const ttl = date === today ? 5 * 60 : HOUR;
    const params = { date_start: shift(base, -1), date_stop: shift(base, 1), timezone: 'UTC' };
    const fmt = new Intl.DateTimeFormat('en-CA', { timeZone: tz });
    let r = await this.up.get(S, 'get_fixtures', params, ttl);
    const read = () => r.data.map(normalizeTennis).filter((m) => fmt.format(new Date(m.startTs * 1000)) === date);
    let matches = read();
    if (date !== today) return { at: r.at, stale: r.stale, matches };
    const live = await this.live().catch(() => null);
    if (!live) return { at: r.at, stale: r.stale, matches };
    const byId = new Map(live.matches.map((m) => [m.id, m]));
    if (matches.some((m) => m.status === 'LIVE' && !byId.has(m.id))) {
      r = await this.up.get(S, 'get_fixtures', params, 45);
      matches = read();
    }
    return { at: Math.max(r.at, live.at), stale: r.stale, matches: matches.map((m) => (m.status === 'FINISHED' ? m : byId.get(m.id) || m)) };
  }

  async detail(id) {
    const now = this.up.now();
    const params = { match_key: id, date_start: shift(now, -400), date_stop: shift(now, 30), timezone: 'UTC' };
    let r = await this.up.get(S, 'get_fixtures', params, 10 * 60);
    if (!r.data[0]) return null;
    let match = normalizeTennis(r.data[0]);
    if (match.status !== 'FINISHED' && match.startTs * 1000 - now < 30 * 60 * 1000) {
      r = await this.up.get(S, 'get_fixtures', params, 30);
      match = normalizeTennis(r.data[0]);
    }
    const x = r.data[0];
    const stats = {};
    for (const s of x.statistics || []) {
      const key = TENNIS_STATS[s.stat_name];
      if (!key || s.stat_period !== 'match') continue;
      stats[key] ??= { key, home: '0', away: '0' };
      stats[key][str(s.player_key) === match.home.id ? 'home' : 'away'] = str(s.stat_value);
    }
    return {
      at: r.at, stale: r.stale, match, venue: null, referee: null, events: [],
      statistics: Object.values(stats), lineups: [], ratings: [],
    };
  }

  async h2h(home, away) {
    const r = await this.up.get(S, 'get_H2H', { first_player_key: home, second_player_key: away }, 6 * HOUR);
    return { at: r.at, stale: r.stale, matches: (r.data?.H2H || []).map(normalizeTennis) };
  }

  async leagues() {
    const r = await this.up.get(S, 'get_tournaments', {}, DAY);
    return r.data.map((x) => {
      const l = {
        sport: S, id: str(x.tournament_key), name: str(x.tournament_name), country: str(x.event_type_type),
        logo: null, flag: null, season: String(new Date(this.up.now()).getUTCFullYear()), round: null,
      };
      return { ...l, priority: leaguePriority(S, l) };
    });
  }

  async leagueMatches(league) {
    const now = this.up.now();
    const r = await this.up.get(S, 'get_fixtures', {
      tournament_key: league, date_start: shift(now, -14), date_stop: shift(now, 14), timezone: 'UTC',
    }, 15 * 60);
    return { at: r.at, stale: r.stale, matches: r.data.map(normalizeTennis) };
  }

  /** Turnuvanın puan durumu olmaz; dünya sıralaması gösterilir. */
  async standings(league) {
    const type = (await this.leagues()).find((l) => l.id === league)?.country || '';
    const tour = /women|wta|girls/i.test(type) ? 'WTA' : 'ATP';
    const r = await this.up.get(S, 'get_standings', { event_type: tour }, 12 * HOUR);
    return [{
      name: `${tour} dünya sıralaması`,
      rows: r.data.slice(0, 100).map((x) => ({
        rank: num(x.place) || 0, team: { id: str(x.player_key), name: str(x.player), logo: null },
        played: null, win: null, draw: null, lose: null, scored: null, conceded: null,
        points: orNull(x.points), form: null, note: null,
      })),
    }];
  }

  async scorers() { return []; }

  async teams(league) {
    const { matches } = await this.leagueMatches(league);
    const seen = new Map();
    for (const m of matches) for (const p of [m.home, m.away]) seen.set(p.id, p);
    return [...seen.values()].sort((a, b) => a.name.localeCompare(b.name, 'tr'));
  }

  async team(id) {
    const now = this.up.now();
    const [info, games] = await Promise.all([
      this.up.get(S, 'get_players', { player_key: id }, DAY),
      this.up.get(S, 'get_fixtures', { player_key: id, date_start: shift(now, -60), date_stop: shift(now, 14), timezone: 'UTC' }, 15 * 60),
    ]);
    const p = info.data[0];
    const matches = games.data.map(normalizeTennis).sort((a, b) => a.startTs - b.startTs);
    if (!p && !matches.length) return null;
    const self = p
      ? { id: str(p.player_key), name: str(p.player_name), logo: orNull(p.player_logo) }
      : [matches[0].home, matches[0].away].find((t) => t.id === id) || matches[0].home;
    return {
      at: games.at, stale: games.stale, team: self, country: orNull(p?.player_country), founded: null, venue: null,
      recent: matches.filter((m) => m.status !== 'SCHEDULED').slice(-10).reverse(),
      upcoming: matches.filter((m) => m.status === 'SCHEDULED' && m.startTs * 1000 > now).slice(0, 10),
      squad: [],
    };
  }

  async player() { return null; }

  /** Sağlayıcıda arama yok; dünya sıralamasındaki oyuncular taranır. */
  async search(q) {
    const lists = await Promise.all(['ATP', 'WTA'].map((t) =>
      this.up.get(S, 'get_standings', { event_type: t }, 12 * HOUR).catch(() => ({ data: [] }))));
    const needle = q.toLocaleLowerCase('tr');
    return {
      teams: lists.flatMap((r) => r.data).filter((x) => str(x.player).toLocaleLowerCase('tr').includes(needle)
        || str(x.player).toLowerCase().includes(q.toLowerCase()))
        .slice(0, 25).map((x) => ({ id: str(x.player_key), name: str(x.player), logo: null, country: orNull(x.country) })),
      players: [],
    };
  }
}
