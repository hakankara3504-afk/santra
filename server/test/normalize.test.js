import test from 'node:test';
import assert from 'node:assert/strict';
import { normalizeFixture, normalizeEvents, normalizeStatistics, normalizeRatings, normalizeLineups } from '../src/football.js';
import { normalizeGame } from '../src/games.js';
import { normalizeTennis } from '../src/tennis.js';
import { normalizeFight } from '../src/mma.js';
import { toStatus } from '../src/status.js';
import { leaguePriority } from '../src/priority.js';
import { fixture, full, games, tennis, ev } from './helpers.js';

test('durum kodları', () => {
  const want = { NS: 'SCHEDULED', TBD: 'SCHEDULED', '1H': 'LIVE', HT: 'BREAK', '2H': 'LIVE', ET: 'LIVE', P: 'LIVE', FT: 'FINISHED', AET: 'FINISHED', PEN: 'FINISHED',
    PST: 'POSTPONED', POST: 'POSTPONED', CANC: 'CANCELLED', ABD: 'ABANDONED', SUSP: 'SUSPENDED', WO: 'AWARDED', Q4: 'LIVE', S5: 'LIVE', P3: 'LIVE', IN9: 'LIVE', AOT: 'FINISHED', AP: 'FINISHED' };
  for (const [k, v] of Object.entries(want)) assert.equal(toStatus(k), v, k);
});

test('futbol: ikinci yarı skoru canlıda ve bitince doğru', () => {
  const live = normalizeFixture(fixture({ short: '2H', elapsed: 90, extra: 4, home: 3, away: 1, ht: [1, 1] }));
  assert.deepEqual(live.periods, [{ key: 'H1', home: 1, away: 1 }, { key: 'H2', home: 2, away: 0 }]);
  assert.equal(live.extra, 4);
  const done = normalizeFixture(full());
  assert.deepEqual(done.periods.at(-1), { key: 'H2', home: 2, away: 0 });
  assert.equal(done.winner, 'home');
  assert.equal(done.awayReds, 1);
  assert.equal(done.league.priority, 1);
});

test('futbol: başlamamış maçta skor uydurulmaz', () => {
  const m = normalizeFixture(fixture({ short: 'NS', elapsed: null, home: null, away: null }));
  assert.equal(m.homeScore, null);
  assert.deepEqual(m.periods, []);
});

test('futbol: olaylar, değişiklikte giren/çıkan ve ara skor', () => {
  const e = normalizeEvents(full());
  assert.deepEqual(e.map((x) => x.type), ['GOAL', 'PENALTY_GOAL', 'SUBSTITUTION', 'SUBSTITUTION', 'RED', 'VAR', 'PENALTY_GOAL', 'OWN_GOAL']);
  assert.deepEqual([e[2].player, e[2].assist], ['B. İki', 'Y. Yedek']);
  assert.deepEqual([e[3].player, e[3].assist], ['X. Bir', 'Z. Yedek']);
  assert.deepEqual([e[7].homeScore, e[7].awayScore], [3, 1]);
  assert.equal(e[5].detail, 'Penalty confirmed');
});

test('futbol: seri penaltılar skora eklenmez', () => {
  const e = normalizeEvents(fixture({ events: [ev(120, 10, 'Goal', 'Penalty', [1, 'P'], [null, null], 'Penalty Shootout')] }));
  assert.equal(e[0].shootout, true);
  assert.equal(e[0].homeScore, null);
});

test('futbol: istatistik, kadro ve puanlar', () => {
  const s = normalizeStatistics(full());
  assert.deepEqual(s, [{ key: 'possession', home: '58%', away: '42%' }, { key: 'shots', home: '14', away: '7' }, { key: 'red', home: '0', away: '1' }]);
  const r = normalizeRatings(full());
  assert.equal(r[0].players[0].name, 'A. Bir');
  assert.equal(r[0].average, 7.8);
  assert.equal(r[0].players.length, 2);
  assert.equal(normalizeLineups(full())[1].formation, '4-4-2');
});

test('diğer sporlar: skor, periyot, saat', () => {
  const b = normalizeGame('basketball', games.basketball());
  assert.deepEqual([b.homeScore, b.awayScore, b.clock, b.periods.length], [47, 41, '7', 3]);
  const v = normalizeGame('volleyball', games.volleyball());
  assert.deepEqual([v.homeScore, v.awayScore, v.periods.length, v.winner], [3, 1, 4, 'home']);
  const h = normalizeGame('hockey', games.hockey());
  assert.deepEqual(h.periods, [{ key: 'P1', home: 1, away: 1 }, { key: 'P2', home: 1, away: 0 }]);
  const bb = normalizeGame('baseball', games.baseball());
  assert.deepEqual([bb.homeScore, bb.awayScore, bb.periods.length, bb.status], [1, 2, 3, 'LIVE']);
  const n = normalizeGame('american-football', games['american-football']());
  assert.deepEqual([n.id, n.homeScore, n.clock, n.league.round, n.status], ['6', 10, '04:12', 'Week 16', 'LIVE']);
  const hb = normalizeGame('handball', games.handball());
  assert.deepEqual([hb.status, hb.periods], ['BREAK', [{ key: 'H1', home: 14, away: 12 }]]);
});

test('tenis: set, oyun puanı, tiebreak', () => {
  const m = normalizeTennis(tennis());
  assert.deepEqual([m.status, m.code, m.homeScore, m.awayScore, m.clock], ['LIVE', 'S2', 1, 0, '40-30']);
  assert.deepEqual(m.periods[0], { key: 'S1', home: 7, away: 6 });
  assert.equal(m.league.round, 'Quarter-finals');
  assert.equal(m.startTs, Date.parse('2026-12-27T17:05:00Z') / 1000);
});

test('lig önceliği: istenen ligler, Türkiye önce', () => {
  const f = (id, name, country) => leaguePriority('football', { id: String(id), name, country });
  assert.deepEqual([f(203, 'Süper Lig', 'Turkey'), f(204, '1. Lig', 'Turkey'), f(205, '2. Lig', 'Turkey'), f(552, '3. Lig - Group 1', 'Turkey'), f(206, 'Cup', 'Turkey')], [1, 2, 3, 4, 5]);
  for (const id of [39, 140, 78, 135, 61, 2, 3, 848, 1, 4, 9]) assert.ok(f(id, 'x', 'y'));
  assert.equal(f(999, 'U19 Süper Lig', 'Turkey'), null);
  assert.equal(f(999, 'Süper Lig', 'Azerbaijan'), null);
});

test('ragbi, AFL ve MMA', () => {
  const r = normalizeGame('rugby', games.rugby());
  assert.deepEqual([r.homeScore, r.awayScore, r.periods.length, r.status], [17, 13, 2, 'LIVE']);
  const a = normalizeGame('afl', games.afl());
  assert.deepEqual([a.id, a.homeScore, a.awayScore, a.league.name, a.league.priority], ['9', 61, 54, 'AFL', 5]);
  const m = normalizeFight(games.mma());
  assert.deepEqual([m.status, m.winner, m.homeScore], ['FINISHED', 'away', null]);
  assert.equal(normalizeFight({ ...games.mma(), status: { short: 'WO' } }).status, 'SCHEDULED');
});
