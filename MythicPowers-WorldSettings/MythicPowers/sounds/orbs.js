/*
 * MythicPowers' own orbs and icons in the resource pack (2.1.0).
 *
 * The designs themselves are in orbs.html (next to this file: open it in a browser to see all of them). While GitHub builds
 * the plugin, generate-sounds.js calls files() here, which reads the designs out of that page and turns them into what
 * Minecraft needs:
 *   - Java Edition: a 3D model for every power's orb and for every thing abilities are made of (2.10.0: a hammer, a coffin, wolves...),
 *     a picture for every ability and menu button, and a font with the orbs and pictures as tiny icons for text (chat and the bar
 *     above the hotbar). In the game they are firework stars with a custom model data number, in the power's colour: with this pack
 *     a star with such a number turns into the orb, and a player without the pack sees a small star in the power's colour.
 *   - Bedrock Edition (through Geyser): a picture of every orb and icon, which Geyser's mapping puts on the same stars, and
 *     the same tiny icons for text.
 *   - icons.txt: which number and which letter belongs to what. The plugin reads it (power/Heads.java).
 */
'use strict';

const fs = require('fs'), path = require('path');

/** The item in the game that carries the orbs and icons, and its two layers in Minecraft's own model of it. */
const ITEM = 'firework_star';
/**
 * Where the numbers (custom model data) and the letters of each kind start. The letters are from the part of Unicode that is
 * free for everyone (U+E900 to U+E9FF): one page of 256, the way Bedrock wants it.
 */
const KINDS = { orb: { model: 7201, cell: 0, end: 64 }, ability: { model: 7601, cell: 64, end: 192 }, menu: { model: 7501, cell: 192, end: 256 }, prop: { model: 7801 } };
const PAGE = 0xE900;
/**
 * How many numbers and letters stay free in front of an orb. 2.9.0 took twenty powers out, the last five of four rarities; every other
 * orb keeps the number it had, so a server that still sends an older pack of its own (sounds.url) shows the right ones.
 */
const FREE = { SERAPH: 5, WRAITH: 5, EMBER: 5 };
/** How big Bedrock's pictures of the orbs are, in pixels. */
const BEDROCK_SIZE = 64;

/** Runs the design scripts of orbs.html and returns what they made (see the page's own comments). */
function load() {
  const page = fs.readFileSync(path.join(__dirname, 'orbs.html'), 'utf8'), win = {};
  for (const id of ['engine', 'designs', 'props', 'icons']) {
    const found = new RegExp('<script id="' + id + '">([\\s\\S]*?)</script>').exec(page);
    if (!found) throw new Error('orbs.html has no script called ' + id);
    new Function('window', found[1])(win);
  }
  return win.MythicOrbs;
}

