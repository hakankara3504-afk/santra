import http from 'node:http';
import zlib from 'node:zlib';
import { SPORTS, isConfigured } from './config.js';
import { ApiError } from './errors.js';
import { Upstream } from './upstream.js';
import { Football } from './football.js';
import { Games } from './games.js';
import { Tennis } from './tennis.js';
import { Mma } from './mma.js';
import { isLive } from './status.js';

const DEFAULT_TZ = 'Europe/Istanbul';
const DAY = 24 * 3600 * 1000;

export const dayIn = (tz, ts) => new Intl.DateTimeFormat('en-CA', { timeZone: tz }).format(new Date(ts));

export function createServices(config, options = {}) {
  const up = new Upstream(config, options);
  const adapters = Object.fromEntries(SPORTS.map((s) => [s,
    s === 'football' ? new Football(up, config) : s === 'tennis' ? new Tennis(up, config) : s === 'mma' ? new Mma(up, config) : new Games(s, up, config)]));
  const live = (sport, tz = DEFAULT_TZ) => {
    const now = up.now();
    return adapters[sport].live(dayIn(tz, now), tz, dayIn(tz, now - DAY));
  };
  return { up, adapters, live };
}

export function createApp(config, options = {}) {
  const services = options.services || createServices(config, options);
  const { up, adapters, live } = services;
  const limiter = new RateLimiter(config.rateLimitPerMinute, up.now);

  async function route(url) {
    const parts = url.pathname.split('/').filter(Boolean).map(decodeURIComponent);
    const q = url.searchParams;
    if (parts[0] === 'health') return [{ ok: true }, 0];
    if (parts[0] !== 'v1') throw notFound();
    const [, what, a, b, c] = parts;

    if (what === 'meta') {
      return [{
        sports: SPORTS.map((key) => ({ key, available: isConfigured(config, key) })),
        notifications: Boolean(config.firebaseServiceAccount),
        liveSeconds: config.liveTtl,
      }, 60];
    }
    if (what === 'live-counts') {
      const counts = {};
      await Promise.all(SPORTS.filter((s) => isConfigured(config, s)).map(async (s) => {
        try { counts[s] = (await live(s, tzOf(q))).matches.length; } catch { /* o spor atlanır */ }
      }));
      return [{ counts }, 15];
    }
    if (what === 'matches') {
      const sport = sportOf(q.get('sport'));
      const tz = tzOf(q);
      const today = dayIn(tz, up.now());
      const date = q.get('date') || today;
      if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || Number.isNaN(Date.parse(date))) throw bad('Geçersiz tarih.');
      return [list(await adapters[sport].byDate(date, tz, today)), 10];
    }
    if (what === 'live') return [list(await live(sportOf(q.get('sport')), tzOf(q))), 10];
    if (what === 'leagues') return [{ leagues: await adapters[sportOf(q.get('sport'))].leagues() }, 3600];
    if (what === 'match') {
      const r = await adapters[sportOf(a)].detail(idOf(b));
      if (!r) throw notFound('Maç bulunamadı.');
      return [stamp(r), 10];
    }
    if (what === 'h2h') {
      const home = idOf(q.get('home'));
      const away = idOf(q.get('away'));
      return [h2h(await adapters[sportOf(q.get('sport'))].h2h(home, away), home, away), 600];
    }
    if (what === 'team') {
      const r = await adapters[sportOf(a)].team(idOf(b));
      if (!r) throw notFound('Takım bulunamadı.');
      return [stamp(r), 60];
    }
    if (what === 'player') {
      const r = await adapters[sportOf(a)].player(idOf(b));
      if (!r) throw notFound('Oyuncu bulunamadı.');
      return [stamp(r), 600];
    }
    if (what === 'search') return [await search(sportOf(q.get('sport')), q.get('q')), 300];
    if (what === 'league') return leagueRoute(sportOf(a), idOf(b), c);
    throw notFound();
  }

  async function leagueRoute(sport, id, section) {
    const adapter = adapters[sport];
    const league = (await adapter.leagues()).find((l) => l.id === id);
    if (!league) throw notFound('Lig bulunamadı.');
    const season = league.season;
    if (section === 'standings') return [{ league, groups: await adapter.standings(id, season) }, 300];
    if (section === 'scorers') return [{ league, scorers: await adapter.scorers(id, season) }, 600];
    if (section === 'teams') return [{ league, teams: await adapter.teams(id, season) }, 3600];
    if (section === 'matches') {
      const r = await adapter.leagueMatches(id, season);
      const now = up.now() / 1000;
      const all = [...r.matches].sort((x, y) => x.startTs - y.startTs);
      const near = all.filter((m) => Math.abs(m.startTs - now) < 45 * 86400);
      return [{ league, ...list({ ...r, matches: (near.length ? near : all.slice(-60)).slice(0, 400) }) }, 60];
    }
    throw notFound();
  }

  async function search(sport, raw) {
    // Sağlayıcı yalnızca harf, rakam ve boşluk kabul ediyor.
    const text = String(raw || '').trim().slice(0, 40);
    const ascii = text.replace(/ı/g, 'i').normalize('NFD').replace(/[\u0300-\u036f]/g, '')
      .replace(/[^a-zA-Z0-9 ]/g, ' ').replace(/\s+/g, ' ').trim();
    if (ascii.length < 3) throw bad('Arama için en az 3 harf yaz.');
    const fold = (s) => s.replace(/[ıİ]/g, 'i').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
    const needle = fold(ascii);
    const [found, leagues] = await Promise.all([
      adapters[sport].search(ascii.toLowerCase()),
      adapters[sport].leagues().catch(() => []),
    ]);
    return {
      ...found,
      leagues: leagues.filter((l) => fold(`${l.name} ${l.country}`).includes(needle))
        .sort((x, y) => (x.priority ?? 999) - (y.priority ?? 999)).slice(0, 25),
    };
  }

  return http.createServer(async (req, res) => {
    const send = (status, body, maxAge = 0) => {
      const text = Buffer.from(JSON.stringify(body));
      const headers = {
        'content-type': 'application/json; charset=utf-8',
        'cache-control': maxAge ? `public, max-age=${maxAge}` : 'no-store',
        'x-content-type-options': 'nosniff',
        vary: 'accept-encoding',
      };
      if (text.length > 1024 && /\bgzip\b/.test(req.headers['accept-encoding'] || '')) {
        res.writeHead(status, { ...headers, 'content-encoding': 'gzip' });
        res.end(zlib.gzipSync(text));
      } else {
        res.writeHead(status, headers);
        res.end(text);
      }
    };
    try {
      if (req.method !== 'GET') throw new ApiError(405, 'METHOD', 'Yalnızca GET desteklenir.');
      const url = new URL(req.url, 'http://local');
      if (url.pathname !== '/health') {
        // Vekil arkasında güvenilir adres, zincire en son eklenendir.
        const forwarded = config.trustProxy && req.headers['x-forwarded-for'];
        const ip = forwarded ? String(forwarded).split(',').at(-1).trim() : req.socket.remoteAddress;
        if (!limiter.allow(ip)) throw new ApiError(429, 'RATE_LIMIT', 'Çok fazla istek. Biraz bekle.');
      }
      const [body, maxAge] = await route(url);
      send(200, body, maxAge);
    } catch (e) {
      if (e instanceof ApiError) return send(e.status, { error: { code: e.code, message: e.message } });
      if (e instanceof URIError || e instanceof TypeError && e.code === 'ERR_INVALID_URL') {
        return send(400, { error: { code: 'BAD_REQUEST', message: 'Geçersiz adres.' } });
      }
      console.error(e);
      send(500, { error: { code: 'INTERNAL', message: 'Sunucuda beklenmeyen bir hata oluştu.' } });
    }
  });
}

