// Uygulamanın varsayılan lig sırası. Küçük sayı önce gelir; listede olmayan lig null döner.
const FOOTBALL_IDS = {
  39: 10, 140: 11, 78: 12, 135: 13, 61: 14, // PL, La Liga, Bundesliga, Serie A, Ligue 1
  2: 20, 3: 21, 848: 22, // UEFA Şampiyonlar, Avrupa, Konferans
  1: 30, 4: 31, 9: 32, // Dünya Kupası, EURO, Copa America
};

const fold = (s) => String(s || '').toLowerCase()
  .replace(/ı/g, 'i').normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const isTurkey = (c) => /^(turkey|turkiye)$/.test(fold(c));
const isYouthOrWomen = (n) => /\b(u1\d|u2\d|women|kadin|reserve|youth|w)\b/.test(fold(n));

export function leaguePriority(sport, league) {
  const name = fold(league.name);
  if (sport === 'football') {
    const known = FOOTBALL_IDS[league.id];
    if (known) return known;
    if (!isTurkey(league.country) || isYouthOrWomen(name)) return null;
    if (/^super lig/.test(name)) return 1;
    if (/^(tff )?1\. ?lig/.test(name)) return 2;
    if (/^(tff )?2\. ?lig/.test(name)) return 3;
    if (/^(tff )?3\. ?lig/.test(name)) return 4;
    if (/^(cup|turkiye kupasi|turkish cup)$/.test(name)) return 5;
    return null;
  }
  if (isTurkey(league.country) && !isYouthOrWomen(name)) return /cup|kupa/.test(name) ? 3 : 1;
  if (sport === 'volleyball' && isTurkey(league.country) && /\b(women|kadin|w)\b/.test(name)) return 2;
  const rules = {
    basketball: [[/^nba$/, 5], [/^euroleague$/, 6], [/^eurocup$/, 7], [/^champions league$/, 8]],
    volleyball: [[/^champions league/, 5], [/nations league|world championship/, 6]],
    handball: [[/^champions league/, 5], [/world championship|european championship/, 6]],
    hockey: [[/^nhl$/, 5], [/^khl$/, 6], [/^champions league$/, 7]],
    'american-football': [[/^nfl$/, 5], [/^ncaa/, 6]],
    rugby: [[/^six nations/, 5], [/world cup/, 6], [/^rugby championship/, 7], [/^top 14/, 8], [/^premiership/, 9], [/united rugby/, 10]],
    afl: [[/^afl/, 5]],
    baseball: [[/^mlb$/, 5], [/^npb$/, 6], [/^kbo$/, 7]],
    tennis: [[/australian open|french open|roland garros|wimbledon|us open/, 5], [/^atp/, 8], [/^wta/, 9]],
  }[sport] || [];
  const rule = rules.find(([re]) => re.test(name));
  return rule ? rule[1] : null;
}
