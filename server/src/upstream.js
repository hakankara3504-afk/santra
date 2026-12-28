import { ApiError } from './errors.js';

const HOSTS = {
  football: 'https://v3.football.api-sports.io',
  basketball: 'https://v1.basketball.api-sports.io',
  volleyball: 'https://v1.volleyball.api-sports.io',
  handball: 'https://v1.handball.api-sports.io',
  hockey: 'https://v1.hockey.api-sports.io',
  'american-football': 'https://v1.american-football.api-sports.io',
  baseball: 'https://v1.baseball.api-sports.io',
  rugby: 'https://v1.rugby.api-sports.io',
  afl: 'https://v1.afl.api-sports.io',
  mma: 'https://v1.mma.api-sports.io',
};
const TENNIS = 'https://api.api-tennis.com/tennis/';
const MAX_ENTRIES = 1500;

/**
 * Sağlayıcıya giden tek kapı. Aynı istek aynı anda bir kez yapılır, sonuç ttl
 * boyunca saklanır, sağlayıcı hata verirse son iyi yanıt (en fazla 6 saatlik)
 * `stale` işaretiyle döner.
 */
export class Upstream {
  constructor(config, { fetchImpl = fetch, now = Date.now } = {}) {
    this.config = config;
    this.fetch = fetchImpl;
    this.now = now;
    this.cache = new Map();
    this.inflight = new Map();
    this.quota = {}; // sport -> { limit, remaining }
    this.blockedUntil = {}; // sport -> ms
  }

  age(key) {
    const hit = this.cache.get(key);
    return hit ? (this.now() - hit.at) / 1000 : Infinity;
  }

  /** @returns {Promise<{data:any, at:number, stale:boolean}>} */
  async get(sport, path, params = {}, ttl = 60) {
    const clean = Object.fromEntries(
      Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== ''),
    );
    const key = `${sport}|${path}|${new URLSearchParams(clean)}`;
    const hit = this.cache.get(key);
    if (hit && this.now() - hit.at < ttl * 1000) return { data: hit.data, at: hit.at, stale: false };
    if (this.inflight.has(key)) return this.inflight.get(key);

    const job = this.#load(sport, path, clean)
      .then((data) => {
        const at = this.now();
        this.cache.delete(key);
        this.cache.set(key, { data, at });
        while (this.cache.size > MAX_ENTRIES) this.cache.delete(this.cache.keys().next().value);
        return { data, at, stale: false };
      })
      .catch((err) => {
        if (hit && this.now() - hit.at < 6 * 3600 * 1000) return { data: hit.data, at: hit.at, stale: true };
        throw err;
      })
      .finally(() => this.inflight.delete(key));
    this.inflight.set(key, job);
    return job;
  }

  /** Günlük kotanın onda birinden azı kaldıysa arka plan işleri durur. */
  quotaLow(sport) {
    const q = this.quota[sport];
    return Boolean(q && q.limit && q.remaining < q.limit * 0.1);
  }

  async #load(sport, path, params) {
    if ((this.blockedUntil[sport] || 0) > this.now()) {
      throw new ApiError(503, 'UPSTREAM_QUOTA', 'Veri sağlayıcısının istek sınırı doldu.');
    }
    const tennis = sport === 'tennis';
    if (tennis ? !this.config.tennisKey : !this.config.apiSportsKey) {
      throw new ApiError(503, 'SPORT_NOT_CONFIGURED',
        tennis ? 'Tenis verisi için sunucuda TENNIS_API_KEY tanımlı değil.'
          : 'Sunucuda API_SPORTS_KEY tanımlı değil.');
    }
    const url = tennis
      ? `${TENNIS}?${new URLSearchParams({ method: path, ...params, APIkey: this.config.tennisKey })}`
      : `${HOSTS[sport]}/${path}?${new URLSearchParams(params)}`;

    let res;
    let body;
    try {
      res = await this.fetch(url, {
        headers: tennis ? {} : { 'x-apisports-key': this.config.apiSportsKey },
        signal: AbortSignal.timeout(12000),
      });
      body = await res.json();
    } catch (e) {
      // e.message tenis adresini (dolayısıyla anahtarı) içerebilir; dışarı verilmez.
      throw new ApiError(502, 'UPSTREAM_DOWN', 'Veri sağlayıcısına ulaşılamadı.');
    }

    const limit = Number(res.headers.get('x-ratelimit-requests-limit'));
    const remaining = res.headers.get('x-ratelimit-requests-remaining');
    if (limit && remaining !== null) this.quota[sport] = { limit, remaining: Number(remaining) };

    if (res.status === 429) {
      this.blockedUntil[sport] = this.now() + 60_000;
      throw new ApiError(503, 'UPSTREAM_QUOTA', 'Veri sağlayıcısının istek sınırı doldu.');
    }
    if (!res.ok) throw new ApiError(502, 'UPSTREAM_ERROR', 'Veri sağlayıcısı hata döndürdü.');

    if (tennis) {
      if (String(body?.success) !== '1') {
        const text = JSON.stringify(body?.result ?? body ?? '').toLowerCase();
        if (/auth|apikey|api key|invalid/.test(text)) {
          throw new ApiError(502, 'UPSTREAM_AUTH', 'Tenis veri anahtarı kabul edilmedi.');
        }
        return []; // sonuç olmayan günlerde başarı alanı gelmeyebiliyor
      }
      return body.result ?? [];
    }
    this.#checkErrors(sport, body?.errors);
    return body?.response ?? [];
  }

  #checkErrors(sport, errors) {
    const list = Array.isArray(errors) ? errors : Object.entries(errors || {});
    if (!list.length) return;
    const text = JSON.stringify(errors);
    if (/ratelimit|requests/i.test(text) && /limit/i.test(text)) {
      this.blockedUntil[sport] = this.now() + 60_000;
      throw new ApiError(503, 'UPSTREAM_QUOTA', 'Veri sağlayıcısının istek sınırı doldu.');
    }
    if (/token|key|suspended/i.test(text)) {
      throw new ApiError(502, 'UPSTREAM_AUTH', 'Veri anahtarı kabul edilmedi. Sunucudaki API_SPORTS_KEY değerini kontrol et.');
    }
    if (/plan/i.test(text)) {
      throw new ApiError(502, 'UPSTREAM_PLAN', 'Veri planı bu sezonu veya tarihi kapsamıyor. Sağlayıcıda ücretli plan gerekiyor.');
    }
    console.error(`[${sport}] sağlayıcı hatası: ${text}`);
    throw new ApiError(502, 'UPSTREAM_ERROR', 'Veri sağlayıcısı isteği reddetti.');
  }
}
