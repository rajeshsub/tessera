// Writes the brand icons that ship inside the app, from the npm package simple-icons.
// Run: npm ci && npm run build
//
// index.tsv: one icon a line, in the order of the paths: name, light tile, light mark, dark tile,
//            dark mark, other names separated by "|".
// paths-N.txt: the paths of PER_FILE icons, one a line, so that a list of accounts loads a few
//            small files and not all of them.
// NOTICE.txt: the license each icon states.
import fs from 'node:fs';
import path from 'node:path';
import * as simpleIcons from 'simple-icons';

const HERE = import.meta.dirname;
const OUT = path.join(HERE, '../../feature/vault/src/main/assets/icons');
const PER_FILE = 64;

// Licenses that limit how the app may be shared or used, or that need reading one by one.
const UNFIT = /NC|ND|GPL|SA|custom/;

const BACKGROUND = { light: 'FCFBF9', dark: '191822' };
const INK = '1E1C2B';
const WHITE = 'FFFFFF';
const LEAST_EDGE = 1.35; // tile against the page
const LEAST_MARK = 3; // mark against its tile, WCAG 1.4.11

const channels = (hex) => [0, 2, 4].map((i) => parseInt(hex.slice(i, i + 2), 16));
const luminance = (hex) => {
  const [r, g, b] = channels(hex).map((v) => {
    const c = v / 255;
    return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
};
const contrast = (a, b) => {
  const [low, high] = [luminance(a), luminance(b)].sort((x, y) => x - y);
  return (high + 0.05) / (low + 0.05);
};
const mix = (from, to, share) => {
  const target = channels(to);
  return channels(from)
    .map((v, i) => Math.round(v * (1 - share) + target[i] * share).toString(16).padStart(2, '0'))
    .join('')
    .toUpperCase();
};

/** The brand's color, moved just far enough to stand out from the page, and a mark that reads on it. */
function colors(hex, theme) {
  const towards = theme === 'light' ? INK : WHITE;
  let tile = hex;
  for (let share = 0.02; contrast(tile, BACKGROUND[theme]) < LEAST_EDGE; share += 0.02) {
    tile = mix(hex, towards, share);
  }
  const mark = contrast(WHITE, tile) >= LEAST_MARK ? WHITE : INK;
  if (contrast(mark, tile) < LEAST_MARK) throw new Error(`No readable mark on ${tile}`);
  return [tile, mark];
}

const NUMBER = /[-+]?(?:\d*\.\d+|\d+\.?)(?:e[-+]?\d+)?/iy;
const FLAG = /[01]/y;

/** Writes the two flags of an arc apart. "a1 1 0 01.5.5" is allowed, but Android reads "01.5" as one number. */
function withPlainArcs(d) {
  return d.replace(/([aA])([^a-zA-Z]*(?:e[-+]?\d+[^a-zA-Z]*)*)/g, (_, command, text) => {
    const values = [];
    let at = 0;
    for (;;) {
      while (/[\s,]/.test(text[at] ?? '')) at += 1;
      if (at >= text.length) break;
      const isFlag = values.length % 7 === 3 || values.length % 7 === 4;
      const pattern = isFlag ? FLAG : NUMBER;
      pattern.lastIndex = at;
      const match = pattern.exec(text);
      if (!match) throw new Error(`Can't read the arc ${command}${text}`);
      values.push(match[0]);
      at = pattern.lastIndex;
    }
    if (values.length % 7 !== 0) throw new Error(`Incomplete arc ${command}${text}`);
    return command + values.join(' ');
  });
}

const otherNames = (icon) => {
  const { aka = [], old = [], loc = {}, dup = [] } = icon.aliases ?? {};
  return [...aka, ...old, ...Object.values(loc), ...dup.map((d) => d.title)];
};

const data = JSON.parse(
  fs.readFileSync(path.join(HERE, 'node_modules/simple-icons/data/simple-icons.json'), 'utf8'),
);
const icons = Object.values(simpleIcons).filter((i) => i?.path);
const byTitle = new Map(icons.map((i) => [i.title, i]));
const bySlug = new Map(icons.map((i) => [i.slug, i]));

// Two brands of one name. An account's icon is saved by its name, so each needs its own.
const RENAMED = {
  backstage_casting: 'Backstage Casting',
  graphite_editor: 'Graphite Editor',
  handshake_protocol: 'Handshake Protocol',
  hive_blockchain: 'Hive Blockchain',
  mongoosedotws: 'Mongoose Web Server',
  spring_creators: 'Spring Creators',
  uniqlo_ja: 'Uniqlo Japan',
};
const kept = data.filter((icon) => !UNFIT.test(icon.license?.type ?? ''));

const index = [];
const names = new Set();
const paths = [];
for (const icon of kept) {
  const { path: d } = icon.slug ? bySlug.get(icon.slug) : byTitle.get(icon.title);
  const name = RENAMED[icon.slug] ?? icon.title;
  if (names.has(name)) throw new Error(`Two icons are named ${name}`);
  names.add(name);
  const fields = [name, ...colors(icon.hex, 'light'), ...colors(icon.hex, 'dark'), otherNames(icon).join('|')];
  if (fields.some((f) => /[\t\n]/.test(f))) throw new Error(`Tab or line break in ${icon.title}`);
  index.push(fields.join('\t'));
  paths.push(withPlainArcs(d));
}

fs.rmSync(OUT, { recursive: true, force: true });
fs.mkdirSync(OUT, { recursive: true });
fs.writeFileSync(path.join(OUT, 'index.tsv'), `${index.join('\n')}\n`);
for (let i = 0; i < paths.length; i += PER_FILE) {
  fs.writeFileSync(path.join(OUT, `paths-${i / PER_FILE}.txt`), `${paths.slice(i, i + PER_FILE).join('\n')}\n`);
}
const licensed = kept.filter((i) => i.license && i.license.type !== 'CC0-1.0');
fs.writeFileSync(
  path.join(OUT, 'NOTICE.txt'),
  [
    'Brand icons from Simple Icons (https://simpleicons.org), released under CC0 1.0.',
    'The marks belong to their owners. Showing one says which service an account is for, and nothing more.',
    '',
    'These icons state a license of their own:',
    ...licensed.map((i) => `${i.title}: ${i.license.type}${i.license.url ? `, ${i.license.url}` : ''}, from ${i.source}`),
    '',
  ].join('\n'),
);
console.log(`${kept.length} icons, ${data.length - kept.length} left out for their license`);
