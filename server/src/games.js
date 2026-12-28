import { leaguePriority } from './priority.js';
import { toStatus, isLive, num, str, orNull, team } from './status.js';

// API-Sports'un "games" ailesi: basketbol, voleybol, hentbol, buz hokeyi,
// Amerikan futbolu, beyzbol, ragbi ve Avustralya futbolu. Alan adları spora göre değiştiği için skor ve
// periyot okuma tek yerde, savunmacı biçimde yapılır.
const HOUR = 3600;
const DAY = 24 * HOUR;
const NFL = 'american-football';

/** `5`, `"5"` veya `{ total: 5 }` biçimlerinin hepsini okur. */
const total = (v) => (v && typeof v === 'object' ? num(v.total ?? v.all ?? v.score) : num(v));

/** `{home, away}` veya hokeydeki `"2-1"` metni. */
function pair(v) {
  if (typeof v === 'string') {
    const m = v.match(/^\s*(\d+)\s*-\s*(\d+)\s*$/);
    return m ? [Number(m[1]), Number(m[2])] : [null, null];
  }
  return [num(v?.home), num(v?.away)];
}

const PERIOD_KEYS = {
  basketball: [['quarter_1', 'Q1'], ['quarter_2', 'Q2'], ['quarter_3', 'Q3'], ['quarter_4', 'Q4'], ['over_time', 'OT']],
  [NFL]: [['quarter_1', 'Q1'], ['quarter_2', 'Q2'], ['quarter_3', 'Q3'], ['quarter_4', 'Q4'], ['overtime', 'OT']],
  volleyball: [['first', 'S1'], ['second', 'S2'], ['third', 'S3'], ['fourth', 'S4'], ['fifth', 'S5']],
  handball: [['first', 'H1'], ['second', 'H2'], ['extra_time', 'ET'], ['second_extra_time', 'ET2'], ['penalties', 'PEN']],
  rugby: [['first', 'H1'], ['second', 'H2'], ['overtime', 'ET'], ['second_overtime', 'ET2']],
  hockey: [['first', 'P1'], ['second', 'P2'], ['third', 'P3'], ['overtime', 'OT'], ['penalties', 'PEN']],
};

function readPeriods(sport, x) {
  const s = x.scores || {};
  let rows = [];
  if (sport === 'baseball') {
    const h = s.home?.innings || {};
    const a = s.away?.innings || {};
    rows = [1, 2, 3, 4, 5, 6, 7, 8, 9].map((i) => [`I${i}`, num(h[i]), num(a[i])]);
    rows.push(['EX', num(h.extra), num(a.extra)]);
  } else if (sport === 'basketball' || sport === NFL) {
    rows = PERIOD_KEYS[sport].map(([from, key]) => [key, num(s.home?.[from]), num(s.away?.[from])]);
  } else if (PERIOD_KEYS[sport]) {
    rows = PERIOD_KEYS[sport].map(([from, key]) => [key, ...pair(x.periods?.[from])]);
  }
  return rows.filter(([, h, a]) => h !== null || a !== null).map(([key, home, away]) => ({ key, home, away }));
}

export function normalizeGame(sport, x) {
  // AFL'de kimlik `game.id` altındadır.
  const g = sport === NFL ? { ...x.game, ...x, id: x.game?.id, status: x.game?.status } : x;
  const startTs = num(sport === NFL ? x.game?.date?.timestamp : x.timestamp)
    ?? Math.floor(Date.parse(x.date || 0) / 1000);
  const short = str(g.status?.short);
  const status = toStatus(short);
  const country = x.country || x.league?.country || (sport === 'afl' ? { name: 'Australia' } : {});
  const week = sport === NFL ? x.game?.week : x.week ?? x.round;
  const league = {
    sport, id: str(x.league?.id), name: str(x.league?.name) || (sport === 'afl' ? 'AFL' : ''), country: str(country.name),
    logo: orNull(x.league?.logo), flag: orNull(country.flag), season: orNull(x.league?.season),
    round: orNull(week),
  };
  const homeScore = total(x.scores?.home);
  const awayScore = total(x.scores?.away);
  const timer = orNull(g.status?.timer ?? x.timer); // hokeyde maçın kökünde
  return {
    sport,
    id: str(g.id ?? x.game?.id),
    startTs,
    status,
    code: short,
    minute: null,
    extra: null,
    clock: isLive({ status }) ? timer : null,
    league: { ...league, priority: leaguePriority(sport, league) },
    home: team(x.teams?.home),
    away: team(x.teams?.away),
    homeScore,
    awayScore,
    periods: readPeriods(sport, x),
    homeReds: 0,
    awayReds: 0,
    winner: status === 'FINISHED' && homeScore !== null && homeScore !== awayScore
      ? (homeScore > awayScore ? 'home' : 'away') : null,
  };
}

