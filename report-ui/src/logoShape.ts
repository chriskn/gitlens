// The logo of GitLens, drawn by the shell of a page and by `Logo.vue`. Same shape as `docs/assets/logo.svg`, in lighter colours for the petrol of the navigation.
export const LOGO_VIEW_BOX = '115 305 990 990';
const STOPS = [[0, '#ffd166'], [0.4, '#ffab4a'], [0.75, '#ff8552'], [1, '#ff7b7b']] as const;

/** The markup inside the `svg`; `id` names the gradient and must be unique in the page. */
export const logoMarkup = (id: string): string =>
  `<defs><linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="218" y1="610" x2="1085" y2="805">${STOPS.map(([offset, color]) => `<stop offset="${offset}" stop-color="${color}"/>`).join('')}</linearGradient></defs>`
  + `<g fill="none" stroke="url(#${id})" stroke-width="27" stroke-linejoin="round">`
  + '<circle cx="700" cy="710" r="371.5"/><circle cx="700" cy="710" r="321.5"/><path d="M381.8 982.2L412 952M427.7 1028.2L458 998"/>'
  + '<path d="M355.3 974.8L165.05 1165.05A56.5 56.5 0 0 0 244.95 1244.95L435.2 1054.7Z"/>'
  + '<g stroke-width="48"><circle cx="700" cy="510" r="54"/><circle cx="525" cy="620" r="54"/><circle cx="875" cy="620" r="54"/>'
  + '<path d="M700 564V1031M525 674C525 780 600 830 700 830M875 674C875 800 800 900 700 900"/></g></g>';