/** A PNG picture from 4 bytes a pixel. With 256 colours or fewer it gets a palette, which makes it a lot smaller. */
function png(w, h, rgba, { zlib, crc32 }) {
  const seen = new Map(), px = new Uint32Array(w * h);
  for (let i = 0; i < w * h; i++) {
    const a = rgba[i * 4 + 3], c = a ? (rgba[i * 4] | rgba[i * 4 + 1] << 8 | rgba[i * 4 + 2] << 16 | a << 24) >>> 0 : 0;
    px[i] = c;
    if (seen.size <= 256 && !seen.has(c)) seen.set(c, 0);
  }
  const few = seen.size <= 256, wide = few ? w : w * 4, raw = Buffer.alloc((wide + 1) * h);
  // see-through colours first: only those need their alpha written down
  const colours = [...seen.keys()].sort((a, b) => (a >>> 24) - (b >>> 24) || a - b);
  colours.forEach((c, i) => seen.set(c, i));
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const c = px[y * w + x], o = y * (wide + 1) + 1;
    if (few) raw[o + x] = seen.get(c);
    else raw.writeUInt32LE(c, o + x * 4);
  }
  const chunk = (type, data) => {
    const len = Buffer.alloc(4), crc = Buffer.alloc(4), body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
    len.writeUInt32BE(data.length, 0);
    crc.writeUInt32BE(crc32(body), 0);
    return Buffer.concat([len, body, crc]);
  };
  const head = Buffer.alloc(13), parts = [];
  head.writeUInt32BE(w, 0);
  head.writeUInt32BE(h, 4);
  head[8] = 8;
  head[9] = few ? 3 : 6;
  parts.push(chunk('IHDR', head));
  if (few) {
    parts.push(chunk('PLTE', Buffer.from(colours.flatMap(c => [c & 255, (c >>> 8) & 255, (c >>> 16) & 255]))));
    const clear = colours.filter(c => c >>> 24 < 255).map(c => c >>> 24);
    if (clear.length) parts.push(chunk('tRNS', Buffer.from(clear)));
  }
  return Buffer.concat([Buffer.from([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]), ...parts,
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}

/** A file of the plugin's code without its comments ('' if it isn't there). */
function code(name) {
  const file = path.join(__dirname, '..', 'src', 'main', 'java', 'com', 'mythicpowers', 'power', name + '.java');
  return fs.existsSync(file) ? fs.readFileSync(file, 'utf8').replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*/g, '') : '';
}

/** Every power in the plugin's code, like EREBUS, UMBRA..., and every thing its abilities use (Heads.Thing). */
const powers = () => [...code('Power').matchAll(/^ {4}([A-Z][A-Z0-9_]*)\(/gm)].map(m => m[1]);
const things = () => ((/enum Thing \{([^}]*)\}/.exec(code('Heads')) || ['', ''])[1].match(/[A-Z][A-Z0-9_]*/g) || []);

/**
 * Everything the packs need. tools: zlib (Node's) and crc32 (generate-sounds.js'). Returns
 *   java     the files for the Java pack, [path, bytes]
 *   bedrock  the files for the Bedrock pack, and textures = the lines its item_texture.json needs
 *   geyser   Geyser's mapping for the item that carries them
 *   list     icons.txt
 *   icon     the pack's own picture (PNG)
 *   text     a line about it for the build's log
 */
