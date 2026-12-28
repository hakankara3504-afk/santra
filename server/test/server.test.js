import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import { createApp, createServices } from '../src/app.js';
import { loadConfig } from '../src/config.js';
import { Notifier, diffMatch } from '../src/notifier.js';
import { Fcm } from '../src/fcm.js';
import { normalizeFixture } from '../src/football.js';
import { NOW, T, fixture, full, ev, games, tennis, reply, fakeFetch, serve } from './helpers.js';

const config = (over = {}) => loadConfig({ API_SPORTS_KEY: 'gizli-anahtar', TENNIS_API_KEY: 'gizli-tenis', ...over });
const leagues = () => reply([{ league: { id: 203, name: 'Süper Lig', type: 'League', logo: 'l' }, country: { name: 'Turkey', code: 'TR', flag: 'f' }, seasons: [{ year: 2025, current: false }, { year: 2026, current: true }] }]);
const run = async (fetchImpl, cfg, fn, now = () => NOW) => {
  const s = await serve(createApp(cfg, { fetchImpl, now }));
  try { await fn(s); } finally { await s.close(); }
};

test('gün listesi canlı akışla birleşir, anahtar yanıta sızmaz', async () => {
  const f = fakeFetch([
    ['live=all', () => reply([fixture({ id: 1, home: 2, away: 1, elapsed: 44 })])],
    ['date=2026-12-27', () => reply([fixture({ id: 1, short: 'NS', home: null, away: null }), fixture({ id: 2, short: 'NS', home: null, away: null, ts: T('2026-12-27T20:00:00Z') })])],
  ]);
  await run(f, config(), async (s) => {
    const r = await s.get('/v1/matches?sport=football');
    assert.equal(r.status, 200);
    assert.deepEqual([r.body.matches[0].homeScore, r.body.matches[0].status, r.body.matches[1].status], [2, 'LIVE', 'SCHEDULED']);
    assert.ok(!JSON.stringify(r.body).includes('gizli'));
    assert.equal(f.calls[0].init.headers['x-apisports-key'], 'gizli-anahtar');
    await s.get('/v1/matches?sport=football');
    assert.equal(f.calls.length, 2, 'ikinci istek önbellekten gelmeli');
  });
});

test('aynı anda gelen istekler sağlayıcıya bir kez gider', async () => {
  const f = fakeFetch([['live=all', async () => { await new Promise((r) => { setTimeout(r, 30); }); return reply([fixture()]); }]]);
  await run(f, config(), async (s) => {
    await Promise.all(Array.from({ length: 10 }, () => s.get('/v1/live?sport=football')));
    assert.equal(f.calls.length, 1);
  });
});

test('sağlayıcı düşerse son veri stale işaretiyle döner', async () => {
  let ok = true;
  let now = NOW;
  const f = fakeFetch([['live=all', () => { if (!ok) throw new Error('ağ'); return reply([fixture()]); }]]);
  await run(f, config(), async (s) => {
    await s.get('/v1/live?sport=football');
    ok = false; now += 60_000;
    const r = await s.get('/v1/live?sport=football');
    assert.deepEqual([r.status, r.body.stale, r.body.matches.length, r.body.updatedAt], [200, true, 1, NOW]);
  }, () => now);
});

test('anahtar yok, plan, kota ve anahtar hataları ayrışır', async () => {
  await run(fakeFetch([]), config({ API_SPORTS_KEY: '' }), async (s) => {
    const r = await s.get('/v1/matches?sport=football');
    assert.deepEqual([r.status, r.body.error.code], [503, 'SPORT_NOT_CONFIGURED']);
  });
  for (const [errors, code] of [[{ plan: 'Free plans do not have access to this season' }, 'UPSTREAM_PLAN'], [{ token: 'Error/Missing application key' }, 'UPSTREAM_AUTH'], [{ requests: 'You have reached the request limit for the day' }, 'UPSTREAM_QUOTA']]) {
    await run(fakeFetch([['', () => reply([], { errors })]]), config(), async (s) => {
      assert.equal((await s.get('/v1/live?sport=football')).body.error.code, code);
    });
  }
});

test('hatalı girdiler 400/404, tanınmayan yöntem 405', async () => {
  await run(fakeFetch([]), config(), async (s) => {
    for (const p of ['/v1/matches?sport=satranc', '/v1/matches?sport=football&date=2026-13-45', '/v1/matches?sport=football&tz=Mars/X', '/v1/match/football/abc', '/v1/search?sport=football&q=a', '/v1/match/football/%E0%A4%A']) {
      assert.equal((await s.get(p)).status, 400, p);
    }
    assert.equal((await s.get('/v1/match/football/5')).status, 404);
    assert.equal((await s.get('/yok')).status, 404);
    assert.equal((await s.get('/health')).status, 200);
  });
});

