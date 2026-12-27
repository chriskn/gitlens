/** The colour scale for a judgement: the name of a token pair (`--level-<name>`) and of the class `lv-<name>` of base.css. */
export type Level = 'critical' | 'high' | 'medium' | 'low' | 'good' | 'ok';

/** Classes of the History Risk Score, the worst first. */
const RISK: Record<string, Level> = { REFACTOR: 'high', SUPERVISE: 'medium', OK: 'low' };
export const riskLevel = (value: string): Level => RISK[value] ?? 'low';

/** The rank of a class for sorting: 0 is the worst. */
export function bandRank(value: unknown): number | undefined {
  const rank = Object.keys(RISK).indexOf(String(value ?? ''));
  return rank < 0 ? undefined : rank;
}
