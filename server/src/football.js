import { leaguePriority } from './priority.js';
import { toStatus, isLive, num, str, orNull, team } from './status.js';

const S = 'football';
const HOUR = 3600;
const DAY = 24 * HOUR;

export function normalizeFixture(x) {
  const short = str(x.fixture?.status?.short);
  const status = toStatus(short);
  const ht = x.score?.halftime || {};
  const ft = x.score?.fulltime || {};
  const et = x.score?.extratime || {};
  const pen = x.score?.penalty || {};
  const goals = x.goals || {};
  const periods = [];
  if (num(ht.home) !== null && num(ht.away) !== null) {
    periods.push({ key: 'H1', home: num(ht.home), away: num(ht.away) });
    // İkinci yarı: normal süre skoru, o yoksa (2. yarı oynanırken) anlık skor.
    const end = num(ft.home) !== null ? ft : short === '2H' ? goals : null;
    if (end && num(end.home) !== null) {
      periods.push({ key: 'H2', home: num(end.home) - num(ht.home), away: num(end.away) - num(ht.away) });
    }
  }
  if (num(et.home) !== null) periods.push({ key: 'ET', home: num(et.home), away: num(et.away) });
  if (num(pen.home) !== null) periods.push({ key: 'PEN', home: num(pen.home), away: num(pen.away) });

  const league = {
    sport: S, id: str(x.league?.id), name: str(x.league?.name), country: str(x.league?.country),
    logo: orNull(x.league?.logo), flag: orNull(x.league?.flag),
    season: orNull(x.league?.season), round: orNull(x.league?.round),
  };
  const homeId = str(x.teams?.home?.id);
  const reds = (id) => (x.events || []).filter((e) => str(e.team?.id) === id && isRed(e)).length;
  return {
    sport: S,
    id: str(x.fixture?.id),
    startTs: num(x.fixture?.timestamp) || 0,
    status,
    code: short,
    minute: num(x.fixture?.status?.elapsed),
    extra: num(x.fixture?.status?.extra),
    clock: null,
    league: { ...league, priority: leaguePriority(S, league) },
    home: team(x.teams?.home),
    away: team(x.teams?.away),
    homeScore: num(goals.home),
    awayScore: num(goals.away),
    periods,
    homeReds: reds(homeId),
    awayReds: reds(str(x.teams?.away?.id)),
    winner: x.teams?.home?.winner === true ? 'home' : x.teams?.away?.winner === true ? 'away' : null,
  };
}

const isRed = (e) => /^card$/i.test(str(e.type)) && /red|second yellow/i.test(str(e.detail));

function eventType(e) {
  const type = str(e.type).toLowerCase();
  const detail = str(e.detail).toLowerCase();
  if (type === 'goal') {
    if (detail.includes('missed')) return 'PENALTY_MISSED';
    if (detail.includes('own')) return 'OWN_GOAL';
    if (detail.includes('penalty')) return 'PENALTY_GOAL';
    return 'GOAL';
  }
  if (type === 'card') {
    if (detail.includes('second yellow')) return 'SECOND_YELLOW';
    return detail.includes('red') ? 'RED' : 'YELLOW';
  }
  if (type === 'subst') return 'SUBSTITUTION';
  if (type === 'var') return 'VAR';
  return 'OTHER';
}

