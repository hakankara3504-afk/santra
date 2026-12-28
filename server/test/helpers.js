// Örnek yanıtlar sağlayıcı belgelerindeki alan adlarına göre kurulmuştur; takımlar kurgudur.
export const NOW = Date.parse('2026-12-27T18:00:00Z');
export const T = (iso) => Math.floor(Date.parse(iso) / 1000);

export function fixture({ id = 1, short = '1H', elapsed = 30, extra = null, home = 1, away = 0, ht = [null, null], ft = [null, null], ts = T('2026-12-27T17:30:00Z'), events, ...rest } = {}) {
  return {
    fixture: { id, referee: 'H. Kaya', timezone: 'Europe/Istanbul', date: new Date(ts * 1000).toISOString(), timestamp: ts,
      periods: { first: ts, second: null }, venue: { id: 9, name: 'Liman Stadı', city: 'Mersin' }, status: { long: 'x', short, elapsed, extra } },
    league: { id: 203, name: 'Süper Lig', country: 'Turkey', logo: 'https://m/l.png', flag: 'https://m/tr.svg', season: 2026, round: 'Regular Season - 17' },
    teams: { home: { id: 10, name: 'Kuzey', logo: 'https://m/10.png', winner: home > away }, away: { id: 20, name: 'Liman', logo: 'https://m/20.png', winner: away > home } },
    goals: { home, away },
    score: { halftime: { home: ht[0], away: ht[1] }, fulltime: { home: ft[0], away: ft[1] }, extratime: { home: null, away: null }, penalty: { home: null, away: null } },
    ...(events ? { events } : {}), ...rest,
  };
}

export const ev = (elapsed, teamId, type, detail, player, assist = [null, null], comments = null) => ({
  time: { elapsed, extra: null }, team: { id: teamId, name: 't', logo: null },
  player: { id: player[0], name: player[1] }, assist: { id: assist[0], name: assist[1] }, type, detail, comments,
});

const pl = (id, name, number, pos, grid = null) => ({ player: { id, name, number, pos, grid } });
export const full = () => fixture({
  id: 77, short: 'FT', elapsed: 90, home: 3, away: 1, ht: [1, 1], ft: [3, 1],
  events: [
    ev(12, 10, 'Goal', 'Normal Goal', [101, 'A. Bir'], [102, 'B. İki']),
    ev(40, 20, 'Goal', 'Penalty', [201, 'X. Bir']),
    ev(60, 10, 'subst', 'Substitution 1', [150, 'Y. Yedek'], [102, 'B. İki']), // sağlayıcı ters vermiş
    ev(65, 20, 'subst', 'Substitution 1', [201, 'X. Bir'], [250, 'Z. Yedek']),
    ev(70, 20, 'Card', 'Red Card', [202, 'X. İki']),
    ev(72, 10, 'Var', 'Penalty confirmed', [101, 'A. Bir']),
    ev(73, 10, 'Goal', 'Penalty', [101, 'A. Bir']),
    ev(80, 10, 'Goal', 'Own Goal', [202, 'X. İki']),
  ],
  lineups: [
    { team: { id: 10 }, coach: { id: 1, name: 'T. Hoca' }, formation: '4-3-3', startXI: [pl(101, 'A. Bir', 9, 'F', '4:1'), pl(102, 'B. İki', 10, 'M', '3:1')], substitutes: [pl(150, 'Y. Yedek', 17, 'M')] },
    { team: { id: 20 }, coach: { id: 2, name: 'U. Hoca' }, formation: '4-4-2', startXI: [pl(201, 'X. Bir', 9, 'F', '4:1'), pl(202, 'X. İki', 4, 'D', '2:1')], substitutes: [pl(250, 'Z. Yedek', 18, 'F')] },
  ],
  statistics: [
    { team: { id: 10 }, statistics: [{ type: 'Ball Possession', value: '58%' }, { type: 'Total Shots', value: 14 }, { type: 'Red Cards', value: null }] },
    { team: { id: 20 }, statistics: [{ type: 'Ball Possession', value: '42%' }, { type: 'Total Shots', value: 7 }, { type: 'Red Cards', value: 1 }] },
  ],
  players: [
    { team: { id: 10 }, players: [
      { player: { id: 101, name: 'A. Bir', photo: 'https://m/p.png' }, statistics: [{ games: { minutes: 90, number: 9, position: 'F', rating: '8.4' }, goals: { total: 2, assists: null } }] },
      { player: { id: 102, name: 'B. İki', photo: null }, statistics: [{ games: { minutes: 60, number: 10, position: 'M', rating: '7.2' }, goals: { total: null, assists: 1 } }] },
      { player: { id: 199, name: 'Oynamadı', photo: null }, statistics: [{ games: { minutes: null, number: 1, position: 'G', rating: null }, goals: {} }] }] },
    { team: { id: 20 }, players: [{ player: { id: 201, name: 'X. Bir', photo: null }, statistics: [{ games: { minutes: 65, number: 9, position: 'F', rating: '6.9' }, goals: { total: 1 } }] }] },
  ],
});

