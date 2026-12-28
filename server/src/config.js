// Bütün ayarlar ortam değişkenlerinden okunur; anahtarlar koda yazılmaz.
export const SPORTS = [
  'football', 'basketball', 'tennis', 'volleyball',
  'handball', 'hockey', 'american-football', 'baseball',
  'rugby', 'afl', 'mma',
];

const int = (v, d) => (Number.isFinite(parseInt(v, 10)) ? parseInt(v, 10) : d);

export function loadConfig(env = process.env) {
  return {
    port: int(env.PORT, 8080),
    apiSportsKey: (env.API_SPORTS_KEY || '').trim(),
    tennisKey: (env.TENNIS_API_KEY || '').trim(),
    liveTtl: Math.max(10, int(env.LIVE_TTL_SECONDS, 20)),
    rateLimitPerMinute: int(env.RATE_LIMIT_PER_MINUTE, 180),
    trustProxy: env.TRUST_PROXY !== 'false',
    firebaseServiceAccount: parseServiceAccount(env.FIREBASE_SERVICE_ACCOUNT),
    notifyEverySeconds: Math.max(15, int(env.NOTIFY_EVERY_SECONDS, 30)),
    notifySports: (env.NOTIFY_SPORTS || SPORTS.join(','))
      .split(',').map((s) => s.trim()).filter((s) => SPORTS.includes(s)),
  };
}

function parseServiceAccount(raw) {
  if (!raw || !raw.trim()) return null;
  const text = raw.trim().startsWith('{')
    ? raw : Buffer.from(raw.trim(), 'base64').toString('utf8');
  try {
    const j = JSON.parse(text);
    if (!j.client_email || !j.private_key || !j.project_id) throw new Error('alanlar eksik');
    return j;
  } catch (e) {
    console.error('FIREBASE_SERVICE_ACCOUNT okunamadı:', e.message);
    return null;
  }
}

export const isConfigured = (config, sport) =>
  (sport === 'tennis' ? Boolean(config.tennisKey) : Boolean(config.apiSportsKey));