export function normalizeEvents(x) {
  const homeId = str(x.teams?.home?.id);
  // Sağlayıcı, değişiklikte "player" ile kimi kastettiğini tutarlı vermiyor;
  // sahada kimin olduğuna bakarak giren ve çıkanı kendimiz belirliyoruz.
  const onPitch = new Set((x.lineups || []).flatMap((l) => (l.startXI || []).map((p) => str(p.player?.id))));
  let h = 0;
  let a = 0;
  return (x.events || []).map((e) => {
    const side = str(e.team?.id) === homeId ? 'home' : 'away';
    const type = eventType(e);
    const shootout = /shootout/i.test(str(e.comments));
    let player = { id: orNull(e.player?.id), name: orNull(e.player?.name) };
    let assist = { id: orNull(e.assist?.id), name: orNull(e.assist?.name) };
    if (type === 'SUBSTITUTION') {
      if (onPitch.size && !onPitch.has(player.id) && onPitch.has(assist.id)) [player, assist] = [assist, player];
      onPitch.delete(player.id); // çıkan
      if (assist.id) onPitch.add(assist.id); // giren
    }
    const scored = ['GOAL', 'PENALTY_GOAL', 'OWN_GOAL'].includes(type) && !shootout;
    if (scored) { if (side === 'home') h += 1; else a += 1; }
    return {
      type, side, shootout,
      minute: num(e.time?.elapsed), extra: num(e.time?.extra), period: null,
      player: player.name, playerId: player.id, assist: assist.name, assistId: assist.id,
      detail: type === 'VAR' || type === 'OTHER' ? orNull(e.detail) : null,
      homeScore: scored ? h : null, awayScore: scored ? a : null,
    };
  });
}

const STAT_KEYS = {
  'Ball Possession': 'possession', 'Total Shots': 'shots', 'Shots on Goal': 'shots_on',
  'Shots off Goal': 'shots_off', 'Blocked Shots': 'shots_blocked', 'Corner Kicks': 'corners',
  Fouls: 'fouls', Offsides: 'offsides', 'Yellow Cards': 'yellow', 'Red Cards': 'red',
  'Goalkeeper Saves': 'saves', 'Total passes': 'passes', 'Passes %': 'pass_accuracy',
  expected_goals: 'xg',
};
const STAT_ORDER = Object.values(STAT_KEYS);

export function normalizeStatistics(x) {
  const homeId = str(x.teams?.home?.id);
  const out = {};
  for (const block of x.statistics || []) {
    const side = str(block.team?.id) === homeId ? 'home' : 'away';
    for (const s of block.statistics || []) {
      const key = STAT_KEYS[s.type];
      if (!key) continue;
      out[key] ??= { key, home: '0', away: '0' };
      if (s.value !== null && s.value !== undefined) out[key][side] = String(s.value);
    }
  }
  return STAT_ORDER.filter((k) => out[k]).map((k) => out[k]);
}

export function normalizeLineups(x) {
  const homeId = str(x.teams?.home?.id);
  const p = (e) => ({
    id: orNull(e.player?.id), name: str(e.player?.name), number: num(e.player?.number),
    position: orNull(e.player?.pos), grid: orNull(e.player?.grid),
  });
  return (x.lineups || []).map((l) => ({
    side: str(l.team?.id) === homeId ? 'home' : 'away',
    formation: orNull(l.formation),
    coach: orNull(l.coach?.name),
    starters: (l.startXI || []).map(p),
    substitutes: (l.substitutes || []).map(p),
  }));
}

export function normalizeRatings(x) {
  const homeId = str(x.teams?.home?.id);
  const teams = (x.players || []).map((t) => {
    const players = (t.players || []).map((p) => {
      const s = p.statistics?.[0] || {};
      return {
        id: orNull(p.player?.id), name: str(p.player?.name), photo: orNull(p.player?.photo),
        number: num(s.games?.number), position: orNull(s.games?.position),
        rating: num(s.games?.rating), minutes: num(s.games?.minutes),
        goals: num(s.goals?.total) || 0, assists: num(s.goals?.assists) || 0,
      };
    }).filter((p) => p.rating !== null).sort((a, b) => b.rating - a.rating);
    const sum = players.reduce((n, p) => n + p.rating, 0);
    return {
      side: str(t.team?.id) === homeId ? 'home' : 'away',
      average: players.length ? Math.round((sum / players.length) * 100) / 100 : null,
      players,
    };
  }).filter((t) => t.players.length);
  return teams;
}

export class Football {
  constructor(up, config) {
    this.up = up;
    this.config = config;
  }

