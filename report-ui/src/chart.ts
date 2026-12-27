// What all charts share: the tokens, an axis, the steps of a colour.
export const css = (name: string): string => getComputedStyle(document.documentElement).getPropertyValue(name).trim();


export const axis = (name: string, more: object = {}): object => ({
  name, nameLocation: 'middle', nameGap: 30, nameTextStyle: { color: css('--text-muted') }, axisLabel: { color: css('--text-muted') },
  axisLine: { lineStyle: { color: css('--border-strong') } }, axisTick: { show: false }, splitLine: { lineStyle: { color: css('--border') } }, ...more
});

export const legendStyle = (): object => ({ left: 0, top: 0, itemWidth: 12, itemHeight: 12, itemGap: 16, textStyle: { color: css('--text') } });

export interface Step { max?: number; label: string }
/** The step of a value: the first whose upper end holds it. */
export const stepOf = (value: number, steps: Step[]): number => {
  const i = steps.findIndex((s) => s.max === undefined || value <= s.max);
  return i < 0 ? steps.length - 1 : i;
};
/** The colours of the steps from green to red, for every map and chart. All are dark enough for white text. Fewer steps keep both ends. */
const LEVELS: Record<number, string[]> = { 2: ['ok', 'critical'], 3: ['ok', 'low', 'critical'], 4: ['ok', 'low', 'high', 'critical'] };
/** [flip] turns the scale round where a high value is the good one. */
export const stepColours = (steps: Step[], flip = false): string[] => {
  const colours = LEVELS[steps.length].map((level) => css(`--level-${level}`));
  return flip ? colours.reverse() : colours;
};
