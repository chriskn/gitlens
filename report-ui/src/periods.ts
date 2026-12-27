// Weeks and months of ISO dates, in UTC so that no clock change moves a day.
export type Unit = 'week' | 'month' | 'quarter';
const iso = (t: Date): string => t.toISOString().slice(0, 10);

/** The Monday of the week, the month as `2020-03`, or the quarter as `2020 Q1`. */
export function periodOf(date: string, unit: Unit): string {
  if (unit === 'month') return date.slice(0, 7);
  if (unit === 'quarter') return `${date.slice(0, 4)} Q${Math.ceil(Number(date.slice(5, 7)) / 3)}`;
  const t = new Date(`${date}T00:00:00Z`);
  t.setUTCDate(t.getUTCDate() - ((t.getUTCDay() + 6) % 7));
  return iso(t);
}

/** Every period from the first to the last date, also those without a commit. */
export function periodsBetween(from: string, to: string, unit: Unit): string[] {
  const out: string[] = [];
  const t = new Date(`${unit === 'week' ? periodOf(from, 'week') : `${from.slice(0, 7)}-01`}T00:00:00Z`);
  const end = periodOf(to, unit);
  for (;;) {
    const p = periodOf(iso(t), unit);
    if (out[out.length - 1] !== p) out.push(p);
    if (p >= end) return out;
    if (unit === 'week') t.setUTCDate(t.getUTCDate() + 7);
    else t.setUTCMonth(t.getUTCMonth() + 1);
  }
}