  async live() {
    const r = await this.up.get(S, 'fixtures', { live: 'all' }, this.config.liveTtl);
    return { at: r.at, stale: r.stale, matches: r.data.map(normalizeFixture) };
  }

  async byDate(date, tz, today) {
    const ttl = date === today ? 5 * 60 : date < today ? 6 * HOUR : 30 * 60;
    const params = { date, timezone: tz };
    let day = await this.up.get(S, 'fixtures', params, ttl);
    if (Math.abs(Date.parse(date) - Date.parse(today)) > DAY * 1000) return pack(day);
    const live = await this.live().catch(() => null);
    if (!live) return pack(day);
    const liveById = new Map(live.matches.map((m) => [m.id, m]));
    let matches = day.data.map(normalizeFixture);
    // Listede canlı görünen ama canlı akıştan çıkmış maç bitmiştir: günü yenile.
    if (matches.some((m) => isLive(m) && !liveById.has(m.id))) {
      day = await this.up.get(S, 'fixtures', params, 30);
      matches = day.data.map(normalizeFixture);
    }
    return {
      at: Math.max(day.at, live.at), stale: day.stale || live.stale,
      matches: matches.map((m) => (m.status === 'FINISHED' ? m : liveById.get(m.id) || m)),
    };
  }

  async raw(id) {
    const first = await this.up.get(S, 'fixtures', { id }, 10 * 60);
    const x = first.data[0];
    if (!x) return first;
    const soon = (num(x.fixture?.timestamp) || 0) * 1000 - this.up.now() < 90 * 60 * 1000;
    const status = toStatus(x.fixture?.status?.short);
    if (status === 'FINISHED' || !soon) return first;
    return this.up.get(S, 'fixtures', { id }, Math.max(30, this.config.liveTtl));
  }

  async detail(id) {
    const r = await this.raw(id);
    const x = r.data[0];
    if (!x) return null;
    return {
      at: r.at, stale: r.stale,
      match: normalizeFixture(x),
      venue: [x.fixture?.venue?.name, x.fixture?.venue?.city].filter(Boolean).join(', ') || null,
      referee: orNull(x.fixture?.referee),
      events: normalizeEvents(x),
      statistics: normalizeStatistics(x),
      lineups: normalizeLineups(x),
      ratings: normalizeRatings(x),
    };
  }

  async h2h(home, away) {
    return pack(await this.up.get(S, 'fixtures/headtohead', { h2h: `${home}-${away}`, last: 20 }, 6 * HOUR));
  }

  async leagues() {
    const r = await this.up.get(S, 'leagues', { current: 'true' }, DAY);
    return r.data.map((x) => {
      const season = (x.seasons || []).find((s) => s.current) || (x.seasons || []).at(-1);
      const l = {
        sport: S, id: str(x.league?.id), name: str(x.league?.name), country: str(x.country?.name),
        logo: orNull(x.league?.logo), flag: orNull(x.country?.flag), season: orNull(season?.year), round: null,
      };
      return { ...l, priority: leaguePriority(S, l) };
    });
  }

  async leagueMatches(league, season) {
    return pack(await this.up.get(S, 'fixtures', { league, season }, 15 * 60));
  }

  async standings(league, season) {
    const r = await this.up.get(S, 'standings', { league, season }, HOUR);
    const tables = r.data[0]?.league?.standings || [];
    return tables.map((rows) => ({
      name: str(rows[0]?.group),
      rows: rows.map((x) => ({
        rank: num(x.rank) || 0, team: team(x.team), played: num(x.all?.played),
        win: num(x.all?.win), draw: num(x.all?.draw), lose: num(x.all?.lose),
        scored: num(x.all?.goals?.for), conceded: num(x.all?.goals?.against),
        points: orNull(x.points), form: orNull(x.form), note: orNull(x.description),
      })),
    }));
  }

