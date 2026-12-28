import { isConfigured } from './config.js';
import { isLive } from './status.js';

const GOAL_SPORTS = new Set(['football', 'hockey']);
const minuteOf = (m) => (m.minute === null ? '' : `${m.minute}${m.extra ? `+${m.extra}` : ''}' `);
const score = (m) => `${m.home.name} ${m.homeScore ?? 0}-${m.awayScore ?? 0} ${m.away.name}`;

/** İki anlık görüntü arasındaki olayları bildirimlere çevirir (saf işlev). */
export function diffMatch(prev, next, events = []) {
  const out = [];
  const add = (type, title, body = '') => out.push({ type, title, body });
  const before = prev.status;
  if (before === 'SCHEDULED' && isLive(next)) add('start', 'Maç başladı', `${next.home.name} - ${next.away.name}`);

  if (GOAL_SPORTS.has(next.sport)) {
    for (const side of ['home', 'away']) {
      const was = prev[`${side}Score`] ?? 0;
      const is = next[`${side}Score`] ?? 0;
      if (is > was) {
        const last = events.filter((e) => e.side === side && ['GOAL', 'PENALTY_GOAL', 'OWN_GOAL'].includes(e.type) && !e.shootout).at(-1);
        const note = last?.type === 'OWN_GOAL' ? ' (k.k.)' : last?.type === 'PENALTY_GOAL' ? ' (pen.)' : '';
        add('goal', `GOL! ${score(next)}`, `${minuteOf(next)}${last?.player ? last.player + note : next[side].name}`.trim());
      } else if (is < was) {
        add('goal', `Gol iptal: ${score(next)}`, minuteOf(next).trim());
      }
    }
    for (const side of ['home', 'away']) {
      if (next[`${side}Reds`] > prev[`${side}Reds`]) {
        const last = events.filter((e) => e.side === side && ['RED', 'SECOND_YELLOW'].includes(e.type)).at(-1);
        add('red', `Kırmızı kart: ${next[side].name}`, `${minuteOf(next)}${last?.player || ''} · ${score(next)}`.trim());
      }
    }
    const pens = (list) => list.filter((e) => !e.shootout
      && (['PENALTY_GOAL', 'PENALTY_MISSED'].includes(e.type) || (e.type === 'VAR' && /penalty (confirmed|awarded)/i.test(e.detail || ''))));
    const now = pens(events);
    if (now.length > (prev.penalties ?? now.length)) {
      const p = now.at(-1);
      const what = p.type === 'PENALTY_MISSED' ? 'Penaltı kaçtı' : p.type === 'PENALTY_GOAL' ? 'Penaltı gol oldu' : 'Penaltı kararı';
      add('penalty', `${what}: ${next[p.side].name}`, `${minuteOf(next)}${p.player || ''} · ${score(next)}`.trim());
    }
  }
  if (next.code === 'HT' && prev.code !== 'HT') add('halftime', 'Devre arası', score(next));
  if ((isLive(prev) || before === 'SCHEDULED') && next.status === 'FINISHED') {
    const winner = next.winner === 'home' ? next.home.name : next.winner === 'away' ? next.away.name : null;
    const ht = next.periods.find((p) => p.key === 'H1');
    add('end', 'Maç bitti', `${next.home.name} - ${next.away.name}`);
    add('result', `Maç sonucu: ${score(next)}`,
      [winner ? `Kazanan: ${winner}` : 'Berabere', ht && `İY ${ht.home}-${ht.away}`].filter(Boolean).join(' · '));
  }
  return out;
}

export const countPenalties = (events) => events.filter((e) => !e.shootout
  && (['PENALTY_GOAL', 'PENALTY_MISSED'].includes(e.type) || (e.type === 'VAR' && /penalty (confirmed|awarded)/i.test(e.detail || '')))).length;

export function topicsFor(match, type) {
  const s = match.sport;
  return [`t_${s}_${match.home.id}_${type}`, `t_${s}_${match.away.id}_${type}`, `m_${s}_${match.id}_${type}`];
}

export class Notifier {
  constructor(config, services, fcm, log = console) {
    this.config = config;
    this.services = services;
    this.fcm = fcm;
    this.log = log;
    this.known = new Map(); // `${sport}:${id}` -> son görüntü
    this.timer = null;
  }

  start() {
    const loop = async () => {
      for (const sport of this.config.notifySports) {
        if (isConfigured(this.config, sport)) await this.tick(sport).catch((e) => this.log.error(`[${sport}] ${e.message}`));
      }
      this.timer = setTimeout(loop, this.config.notifyEverySeconds * 1000);
    };
    loop();
  }

  stop() { clearTimeout(this.timer); }

  async tick(sport) {
    const { up, adapters } = this.services;
    if (up.quotaLow(sport)) return 0; // kalan kota uygulamayı açan kullanıcıya bırakılır
    const tz = 'Europe/Istanbul';
    const day = (ts) => new Intl.DateTimeFormat('en-CA', { timeZone: tz }).format(new Date(ts));
    const now = up.now();
    const today = day(now);
    const list = await adapters[sport].byDate(today, tz, today);
    if (list.stale) return 0;
    const current = new Map(list.matches.map((m) => [m.id, m]));

    // Gece yarısını aşan maçlar bugünün listesinde yoktur; canlı akış ve tekil sorguyla izlenir.
    const { matches: running } = await adapters[sport].live(today, tz, day(now - 86400000));
    for (const m of running) current.set(m.id, m);
    for (const [key, prev] of this.known) {
      const [s, id] = key.split(':');
      if (s !== sport || current.has(id) || !isLive(prev)) continue;
      const d = await adapters[sport].detail(id).catch(() => null);
      if (d) current.set(id, d.match); else this.known.delete(key);
    }

    let sent = 0;
    for (const m of current.values()) {
      const key = `${sport}:${m.id}`;
      const prev = this.known.get(key);
      const changed = prev && (prev.status !== m.status || prev.code !== m.code || prev.homeScore !== m.homeScore
        || prev.awayScore !== m.awayScore || prev.homeReds !== m.homeReds || prev.awayReds !== m.awayReds);
      let events = [];
      if (sport === 'football' && isLive(m)) events = await this.#events(m.id);
      const penalties = countPenalties(events);
      if (prev && (changed || (isLive(m) && penalties > (prev.penalties ?? penalties)))) {
        for (const n of diffMatch(prev, m, events)) {
          await this.#send(m, n).then(() => { sent += 1; }).catch((e) => this.log.error(e.message));
        }
      }
      this.known.set(key, { ...m, penalties: isLive(m) ? penalties : prev?.penalties });
    }
    for (const [key, m] of this.known) {
      if (key.startsWith(`${sport}:`) && !current.has(m.id) && !isLive(m)) this.known.delete(key);
    }
    return sent;
  }

  /** Olaylar canlı futbol yanıtının içinde gelir; ek istek harcanmaz. */
  async #events(id) {
    const { up } = this.services;
    const { normalizeEvents } = await import('./football.js');
    const raw = await up.get('football', 'fixtures', { live: 'all' }, this.config.liveTtl).catch(() => null);
    const x = raw?.data.find((f) => String(f.fixture?.id) === id);
    return x ? normalizeEvents(x) : [];
  }

  #send(match, { type, title, body }) {
    return this.fcm.send({
      topics: topicsFor(match, type),
      ttl: type === 'result' || type === 'end' ? 3600 : 900,
      data: {
        type, title, body, sport: match.sport, matchId: match.id,
        homeId: match.home.id, awayId: match.away.id, ts: String(this.services.up.now()),
      },
    });
  }
}
