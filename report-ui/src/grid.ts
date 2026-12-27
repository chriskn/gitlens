import type { ColDef, ICellRendererParams } from 'ag-grid-community';
import { ENUM_FILTER, REGEX_FILTER } from './filters';
import { legendFiles, words } from './labels';
import type { Row } from './data/loader';
import { compareCells, fillWidth, formatCell, isEmpty, listedValues, relativeName, rootPackage, widthOf } from './cells';
import { riskLevel } from './levels';

export interface ColumnOptions {
  /** The data file of the rows: its legend gives the header and its tooltip. */
  file: string;
  /** Columns that show a link: key -> the address for a row, undefined for none. An address with a scheme opens a new tab. */
  href?: Record<string, (row: Row) => string | undefined>;
  /** Columns that start hidden; the Columns menu of the grid shows them. */
  hide?: string[];
  /** The column that takes the room the others leave (default: the first name column). */
  labels?: Record<string, string>;
  /** Sorts the table by this column at the start, the largest value first ("+key": the smallest first). */
  sort?: string;
}

/** Names of classes, packages and people: monospace, the tooltip has the whole name. */
const NAME_COLUMNS = new Set(['package', 'class', 'source', 'target', 'scopeName', 'filePath', 'commitSha', 'author', 'authorA', 'authorB', 'fileOwner', 'mainAuthorByCommits', 'doaMainAuthor', 'doaAuthors', 'issueKey', 'issueKeys', 'workItems']);
/** Names that lie in the root package and show relative to it. */
const PACKAGE_NAMES = new Set(['package', 'class', 'source', 'target', 'scopeName']);
const WIDE = new Set(['package', 'class', 'source', 'target', 'scopeName', 'filePath']);
const MAX_NAME_WIDTH = 460;

function linkRenderer(href: (row: Row) => string | undefined) {
  return (params: ICellRendererParams) => {
    const shown = String(params.valueFormatted ?? params.value ?? '');
    const target = params.data && !isEmpty(params.value) ? href(params.data as Row) : undefined;
    if (!target) return document.createTextNode(shown) as unknown as HTMLElement;
    const a = document.createElement('a');
    a.href = target;
    a.textContent = shown;
    if (/^https?:/.test(target)) {
      a.target = '_blank';
      a.rel = 'noopener noreferrer';
    }
    return a;
  };
}

function riskRenderer(params: ICellRendererParams) {
  const badge = document.createElement('span');
  const level = riskLevel(String(params.value));
  badge.className = `sev lt-${level} shape-${level}`;
  badge.textContent = String(params.value ?? '');
  return badge;
}

/** One column per key; numbers get the number filter, names the regex filter, few distinct values a list, the rest text. */
export function columnsFor(keys: readonly string[], rows: Row[], options: ColumnOptions): ColDef[] {
  const legend = new Map(legendFiles().find((f) => f.file === options.file)?.columns.map((c) => [c.key, c]) ?? []);
  const root = rootPackage();
  const sortKey = options.sort?.replace(/^\+/, '');
  const defs = keys.map((key) => {
    const sample = rows.find((r) => !isEmpty(r[key]))?.[key];
    const entry = legend.get(key);
    const label = options.labels?.[key] ?? entry?.label ?? words(key);
    const def: ColDef = { field: key, headerName: label, colId: key, hide: options.hide?.includes(key) === true };
    def.headerTooltip = entry?.description ? `${label}: ${entry.description}` : label;
    def.comparator = (a, b, _nodeA, _nodeB, descending) => compareCells(a, b, descending);
    const named = NAME_COLUMNS.has(key);
    const shown = (value: unknown) => (PACKAGE_NAMES.has(key) ? relativeName(formatCell(value), root) : formatCell(value));
    if (typeof sample === 'number') {
      def.type = 'numericColumn';
      def.filter = 'agNumberColumnFilter';
      def.valueFormatter = (p) => (typeof p.value === 'number' ? p.value.toLocaleString('en', { maximumFractionDigits: 3 }) : '');
    } else if (typeof sample === 'boolean') {
      def.valueFormatter = (p) => (p.value === true ? 'yes' : p.value === false ? 'no' : '');
      def.cellDataType = false;
      const hasEmpty = rows.some((r) => isEmpty(r[key]));
      def.filter = ENUM_FILTER;
      def.filterParams = { values: ['true', 'false'], labels: { true: 'yes', false: 'no' }, hasEmpty };
    } else {
      def.valueFormatter = (p) => shown(p.value);
      if (named) {
        def.cellClass = 'mono';
        def.tooltipField = key;
        def.filter = REGEX_FILTER;
      } else {
        const values = listedValues(key, rows);
        const hasEmpty = rows.some((r) => isEmpty(r[key]));
        if (values && (values.length > 1 || (values.length === 1 && hasEmpty))) {
          def.filter = ENUM_FILTER;
          def.filterParams = { values, hasEmpty };
        }
      }
    }
    def.width = Math.min(widthOf(label, rows.map((r) => shown(r[key])), named), named ? MAX_NAME_WIDTH : 320);
    if (key === 'historyRiskClass') def.cellRenderer = riskRenderer;
    const href = options.href?.[key];
    if (href) def.cellRenderer = linkRenderer(href);
    if (key === sortKey) def.sort = options.sort!.startsWith('+') ? 'asc' : 'desc';
    return def;
  });
  return defs.some((d) => !d.hide && WIDE.has(String(d.field))) ? fillWidth(defs, WIDE).map((d) => (d.flex ? { ...d, minWidth: Math.min(d.minWidth ?? 280, 280) } : d)) : defs.map((d, i) => (i === defs.length - 1 ? { ...d, flex: 1, minWidth: d.width } : d));
}

/** The keys in the wanted order, the rest behind them; the rest starts hidden. */
export function arranged(keys: string[], first: string[]): { keys: string[]; hide: string[] } {
  const shown = first.filter((k) => keys.includes(k));
  const rest = keys.filter((k) => !shown.includes(k));
  return { keys: [...shown, ...rest], hide: rest };
}