const NFL_STATS = [
  ['first_downs', (s) => s.first_downs?.total], ['total_yards', (s) => s.yards?.total],
  ['plays', (s) => s.plays?.total], ['passing_yards', (s) => s.passing?.total],
  ['rushing_yards', (s) => s.rushings?.total], ['turnovers', (s) => s.turnovers?.total],
  ['possession_time', (s) => s.posession?.total ?? s.possession?.total],
  ['penalties', (s) => s.penalties?.total],
];
const BASKET_STATS = [
  ['field_goals', (s) => made(s.field_goals)], ['three_points', (s) => made(s.threepoint_goals)],
  ['free_throws', (s) => made(s.freethrows_goals)], ['rebounds', (s) => total(s.rebounds)],
  ['assists', (s) => total(s.assists)], ['steals', (s) => total(s.steals)],
  ['blocks', (s) => total(s.blocks)], ['turnovers', (s) => total(s.turnovers)],
  ['personal_fouls', (s) => total(s.personal_fouls)],
];
const made = (v) => (v && num(v.total) !== null ? `${num(v.total)}/${num(v.attempts) ?? '-'}` : null);

export function normalizeGameStats(sport, blocks, homeId) {
  const defs = sport === NFL ? NFL_STATS : BASKET_STATS;
  const pick = (home) => {
    const b = blocks.find((x) => (str(x.team?.id) === homeId) === home);
    return b ? (b.statistics && !Array.isArray(b.statistics) ? b.statistics : b) : null;
  };
  const h = pick(true);
  const a = pick(false);
  if (!h || !a) return [];
  return defs.map(([key, read]) => ({ key, home: orNull(read(h)), away: orNull(read(a)) }))
    .filter((s) => s.home !== null && s.away !== null);
}

export function normalizeGameEvents(sport, rows, homeId) {
  return rows.map((e) => {
    const nfl = sport === NFL;
    const type = str(e.type).toLowerCase();
    return {
      type: nfl ? 'SCORE' : type === 'goal' ? 'GOAL' : type === 'penalty' ? 'PENALTY_TIME' : 'OTHER',
      side: str(e.team?.id) === homeId ? 'home' : 'away',
      shootout: false,
      minute: num(str(e.minute).split(':')[0]),
      extra: null,
      period: orNull(e.period ?? e.quarter),
      player: nfl ? orNull(e.player?.name) : orNull((e.players || []).join(', ')),
      playerId: null,
      assist: nfl ? null : orNull((e.assists || []).join(', ')),
      assistId: null,
      detail: orNull(nfl ? [e.type, e.comment].filter(Boolean).join(' · ') : e.comment),
      homeScore: nfl ? num(e.score?.home) : null,
      awayScore: nfl ? num(e.score?.away) : null,
    };
  });
}

export class Games {
  constructor(sport, up, config) {
    this.sport = sport;
    this.up = up;
    this.config = config;
  }