  async scorers(league, season) {
    const r = await this.up.get(S, 'players/topscorers', { league, season }, 6 * HOUR);
    return r.data.map((x) => {
      const s = x.statistics?.[0] || {};
      return {
        id: str(x.player?.id), name: str(x.player?.name), photo: orNull(x.player?.photo), team: team(s.team),
        goals: num(s.goals?.total) || 0, assists: num(s.goals?.assists) || 0,
        penalties: num(s.penalty?.scored) || 0, played: num(s.games?.appearences) || 0,
      };
    });
  }

  async teams(league, season) {
    const r = await this.up.get(S, 'teams', { league, season }, DAY);
    return r.data.map((x) => team(x.team));
  }

  async team(id) {
    const [info, last, next, squad] = await Promise.all([
      this.up.get(S, 'teams', { id }, 7 * DAY),
      this.up.get(S, 'fixtures', { team: id, last: 10 }, 15 * 60),
      this.up.get(S, 'fixtures', { team: id, next: 10 }, HOUR),
      this.up.get(S, 'players/squads', { team: id }, DAY).catch(() => ({ data: [] })),
    ]);
    const x = info.data[0];
    if (!x) return null;
    return {
      at: last.at, stale: last.stale,
      team: team(x.team), country: orNull(x.team?.country), founded: num(x.team?.founded),
      venue: [x.venue?.name, x.venue?.city].filter(Boolean).join(', ') || null,
      recent: last.data.map(normalizeFixture).sort((a, b) => b.startTs - a.startTs),
      upcoming: next.data.map(normalizeFixture).sort((a, b) => a.startTs - b.startTs),
      squad: (squad.data[0]?.players || []).map((p) => ({
        id: str(p.id), name: str(p.name), photo: orNull(p.photo), number: num(p.number),
        position: orNull(p.position), age: num(p.age),
      })),
    };
  }

  async player(id) {
    // Avrupa sezonu ağustosta başlar; yılın ilk yarısında geçerli sezon bir önceki yıldır.
    const d = new Date(this.up.now());
    const year = d.getUTCMonth() >= 6 ? d.getUTCFullYear() : d.getUTCFullYear() - 1;
    let r = await this.up.get(S, 'players', { id, season: year }, 6 * HOUR);
    if (!r.data.length) r = await this.up.get(S, 'players', { id, season: year - 1 }, DAY);
    const x = r.data[0];
    if (!x) return null;
    return {
      at: r.at, stale: r.stale,
      id: str(x.player?.id), name: str(x.player?.name), photo: orNull(x.player?.photo),
      nationality: orNull(x.player?.nationality), age: num(x.player?.age),
      height: orNull(x.player?.height), weight: orNull(x.player?.weight),
      position: orNull(x.statistics?.[0]?.games?.position),
      seasons: (x.statistics || []).filter((s) => num(s.games?.appearences)).map((s) => ({
        league: str(s.league?.name), season: str(s.league?.season), team: team(s.team),
        played: num(s.games?.appearences) || 0, goals: num(s.goals?.total) || 0,
        assists: num(s.goals?.assists) || 0, yellow: num(s.cards?.yellow) || 0,
        red: (num(s.cards?.red) || 0) + (num(s.cards?.yellowred) || 0), rating: num(s.games?.rating),
      })),
    };
  }

  async search(q) {
    const [teams, players] = await Promise.all([
      this.up.get(S, 'teams', { search: q }, DAY),
      q.length >= 4
        ? this.up.get(S, 'players/profiles', { search: q }, DAY).catch(() => ({ data: [] }))
        : { data: [] },
    ]);
    return {
      teams: teams.data.slice(0, 25).map((x) => ({ ...team(x.team), country: orNull(x.team?.country) })),
      players: players.data.slice(0, 25).map((x) => ({
        id: str(x.player?.id), name: str(x.player?.name), photo: orNull(x.player?.photo),
        country: orNull(x.player?.nationality),
      })),
    };
  }
}

const pack = (r) => ({ at: r.at, stale: r.stale, matches: r.data.map(normalizeFixture) });