function files(tools) {
  const M = load(), json = x => Buffer.from(JSON.stringify(x) + '\n', 'utf8');
  const java = [], bedrock = [], textures = {}, geyser = [], list = [], entries = [], overrides = [];
  const sheet = new Uint8Array(256 * 256 * 4), rows = Array.from({ length: 16 }, () => new Array(16).fill('\u0000'));

  /** Writes one orb or icon down everywhere: its number, its letter, its line in icons.txt, its picture for Bedrock. */
  const add = (kind, i, id, name, model, tiny, big, size) => {
    const number = KINDS[kind].model + i, cell = KINDS[kind].cell + i, key = 'mythicpowers_' + kind + '_' + id.toLowerCase();
    if (cell >= KINDS[kind].end) throw new Error('too many icons of the kind ' + kind);
    entries.push({ threshold: number, model });
    overrides.push({ predicate: { custom_model_data: number }, model: model.model });
    for (let y = 0; y < 16; y++) {
      sheet.set(tiny.subarray(y * 64, y * 64 + 64), (((cell >> 4) * 16 + y) * 256 + (cell & 15) * 16) * 4);
    }
    rows[cell >> 4][cell & 15] = String.fromCharCode(PAGE + cell);
    list.push([kind, id, number, (PAGE + cell).toString(16).toUpperCase()].join(' '));
    bedrock.push(['textures/items/' + key + '.png', png(size, size, big, tools)]);
    textures[key] = { textures: ['textures/items/' + key] };
    geyser.push({ type: 'legacy', custom_model_data: number, bedrock_identifier: 'mythicpowers:' + kind + '_' + id.toLowerCase(), display_name: name,
      bedrock_options: { icon: key, allow_offhand: true } });
  };

  // ---- the orbs: a model each, with a texture for what stands still and one (with several frames) for what moves
  let surfaces = 0, free = 0;
  const sculpt = (id, folder) => {
    const m = M.build(id), at = 'item/' + folder + '/' + id.toLowerCase(), file = 'assets/mythicpowers/textures/' + at;
    if (m.still) java.push([file + '.png', png(m.still.size, m.still.size, m.still.frames[0], tools)]);
    if (m.live) {
      const { size, frames } = m.live, strip = new Uint8Array(size * size * 4 * frames.length);
      frames.forEach((f, k) => strip.set(f, k * f.length));
      java.push([file + '_live.png', png(size, size * frames.length, strip, tools)]);
      java.push([file + '_live.png.mcmeta', json({ animation: { frametime: m.time } })]);
    }
    java.push(['assets/mythicpowers/models/' + at + '.json', json(M.model(id, 'mythicpowers:' + at))]);
    return { type: 'minecraft:model', model: 'mythicpowers:' + at };
  };
  Object.keys(M.ORBS).forEach((id, n) => {
    free += FREE[id] || 0;
    const model = sculpt(id, 'orb');
    surfaces += M.build(id).sheets.length;
    add('orb', n + free, id, M.ORBS[id].name, model, M.flat(id), M.picture(id, BEDROCK_SIZE), BEDROCK_SIZE);
  });

  // ---- the things abilities are made of: only a model and a number each. They are never in text, and Bedrock can't show them at all
  Object.keys(M.PROPS).forEach((id, n) => {
    const number = KINDS.prop.model + n, model = sculpt(id, 'prop');
    entries.push({ threshold: number, model });
    overrides.push({ predicate: { custom_model_data: number }, model: model.model });
    list.push(['prop', id, number, '-'].join(' '));
  });

  // ---- the icons: the dark tile, on it what takes the power's colour (the star's colour), and the white parts on top. The
  // coloured part is the second layer because up to 1.21.3 Minecraft only colours that one
  const T = M.TILE, white = { type: 'minecraft:constant', value: -1 };
  java.push(['assets/mythicpowers/textures/item/icon/tile.png', png(T, T, M.tile(), tools)]);
  java.push(['assets/mythicpowers/models/item/icon.json', json({
    parent: 'minecraft:item/generated',
    display: {
      gui: { rotation: [0, 0, 0], translation: [0, 0, 0], scale: [1, 1, 1] },
      fixed: { rotation: [0, 180, 0], translation: [0, 0, 0], scale: [0.75, 0.75, 0.75] },
    },
  })]);
  for (const kind of ['ability', 'menu']) {
    Object.values(M.ICONS).filter(icon => icon.kind === kind).forEach((icon, i) => {
      const { tint, top } = M.iconLayers(icon.id), at = 'item/icon/' + icon.id.toLowerCase(), file = 'assets/mythicpowers/textures/' + at;
      const layers = { layer0: 'mythicpowers:item/icon/tile', layer1: 'mythicpowers:' + at }, bright = top.some(v => v);
      java.push([file + '.png', png(T, T, tint, tools)]);
      if (bright) {
        java.push([file + '_top.png', png(T, T, top, tools)]);
        layers.layer2 = 'mythicpowers:' + at + '_top';
      }
      java.push(['assets/mythicpowers/models/' + at + '.json', json({ parent: 'mythicpowers:item/icon', textures: layers })]);
      const tints = [white, { type: 'minecraft:firework', default: -1 }];
      if (bright) tints.push(white);
      add(kind, i, icon.id, icon.name, { type: 'minecraft:model', model: 'mythicpowers:' + at, tints }, M.glyph(icon.id),
        M.iconPicture(icon.id, icon.colour), T);
    });
  }

  // ---- the star that carries them: every number shows its orb or icon, any other star stays a star. Java 1.21.4 and later
  // read items/firework_star.json, 1.20 to 1.21.3 the overrides in its model (later versions ignore those)
  entries.sort((a, b) => a.threshold - b.threshold);
  overrides.sort((a, b) => a.predicate.custom_model_data - b.predicate.custom_model_data);
  const star = { parent: 'minecraft:item/generated', textures: { layer0: 'minecraft:item/' + ITEM, layer1: 'minecraft:item/' + ITEM + '_overlay' } };
  const plain = { type: 'minecraft:model', model: 'minecraft:item/' + ITEM, tints: [white, { type: 'minecraft:firework', default: -7697782 }] };
  const after = entries[entries.length - 1].threshold + 1;
  java.push(['assets/mythicpowers/models/item/plain_star.json', json(star)]);
  java.push(['assets/minecraft/models/item/' + ITEM + '.json', json(Object.assign({}, star, {
    overrides: [...overrides, { predicate: { custom_model_data: after }, model: 'mythicpowers:item/plain_star' }],
  }))]);
  java.push(['assets/minecraft/items/' + ITEM + '.json', json({
    model: {
      type: 'minecraft:range_dispatch', property: 'minecraft:custom_model_data', index: 0,
      entries: [...entries, { threshold: after, model: plain }], fallback: plain,
    },
  })]);

  // ---- the tiny icons for text: one sheet, for Java as a font and for Bedrock as the letters U+E900 to U+E9FF
  const page = png(256, 256, sheet, tools);
  java.push(['assets/mythicpowers/textures/font/icons.png', page]);
  java.push(['assets/mythicpowers/font/icons.json', json({
    providers: [{ type: 'bitmap', file: 'mythicpowers:font/icons.png', height: 8, ascent: 7, chars: rows.map(r => r.join('')) }],
  })]);
  bedrock.push(['font/glyph_' + (PAGE >> 8).toString(16).toUpperCase() + '.png', page]);

  // ---- does every power, every ability and every thing in the code have its own?
  const lacking = [...powers().filter(id => !M.ORBS[id]), ...powers().flatMap(id => [1, 2, 3].map(n => id + '_' + n)).filter(id => !M.ICONS[id]),
    ...things().filter(id => !M.PROPS[id])];
  const bytes = java.reduce((sum, [, data]) => sum + data.length, 0);
  return {
    java, bedrock, textures, list: list.join('\n') + '\n', geyser: { ['minecraft:' + ITEM]: geyser },
    icon: packIcon(M, tools),
    text: Object.keys(M.ORBS).length + ' orbs (' + Math.round(surfaces / Object.keys(M.ORBS).length) + ' surfaces each on average), '
      + Object.keys(M.PROPS).length + ' things for abilities and ' + Object.keys(M.ICONS).length + ' icons, ' + (bytes / 1048576).toFixed(2) + ' MB before zipping'
      + (lacking.length ? '. WITHOUT a design in orbs.html (they show as a plain star): ' + lacking.join(', ') : ''),
  };
}

/** The pack's picture in the game's pack list: Void's orb in the dark. */
function packIcon(M, tools) {
  const s = 128, orb = M.picture('EREBUS', s, { frame: 2 }), out = new Uint8Array(s * s * 4);
  for (let y = 0; y < s; y++) for (let x = 0; x < s; x++) {
    const o = (y * s + x) * 4, a = orb[o + 3] / 255, r = Math.hypot(x + 0.5 - s / 2, y + 0.5 - s / 2) / (s / 2), k = Math.max(0, 1 - r * 0.85);
    // (in steps, so the picture has few colours)
    const back = [14 + 34 * k, 9 + 14 * k, 24 + 66 * k].map(v => Math.round(v / 6) * 6);
    for (let c = 0; c < 3; c++) out[o + c] = Math.round(orb[o + c] * a + back[c] * (1 - a));
    out[o + 3] = 255;
  }
  return png(s, s, out, tools);
}

module.exports = { files };
