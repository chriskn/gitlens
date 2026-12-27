/** One block of a "How to read" text: a heading and at most three sentences. */
export interface HelpBlock { heading: string; text: string }

/** What a fix is, once for every page. */
export const fixHelp = (issueTypes: boolean): HelpBlock => ({
  heading: 'What is a fix',
  text: issueTypes
    ? 'The ticket decides: a commit is a fix when one of its tickets is a bug in the file of issue types. Only when no ticket has a known type, the message decides. Every number of fixes in this report follows this rule.'
    : 'A commit is a fix when the text of its message matches a pattern, because this run has no file of issue types. Every number of fixes in this report follows this rule.'
});

/** The block that every page with a table has. */
export const SORT_HELP: HelpBlock = {
  heading: 'Sorting a table',
  text: 'Click a column header to sort a table. Shift+click or Ctrl+click adds a column to the sort.'
};