test('istek sınırı', async () => {
  await run(fakeFetch([]), config({ RATE_LIMIT_PER_MINUTE: '3' }), async (s) => {
    const codes = [];
    for (let i = 0; i < 5; i += 1) codes.push((await s.get('/v1/meta')).status);
    assert.deepEqual(codes, [200, 200, 200, 429, 429]);
  });
});

test('her sporda liste ve detay yanıt verir', async () => {
  const f = fakeFetch([
    ['statistics/teams', () => reply([{ team: { id: 1 }, field_goals: { total: 20, attempts: 41 }, rebounds: { total: 30 } }, { team: { id: 2 }, field_goals: { total: 18, attempts: 44 }, rebounds: { total: 22 } }])],
    ['api-tennis', () => ({ ok: true, status: 200, headers: new Headers(), json: async () => ({ success: 1, result: [tennis()] }) })],
    ...Object.keys(games).filter((k) => k !== 'football').map((k) => [`v1.${k}.`, (u) => reply(/\/(games|fights)\?/.test(u) ? [games[k]()] : [])]),
    ['v3.football', () => reply([full()])],
  ]);
  const ids = { football: 77, basketball: 1, volleyball: 2, handball: 3, hockey: 4, baseball: 5, 'american-football': 6, tennis: 143113, rugby: 8, afl: 9, mma: 10 };
  await run(f, config(), async (s) => {
    for (const [sport, id] of Object.entries(ids)) {
      const l = await s.get(`/v1/matches?sport=${sport}`);
      assert.equal(l.status, 200, sport);
      assert.ok(l.body.matches.length, sport);
      const d = await s.get(`/v1/match/${sport}/${id}`);
      assert.equal(d.status, 200, sport);
      assert.equal(d.body.match.id, String(id));
    }
    const c = await s.get('/v1/live-counts');
    assert.equal(Object.keys(c.body.counts).length, 11);
    assert.equal((await s.get('/v1/match/basketball/1')).body.statistics[0].home, '20/41');
  });
});

test('lig, puan durumu, gol krallığı, takım, oyuncu, arama', async () => {
  const f = fakeFetch([
    ['/leagues', leagues],
    ['/standings', () => reply([{ league: { standings: [[{ rank: 1, team: { id: 10, name: 'Kuzey', logo: null }, points: 40, group: 'Süper Lig', form: 'WWDLW', description: 'Champions League', all: { played: 17, win: 12, draw: 4, lose: 1, goals: { for: 35, against: 11 } } }]] } }])],
    ['/players/topscorers', () => reply([{ player: { id: 101, name: 'A. Bir', photo: null }, statistics: [{ team: { id: 10, name: 'Kuzey', logo: null }, games: { appearences: 17 }, goals: { total: 14, assists: 3 }, penalty: { scored: 2 } }] }])],
    ['/players/squads', () => reply([{ team: { id: 10 }, players: [{ id: 101, name: 'A. Bir', age: 25, number: 9, position: 'Attacker', photo: null }] }])],
    ['/players/profiles', () => reply([{ player: { id: 101, name: 'A. Bir', photo: null, nationality: 'Turkey' } }])],
    ['/players?', () => reply([{ player: { id: 101, name: 'A. Bir', photo: null, nationality: 'Turkey', age: 25, height: '180 cm', weight: '75 kg' }, statistics: [{ team: { id: 10, name: 'Kuzey', logo: null }, league: { name: 'Süper Lig', season: 2026 }, games: { appearences: 17, position: 'Attacker', rating: '7.512' }, goals: { total: 14, assists: 3 }, cards: { yellow: 2, red: 0, yellowred: 0 } }] }])],
    ['/teams', () => reply([{ team: { id: 10, name: 'Kuzey', country: 'Turkey', founded: 1923, logo: null }, venue: { name: 'Liman Stadı', city: 'Mersin' } }])],
    ['/headtohead', () => reply([full(), fixture({ id: 78, short: 'FT', home: 1, away: 1 })])],
    ['/fixtures', () => reply([full()])],
  ]);
  await run(f, config(), async (s) => {
    const st = await s.get('/v1/league/football/203/standings');
    assert.equal(st.body.groups[0].rows[0].points, '40');
    assert.ok(f.calls.some((c) => c.url.includes('/standings') && c.url.includes('season=2026')), 'güncel sezon kullanılmalı');
    assert.equal((await s.get('/v1/league/football/203/scorers')).body.scorers[0].goals, 14);
    assert.equal((await s.get('/v1/league/football/203/teams')).body.teams[0].name, 'Kuzey');
    assert.equal((await s.get('/v1/league/football/203/matches')).body.matches.length, 1);
    assert.equal((await s.get('/v1/team/football/10')).body.squad[0].number, 9);
    assert.equal((await s.get('/v1/player/football/101')).body.seasons[0].goals, 14);
    const h = await s.get('/v1/h2h?sport=football&home=10&away=20');
    assert.deepEqual([h.body.homeWins, h.body.draws, h.body.awayWins], [1, 1, 0]);
    const q = await s.get(`/v1/search?sport=football&q=${encodeURIComponent('süper')}`);
    assert.equal(q.body.leagues[0].id, '203');
  });
});

