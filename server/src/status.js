// Sağlayıcı kodlarını uygulamanın ortak durumlarına çevirir.
const FINISHED = new Set(['FT', 'AET', 'PEN', 'AOT', 'AP']);
const LIVE = /^(1H|2H|ET|P|LIVE|Q[1-4]|OT|S[1-5]|P[1-3]|PT|IN\d+)$/;

export function toStatus(short) {
  const c = String(short || 'NS').toUpperCase();
  if (FINISHED.has(c)) return 'FINISHED';
  if (c === 'HT' || c === 'BT' || c === 'QT') return 'BREAK';
  if (LIVE.test(c)) return 'LIVE';
  if (c === 'PST' || c === 'POST') return 'POSTPONED';
  if (c === 'CANC') return 'CANCELLED';
  if (c === 'SUSP' || c === 'INT' || c === 'INTR') return 'SUSPENDED';
  if (c === 'ABD') return 'ABANDONED';
  if (c === 'AWD' || c === 'AW' || c === 'WO') return 'AWARDED';
  return 'SCHEDULED';
}

export const isLive = (m) => m.status === 'LIVE' || m.status === 'BREAK';

export const num = (v) => {
  if (v === null || v === undefined || v === '') return null;
  const n = Number(v);
  return Number.isFinite(n) ? n : null;
};
export const str = (v) => (v === null || v === undefined ? '' : String(v));
export const orNull = (v) => (v === null || v === undefined || v === '' ? null : String(v));

export const team = (t) => ({ id: str(t?.id), name: str(t?.name) || '-', logo: orNull(t?.logo) });