  #pack(r) {
    return { at: r.at, stale: r.stale, matches: r.data.map((x) => normalizeGame(this.sport, x)) };
  }

  async byDate(date, tz, today) {
    const params = { date, timezone: tz };
    if (date < today) return this.#pack(await this.up.get(this.sport, 'games', params, 30 * 60));
    if (date > today) return this.#pack(await this.up.get(this.sport, 'games', params, HOUR));
    const r = this.#pack(await this.up.get(this.sport, 'games', params, 5 * 60));
    const now = this.up.now() / 1000;
    const busy = r.matches.some((m) => isLive(m) || (m.status === 'SCHEDULED' && m.startTs < now + 60));
    return busy ? this.#pack(await this.up.get(this.sport, 'games', params, Math.max(30, this.config.liveTtl))) : r;
  }

  /** Bu ailede canlı filtresi ortak değil; dün ve bugünün listesinden süzülür. */
  async live(today, tz, yesterday) {
    const days = [await this.byDate(today, tz, today)];
    const now = new Date(this.up.now());
    // Gece yarısını aşan maçlar önceki günün listesinde kalır.
    const hour = Number(new Intl.DateTimeFormat('en-GB', { hour: '2-digit', hour12: false, timeZone: tz }).format(now)) % 24;
    if (hour < 8) {
      const r = await this.up.get(this.sport, 'games', { date: yesterday, timezone: tz }, Math.max(60, this.config.liveTtl))
        .catch(() => null);
      if (r) days.push(this.#pack(r));
    }
    return {
      at: days[0].at, stale: days[0].stale,
      matches: days.flatMap((d) => d.matches).filter(isLive),
    };
  }

  async detail(id) {
    let r = await this.up.get(this.sport, 'games', { id }, 10 * 60);
    if (!r.data[0]) return null;
    let match = normalizeGame(this.sport, r.data[0]);
    if (match.status !== 'FINISHED' && match.startTs * 1000 - this.up.now() < 30 * 60 * 1000) {
      r = await this.up.get(this.sport, 'games', { id }, Math.max(30, this.config.liveTtl));
      match = normalizeGame(this.sport, r.data[0]);
    }
    const started = isLive(match) || match.status === 'FINISHED';
    const ttl = match.status === 'FINISHED' ? HOUR : 60;
    const nfl = this.sport === NFL;
    const quiet = (p) => p.then((v) => v.data).catch(() => []);
    const wantStats = started && (nfl || this.sport === 'basketball');
    const wantEvents = started && (nfl || this.sport === 'hockey');
    const [stats, events] = await Promise.all([
      wantStats ? quiet(this.up.get(this.sport, 'games/statistics/teams', { id }, ttl)) : [],
      wantEvents ? quiet(this.up.get(this.sport, 'games/events', nfl ? { id } : { game: id }, ttl)) : [],
    ]);
    const venue = nfl ? r.data[0].game?.venue : null;
    return {
      at: r.at, stale: r.stale, match,
      venue: [venue?.name, venue?.city].filter(Boolean).join(', ') || orNull(typeof r.data[0].venue === 'string' ? r.data[0].venue : null),
      referee: null,
      events: normalizeGameEvents(this.sport, events, match.home.id),
      statistics: normalizeGameStats(this.sport, stats, match.home.id),
      lineups: [],
      ratings: [],
    };
  }

  async h2h(home, away) {
    const h2h = `${home}-${away}`;
    // Uç nokta spora göre `games/h2h` veya `games?h2h=` biçiminde.
    const first = this.sport === 'basketball' || this.sport === NFL ? 'games' : 'games/h2h';
    const second = first === 'games' ? 'games/h2h' : 'games';
    const r = await this.up.get(this.sport, first, { h2h }, 6 * HOUR)
      .catch((e) => (e.code === 'UPSTREAM_ERROR' ? this.up.get(this.sport, second, { h2h }, 6 * HOUR) : Promise.reject(e)));
    return this.#pack(r);
  }

  async leagues() {
    const r = await this.up.get(this.sport, 'leagues', {}, DAY);
    const today = new Date(this.up.now()).toISOString().slice(0, 10);
    const rows = r.data.map((x) => {
      const src = x.league || x;
      const seasons = x.seasons || [];
      const started = seasons.filter((s) => !s.start || s.start <= today);
      const season = seasons.find((s) => s.current) || started.at(-1) || seasons.at(-1);
      const l = {
        sport: this.sport, id: str(src.id), name: str(src.name), country: str(x.country?.name) || (this.sport === 'afl' ? 'Australia' : ''),
        logo: orNull(src.logo), flag: orNull(x.country?.flag),
        season: orNull(season?.season ?? season?.year ?? (typeof x.season === 'object' ? null : x.season)), round: null,
      };
      return { ...l, priority: leaguePriority(this.sport, l) };
    });
    // AFL her sezonu ayrı satır verir; en yenisi kalır.
    const byId = new Map();
    for (const l of rows) if (!byId.has(l.id) || Number(l.season) > Number(byId.get(l.id).season)) byId.set(l.id, l);
    return [...byId.values()];
  }

  async leagueMatches(league, season) {
    return this.#pack(await this.up.get(this.sport, 'games', { league, season }, 15 * 60));
  }

  async standings(league, season) {
    const r = await this.up.get(this.sport, 'standings', { league, season }, HOUR);
    const rows = r.data.flat(Infinity);
    const groups = new Map();
    for (const x of rows) {
      const name = this.sport === NFL
        ? [x.conference, x.division].filter(Boolean).join(' · ')
        : [x.stage, x.group?.name].filter(Boolean).join(' · ');
      if (!groups.has(name)) groups.set(name, []);
      groups.get(name).push(this.sport === NFL ? {
        rank: num(x.position) || 0, team: team(x.team),
        played: (num(x.won) || 0) + (num(x.lost) || 0) + (num(x.ties) || 0),
        win: num(x.won), draw: num(x.ties), lose: num(x.lost),
        scored: num(x.points?.for), conceded: num(x.points?.against),
        points: null, form: null, note: null,
      } : {
        rank: num(x.position) || 0, team: team(x.team), played: total(x.games?.played),
        win: total(x.games?.win), draw: total(x.games?.draw ?? x.games?.drawn), lose: total(x.games?.lose ?? x.games?.lost),
        scored: num((x.goals || (typeof x.points === 'object' ? x.points : null))?.for),
        conceded: num((x.goals || (typeof x.points === 'object' ? x.points : null))?.against),
        points: typeof (x.points ?? x.pts) === 'object' ? null : orNull(x.points ?? x.pts),
        form: orNull(x.form), note: orNull(x.description),
      });
    }
    return [...groups].map(([name, list]) => ({ name, rows: list.sort((a, b) => a.rank - b.rank) }));
  }

  async scorers() { return []; }

  async teams(league, season) {
    const r = await this.up.get(this.sport, 'teams', { league, season }, DAY);
    return r.data.map((x) => team(x.team || x));
  }

  async team(id) {
    const info = await this.up.get(this.sport, 'teams', { id }, 7 * DAY);
    const x = info.data[0];
    if (!x) return null;
    const src = x.team || x;
    // Sezon biçimi lige göre 2026 veya "2026-2027"; ikisi de denenir.
    const y = new Date(this.up.now()).getUTCFullYear();
    const early = new Date(this.up.now()).getUTCMonth() < 6;
    const seasons = this.sport === 'basketball'
      ? [early ? `${y - 1}-${y}` : `${y}-${y + 1}`, String(y)]
      : [String(early ? y - 1 : y), String(y)];
    const lists = await Promise.all([...new Set(seasons)].map((season) =>
      this.up.get(this.sport, 'games', { team: id, season }, 30 * 60).catch(() => null)));
    const good = lists.filter(Boolean);
    const byId = new Map(good.flatMap((r) => this.#pack(r).matches).map((m) => [m.id, m]));
    const all = [...byId.values()].sort((a, b) => a.startTs - b.startTs);
    const now = this.up.now() / 1000;
    return {
      at: good[0]?.at ?? info.at, stale: good.some((r) => r.stale),
      team: team(src), country: orNull((x.country || src.country)?.name), founded: num(src.founded ?? src.established),
      venue: orNull(src.arena?.name ?? src.stadium),
      recent: all.filter((m) => m.startTs <= now && m.status !== 'SCHEDULED').slice(-10).reverse(),
      upcoming: all.filter((m) => m.startTs > now && m.status === 'SCHEDULED').slice(0, 10),
      squad: [],
    };
  }

  async player() { return null; }

  async search(q) {
    const r = await this.up.get(this.sport, 'teams', { search: q }, DAY);
    return {
      teams: r.data.slice(0, 25).map((x) => ({ ...team(x.team || x), country: orNull((x.country || x.team?.country)?.name) })),
      players: [],
    };
  }
}