test('bildirim farkları', () => {
  const m = (o) => normalizeFixture(fixture(o));
  const types = (a, b, e) => diffMatch(a, b, e).map((x) => x.type);
  assert.deepEqual(types(m({ short: 'NS', home: null, away: null }), m({ home: 0, away: 0, elapsed: 1 })), ['start']);
  assert.deepEqual(types(m({}), m({})), []);
  const goal = diffMatch(m({}), m({ home: 2, elapsed: 33 }), [{ type: 'GOAL', side: 'home', player: 'A. Bir' }]);
  assert.deepEqual([goal[0].title, goal[0].body], ['GOL! Kuzey 2-0 Liman', "33' A. Bir"]);
  assert.match(diffMatch(m({}), m({ home: 0 }))[0].title, /Gol iptal/);
  assert.deepEqual(types(m({}), m({ short: 'HT', ht: [1, 0] })), ['halftime']);
  assert.deepEqual(types(m({ short: '2H', ht: [1, 0] }), m({ short: 'FT', ht: [1, 0], ft: [1, 0] })), ['end', 'result']);
  assert.deepEqual(types(m({}), m({ events: [ev(31, 20, 'Card', 'Red Card', [9, 'X'])] })), ['red']);
});

test('bildirim döngüsü: ilk turda susar, sonra gol ve bitişi bir kez gönderir', async () => {
  let now = NOW;
  let step = 0;
  const live = [
    [fixture({ id: 5 })],
    [fixture({ id: 5, home: 2, elapsed: 50, short: '2H', ht: [1, 0], events: [ev(50, 10, 'Goal', 'Penalty', [101, 'A. Bir'])] })],
    [],
  ];
  const f = fakeFetch([
    ['live=all', () => reply(live[step])],
    ['date=', () => reply([step < 2 ? fixture({ id: 5 }) : fixture({ id: 5, short: 'FT', home: 2, ht: [1, 0], ft: [2, 0] })])],
  ]);
  const cfg = config();
  const services = createServices(cfg, { fetchImpl: f, now: () => now });
  const sent = [];
  const n = new Notifier(cfg, services, { send: async (x) => sent.push(x) });
  await n.tick('football');
  assert.equal(sent.length, 0);
  step = 1; now += 60_000; await n.tick('football');
  assert.deepEqual(sent.map((x) => x.data.type), ['goal', 'penalty']);
  assert.deepEqual(sent[0].topics, ['t_football_10_goal', 't_football_20_goal', 'm_football_5_goal']);
  now += 60_000; await n.tick('football');
  assert.equal(sent.length, 2, 'aynı gol tekrar gönderilmemeli');
  step = 2; now += 60_000; await n.tick('football');
  assert.deepEqual(sent.slice(2).map((x) => x.data.type), ['end', 'result']);
  now += 60_000; await n.tick('football');
  assert.equal(sent.length, 4);
});

test('FCM: imzalı jeton, tek koşul, jeton yeniden kullanılır', async () => {
  const { privateKey, publicKey } = crypto.generateKeyPairSync('rsa', { modulusLength: 2048 });
  const calls = [];
  const f = async (url, init) => {
    calls.push({ url, init });
    return { ok: true, status: 200, json: async () => ({ access_token: 'jeton', expires_in: 3600 }) };
  };
  const fcm = new Fcm({ client_email: 'a@b', project_id: 'proje', private_key: privateKey.export({ type: 'pkcs8', format: 'pem' }) }, f);
  await fcm.send({ topics: ['a', 'b'], data: { type: 'goal' } });
  await fcm.send({ topics: ['c'], data: {} });
  assert.equal(calls.filter((c) => c.url.includes('oauth2')).length, 1);
  const [h, p, sig] = calls[0].init.body.get('assertion').split('.');
  assert.ok(crypto.createVerify('RSA-SHA256').update(`${h}.${p}`).verify(publicKey, sig, 'base64url'));
  assert.equal(JSON.parse(calls[1].init.body).message.condition, "'a' in topics || 'b' in topics");
});