class RateLimiter {
  constructor(limit, now) { this.limit = limit; this.now = now; this.hits = new Map(); this.window = 0; }

  allow(ip) {
    const w = Math.floor(this.now() / 60_000);
    if (w !== this.window) { this.window = w; this.hits.clear(); }
    const n = (this.hits.get(ip) || 0) + 1;
    this.hits.set(ip, n);
    return n <= this.limit;
  }
}

const stamp = ({ at, stale, ...rest }) => ({ updatedAt: at, stale: Boolean(stale), ...rest });
const list = (r) => ({ updatedAt: r.at, stale: Boolean(r.stale), matches: r.matches });

export function h2h(r, home, away) {
  const matches = [...r.matches].sort((a, b) => b.startTs - a.startTs);
  let homeWins = 0;
  let awayWins = 0;
  let draws = 0;
  for (const m of matches) {
    if (m.status !== 'FINISHED') continue;
    const winner = m.winner === 'home' ? m.home.id : m.winner === 'away' ? m.away.id : null;
    if (winner === home) homeWins += 1;
    else if (winner === away) awayWins += 1;
    else draws += 1;
  }
  return { homeWins, draws, awayWins, matches: matches.filter((m) => m.status === 'FINISHED' || isLive(m)).slice(0, 20) };
}

const bad = (m) => new ApiError(400, 'BAD_REQUEST', m);
const notFound = (m = 'Bulunamadı.') => new ApiError(404, 'NOT_FOUND', m);
function sportOf(v) {
  if (!SPORTS.includes(v)) throw bad('Geçersiz spor dalı.');
  return v;
}
function idOf(v) {
  if (!/^\d{1,12}$/.test(v || '')) throw bad('Geçersiz kimlik.');
  return v;
}
function tzOf(q) {
  const tz = q.get('tz') || DEFAULT_TZ;
  try { new Intl.DateTimeFormat('en', { timeZone: tz }); } catch { throw bad('Geçersiz saat dilimi.'); }
  return tz;
}
