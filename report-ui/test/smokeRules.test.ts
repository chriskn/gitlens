import { describe, expect, it } from 'vitest';
import { folderUrl, isInsideFolder, pageProblems } from '../scripts/smokeRules';

const good = { page: 'index.html', folder: 'file:///C:/a b/html/', requests: ['file:///C:/a%20b/html/data/x.js', 'data:image/png,x'], messages: [{ type: 'log', text: 'x' }], pageErrors: [], failedRequests: [], appChildren: 1, alerts: 0 };

describe('what the browser test counts as a problem', () => {
  it('accepts a page that draws and stays in its folder', () => expect(pageProblems(good)).toEqual([]));
  it('names an error, a request outside, an empty page and an error box', () => {
    const bad = { ...good, requests: ['https://example.org/x.js'], messages: [{ type: 'error', text: 'no' }], appChildren: 0, alerts: 1 };
    expect(pageProblems(bad)).toHaveLength(4);
  });
  it('compares a folder with a space', () => expect(isInsideFolder('file:///C:/a%20b/html/index.html', folderUrl('C:\\a b\\html'))).toBe(true));
});