const base = (id, sport, name, country = 'Turkey') => ({
  id, date: '2026-12-27T17:00:00+00:00', time: '17:00', timestamp: T('2026-12-27T17:00:00Z'), timezone: 'UTC', stage: null, week: '12',
  league: { id: 500, name, type: 'League', season: '2026-2027', logo: 'https://m/x.png' },
  country: { id: 1, name: country, code: 'TR', flag: 'https://m/tr.svg' },
  teams: { home: { id: 1, name: 'Ev', logo: null }, away: { id: 2, name: 'Dep', logo: null } },
});
export const games = {
  basketball: () => ({ ...base(1, 'basketball', 'Super Ligi'), status: { long: '3rd', short: 'Q3', timer: '7' },
    scores: { home: { quarter_1: 20, quarter_2: 18, quarter_3: 9, quarter_4: null, over_time: null, total: 47 }, away: { quarter_1: 22, quarter_2: 15, quarter_3: 4, quarter_4: null, over_time: null, total: 41 } } }),
  volleyball: () => ({ ...base(2, 'volleyball', 'Sultanlar Ligi Women'), status: { long: 'FT', short: 'FT' }, scores: { home: 3, away: 1 },
    periods: { first: { home: 25, away: 20 }, second: { home: 20, away: 25 }, third: { home: 25, away: 18 }, fourth: { home: 25, away: 22 }, fifth: { home: null, away: null } } }),
  handball: () => ({ ...base(3, 'handball', 'Super Lig'), status: { long: 'HT', short: 'HT' }, scores: { home: 14, away: 12 },
    periods: { first: { home: 14, away: 12 }, second: { home: null, away: null } } }),
  hockey: () => ({ ...base(4, 'hockey', 'NHL', 'USA'), status: { long: 'P2', short: 'P2' }, timer: '12', scores: { home: 2, away: 1 },
    periods: { first: '1-1', second: '1-0', third: null, overtime: null, penalties: null }, events: true }),
  baseball: () => ({ ...base(5, 'baseball', 'MLB', 'USA'), status: { long: 'IN3', short: 'IN3' },
    scores: { home: { hits: 3, errors: 0, innings: { 1: 0, 2: 1, 3: 0, 4: null, extra: null }, total: 1 }, away: { hits: 5, errors: 1, innings: { 1: 2, 2: 0, 3: 0, 4: null, extra: null }, total: 2 } } }),
  rugby: () => ({ ...base(8, 'rugby', 'Six Nations', 'Europe'), status: { long: '2H', short: '2H' }, scores: { home: 17, away: 13 },
    periods: { first: { home: 10, away: 13 }, second: { home: 7, away: 0 }, overtime: { home: null, away: null } } }),
  afl: () => { const { id, country, ...g } = base(9, 'afl', ''); return { ...g, game: { id: 9 }, league: { id: 1, season: 2026 }, round: '5', status: { long: 'Q3', short: 'Q3' },
    scores: { home: { score: 61, goals: 9, behinds: 7 }, away: { score: 54, goals: 8, behinds: 6 } } }; },
  mma: () => ({ id: 10, date: '2026-12-27T17:00:00+00:00', timestamp: T('2026-12-27T17:00:00Z'), slug: 'Deneme Gecesi', category: 'Lightweight', status: { long: 'Finished', short: 'FT' },
    fighters: { first: { id: 1, name: 'A', logo: null, winner: false }, second: { id: 2, name: 'B', logo: null, winner: true } } }),
  'american-football': () => ({ game: { id: 6, stage: 'Regular Season', week: 'Week 16', date: { timezone: 'UTC', date: '2026-12-27', time: '17:00', timestamp: T('2026-12-27T17:00:00Z') }, venue: { name: 'Saha', city: 'X' }, status: { short: 'Q2', long: '2nd', timer: '04:12' } },
    league: { id: 1, name: 'NFL', season: '2026', logo: null, country: { name: 'USA', code: 'US', flag: 'https://m/us.svg' } },
    teams: { home: { id: 1, name: 'Ev', logo: null }, away: { id: 2, name: 'Dep', logo: null } },
    scores: { home: { quarter_1: 7, quarter_2: 3, quarter_3: null, quarter_4: null, overtime: null, total: 10 }, away: { quarter_1: 0, quarter_2: 7, quarter_3: null, quarter_4: null, overtime: null, total: 7 } } }),
};

export const tennis = () => ({
  event_key: '143113', event_date: '2026-12-27', event_time: '17:05', event_first_player: 'A. Raket', first_player_key: '7102', event_second_player: 'B. File', second_player_key: '12744',
  event_final_result: '1 - 0', event_game_result: '40 - 30', event_serve: 'First Player', event_winner: null, event_status: 'Set 2', event_type_type: 'Atp Singles',
  tournament_name: 'ATP Deneme', tournament_key: '4195', tournament_round: 'ATP Deneme - Quarter-finals', tournament_season: '2026', event_live: '1',
  event_first_player_logo: null, event_second_player_logo: null,
  scores: [{ score_first: '7.7', score_second: '6.4', score_set: '1' }, { score_first: '3', score_second: '2', score_set: '2' }],
  statistics: [{ player_key: '7102', stat_period: 'match', stat_name: 'Aces', stat_value: '4' }, { player_key: '12744', stat_period: 'match', stat_name: 'Aces', stat_value: '2' }],
});

export const reply = (response, { status = 200, errors = [], headers = {} } = {}) => ({
  ok: status < 400, status, headers: new Headers(headers), json: async () => ({ get: '', errors, results: response.length, response }),
});

/** `handlers`: [parça, cevap üreten işlev] listesi; ilk eşleşen kullanılır. */
export function fakeFetch(handlers) {
  const calls = [];
  const f = async (url, init) => {
    calls.push({ url: String(url), init });
    for (const [part, make] of handlers) if (String(url).includes(part)) return make(String(url));
    return reply([]);
  };
  f.calls = calls;
  return f;
}

export async function serve(app) {
  await new Promise((r) => { app.listen(0, '127.0.0.1', r); });
  const root = `http://127.0.0.1:${app.address().port}`;
  return {
    get: async (path) => { const r = await fetch(root + path); return { status: r.status, body: await r.json(), headers: r.headers }; },
    close: () => new Promise((r) => { app.closeAllConnections(); app.close(r); }),
  };
}
