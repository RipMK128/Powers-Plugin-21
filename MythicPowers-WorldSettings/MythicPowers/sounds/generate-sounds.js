#!/usr/bin/env node
/*
 * MythicPowers' own sounds (1.41.0).
 *
 * Every sound the plugin plays is made here from nothing, worked out sample by sample: since 2.8.0 with small models of what makes
 * such a sound in the world (vocal folds and throats, struck stone, bone and iron, shock waves, caves), before with tones and
 * noise shaped by hand. Nothing is recorded and nothing comes from Minecraft. The GitHub build runs this file before it builds the jar
 * (see HOW-TO-BUILD.txt):
 *
 *     node MythicPowers/sounds/generate-sounds.js
 *
 * It needs oggenc (sudo apt-get install vorbis-tools) and writes into src/main/resources/sounds/:
 *     MythicPowers-Resource-Pack.zip   the resource pack the plugin sends to players ("MythicPowers Resource Pack")
 *     MythicPowers-Resource-Pack.mcpack the same pack for Bedrock players (through Geyser)
 *     sounds.txt                       the sounds in the pack, one per line (the plugin reads it)
 *     icons.txt                        the orbs and icons in the pack, one per line (the plugin reads it)
 *     pack.properties                  where the pack will be on the GitHub Releases page (the plugin can send players there)
 *
 * 2.1.0: the pack also holds every power's orb and every icon. Those are made by orbs.js from the designs in orbs.html
 * (both next to this file).
 *
 * Each sound is named after the Minecraft sound whose job it does in the plugin: "block.beacon.activate" is the sound of
 * a power coming on, so the plugin plays mythicpowers:block.beacon.activate where it used to play Minecraft's.
 * The same seeds always give the same sounds, so every build makes exactly the same pack.
 *
 * 1.46.0: the sound of the whole pack is dark, heavy and a little frightening, and nothing in it is meant to sound like
 * a toy or a clean computer tone. Keep new sounds that way: low and rough, minor keys and clashing notes, breath,
 * whispers, growls, drums and rumbles; no glints, chirps, pings, twinkles, cheerful major chords or even vibrato.
 *
 * To hear them without building anything, open preview.html (next to this file) in a browser.
 * "node generate-sounds.js --check" makes every sound and prints its length and loudness, without oggenc.
 */
'use strict';

const SR = 44100;
const TAU = Math.PI * 2;
/** The pack's name in the game, and its file (no spaces: GitHub turns spaces in a release file's name into dots). */
const PACK_NAME = 'MythicPowers Resource Pack';
const PACK_FILE = 'MythicPowers-Resource-Pack.zip';
/** The same pack for Bedrock players (through Geyser). */
const BEDROCK_FILE = 'MythicPowers-Resource-Pack.mcpack';
/**
 * 1.45.3: Geyser's mapping that shows the Reverse Card's picture to Bedrock players. The plugin copies it into Geyser's
 * custom_mappings folder (as mythicpowers.json); the picture itself is in the Bedrock pack.
 */
const GEYSER_FILE = 'MythicPowers-Geyser-Mappings.json';

// ------------------------------------------------------------------ randomness (seeded: every build sounds the same)

let R = Math.random;

function seeded(seed) {
  let a = seed >>> 0;
  return () => {
    a = (a + 0x6D2B79F5) >>> 0;
    let t = a;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function hashOf(text) {
  let h = 2166136261;
  for (let i = 0; i < text.length; i++) {
    h ^= text.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return h >>> 0;
}

const rr = (a, b) => a + (b - a) * R();
const ri = (a, b) => Math.floor(rr(a, b + 1));
const pick = list => list[Math.floor(R() * list.length)];

// ------------------------------------------------------------------ basics

/** Seconds to samples. */
const S = sec => Math.round(sec * SR);
/** A length in samples, at least 1. */
const N = sec => Math.max(1, S(sec));
/** A number or a function of time, as a function of time. */
const fn = v => (typeof v === 'function' ? v : () => v);

/** The frequency of a note like "F#4" (A4 = 440 Hz). */
function note(name) {
  const m = /^([A-G])(#|b)?(-?\d)$/.exec(name);
  if (!m) throw new Error('bad note ' + name);
  const base = { C: -9, D: -7, E: -5, F: -4, G: -2, A: 0, B: 2 }[m[1]];
  const acc = m[2] === '#' ? 1 : m[2] === 'b' ? -1 : 0;
  return 440 * Math.pow(2, (base + acc + (Number(m[3]) - 4) * 12) / 12);
}

/**
 * A level that moves between points: [[seconds, level, curve], ...]. curve shapes the way to that point:
 * above 1 it starts slowly, below 1 it starts fast.
 */
function env(points) {
  return t => {
    if (t <= points[0][0]) return points[0][1];
    for (let i = 1; i < points.length; i++) {
      const p = points[i];
      if (t <= p[0]) {
        const q = points[i - 1];
        const u = p[0] > q[0] ? (t - q[0]) / (p[0] - q[0]) : 1;
        const k = p[2] || 1;
        return q[1] + (p[1] - q[1]) * (k === 1 ? u : Math.pow(u, k));
      }
    }
    return points[points.length - 1][1];
  };
}

/** Up to full in attack seconds, then down by itself: it falls to 37% every tau seconds. */
const hit = (attack, tau) => t => (t < attack ? t / attack : Math.exp(-(t - attack) / tau));

/** From nothing up to full at peak (a part of dur, 0 to 1) and back to nothing at the end. */
const swell = (dur, peak = 0.5, up = 2, down = 1.5) => t => {
  const u = Math.min(1, Math.max(0, t / dur));
  return u < peak ? Math.pow(u / peak, up) : Math.pow(Math.max(0, (1 - u) / (1 - peak)), down);
};

/** A frequency sliding from a to b in secs seconds (evenly in pitch), then staying at b. */
const glide = (a, b, secs, k = 1) => t => a * Math.pow(b / a, Math.pow(Math.min(1, Math.max(0, t / secs)), k));

function gain(x, level) {
  const L = fn(level), y = new Float32Array(x.length);
  for (let i = 0; i < x.length; i++) y[i] = x[i] * L(i / SR);
  return y;
}

/** Puts sounds together: each layer is [samples, start in seconds, level]. */
function mix(...layers) {
  let n = 1;
  for (const [x, at = 0] of layers) n = Math.max(n, S(at) + x.length);
  const out = new Float32Array(n);
  for (const [x, at = 0, g = 1] of layers) {
    const o = S(at);
    for (let i = 0; i < x.length; i++) out[o + i] += x[i] * g;
  }
  return out;
}

function peakOf(x) {
  let p = 0;
  for (let i = 0; i < x.length; i++) {
    const a = Math.abs(x[i]);
    if (a > p) p = a;
  }
  return p;
}

/** The same sound with its loudest moment at peak. */
function nz(x, peak = 1) {
  const p = peakOf(x);
  if (p < 1e-12) return x;
  const g = peak / p, y = new Float32Array(x.length);
  for (let i = 0; i < x.length; i++) y[i] = x[i] * g;
  return y;
}

/** Warm overdrive: loud parts are rounded off. */
function drive(x, amount) {
  const y = nz(x), d = Math.tanh(amount);
  for (let i = 0; i < y.length; i++) y[i] = Math.tanh(y[i] * amount) / d;
  return y;
}

function reverse(x) {
  return Float32Array.from(x).reverse();
}

// ------------------------------------------------------------------ sources

function blep(t, dt) {
  if (t < dt) {
    t /= dt;
    return t + t - t * t - 1;
  }
  if (t > 1 - dt) {
    t = (t - 1) / dt;
    return t * t + t + t + 1;
  }
  return 0;
}

/**
 * A tone: shape is sine, tri, saw, square or pulse (opts.duty); freq and level are numbers or functions of time.
 * opts.vib = [rate, depth] wobbles the pitch; opts.phase starts it part of the way round (0 to 1).
 */
function osc(dur, freq, level = 1, shape = 'sine', opts = {}) {
  const n = N(dur), out = new Float32Array(n), F = fn(freq), L = fn(level);
  const vib = opts.vib || [0, 0], duty = opts.duty || 0.5;
  let ph = opts.phase || 0;
  for (let i = 0; i < n; i++) {
    const t = i / SR;
    let f = F(t);
    if (vib[1]) f *= 1 + vib[1] * Math.sin(TAU * vib[0] * t);
    const dt = Math.min(0.45, Math.abs(f) / SR);
    let v;
    switch (shape) {
      case 'sine': v = Math.sin(TAU * ph); break;
      case 'tri': v = 1 - 4 * Math.abs(ph - 0.5); break;
      case 'saw': v = 2 * ph - 1 - blep(ph, dt); break;
      case 'square': v = (ph < 0.5 ? 1 : -1) + blep(ph, dt) - blep((ph + 0.5) % 1, dt); break;
      case 'pulse': v = (ph < duty ? 1 : -1) + blep(ph, dt) - blep((ph + 1 - duty) % 1, dt); break;
      default: throw new Error('unknown shape ' + shape);
    }
    out[i] = v * L(t);
    ph += dt;
    if (ph >= 1) ph -= Math.floor(ph);
  }
  return out;
}

/** Noise: white (hiss), pink (rush) or brown (rumble), all about as loud. */
function noise(dur, color = 'white', level = 1) {
  const n = N(dur), out = new Float32Array(n), L = fn(level);
  let b0 = 0, b1 = 0, b2 = 0, b3 = 0, b4 = 0, b5 = 0, b6 = 0, br = 0;
  for (let i = 0; i < n; i++) {
    const w = R() * 2 - 1;
    let v;
    if (color === 'pink') {
      b0 = 0.99886 * b0 + w * 0.0555179;
      b1 = 0.99332 * b1 + w * 0.0750759;
      b2 = 0.969 * b2 + w * 0.153852;
      b3 = 0.8665 * b3 + w * 0.3104856;
      b4 = 0.55 * b4 + w * 0.5329522;
      b5 = -0.7616 * b5 - w * 0.016898;
      v = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + w * 0.5362) * 0.25;
      b6 = w * 0.115926;
    } else if (color === 'brown') {
      br = (br + 0.02 * w) / 1.02;
      v = br * 5.5;
    } else {
      v = w;
    }
    out[i] = v * L(i / SR);
  }
  return out;
}

/** Values between -1 and 1 that wander smoothly to a new place rate times a second (for wobble and jitter). */
function wander(dur, rate) {
  const n = N(dur), out = new Float32Array(n), step = Math.max(2, Math.round(SR / rate));
  let a = R() * 2 - 1, b = R() * 2 - 1;
  for (let i = 0; i < n; i++) {
    const k = i % step;
    if (k === 0 && i > 0) {
      a = b;
      b = R() * 2 - 1;
    }
    const s = (1 - Math.cos(Math.PI * k / step)) / 2;
    out[i] = a + (b - a) * s;
  }
  return out;
}

// ------------------------------------------------------------------ filters and space

/**
 * A filter that keeps the lows (lp), a band (bp, at full level in the middle), the highs (hp) or cuts a notch.
 * cutoff and q may change over time.
 */
function filter(x, type, cutoff, q = 0.707) {
  const out = new Float32Array(x.length), F = fn(cutoff), Q = fn(q);
  let s1 = 0, s2 = 0, k = 1, a1 = 0, a2 = 0, a3 = 0;
  for (let i = 0; i < x.length; i++) {
    if ((i & 15) === 0) {
      const t = i / SR;
      const f = Math.min(Math.max(F(t), 5), SR * 0.45);
      const g = Math.tan(Math.PI * f / SR);
      k = 1 / Math.max(Q(t), 0.05);
      a1 = 1 / (1 + g * (g + k));
      a2 = g * a1;
      a3 = g * a2;
    }
    const v0 = x[i], v3 = v0 - s2;
    const v1 = a1 * s1 + a2 * v3, v2 = s2 + a2 * s1 + a3 * v3;
    s1 = 2 * v1 - s1;
    s2 = 2 * v2 - s2;
    out[i] = type === 'lp' ? v2 : type === 'bp' ? k * v1 : type === 'hp' ? v0 - k * v1 - v2 : v0 - k * v1;
  }
  return out;
}

const lp = (x, f, q) => filter(x, 'lp', f, q);
const hp = (x, f, q) => filter(x, 'hp', f, q);
const bp = (x, f, q) => filter(x, 'bp', f, q);

// ------------------------------------------------------------------ building blocks

/** One quick "ting" (freq may change over time). */
function ping(freq, tau, level = 1, attack = 0.0005) {
  const F = fn(freq), n = N(tau * 7 + 0.002), out = new Float32Array(n);
  let ph = R();
  for (let i = 0; i < n; i++) {
    const t = i / SR;
    out[i] = Math.sin(TAU * ph) * level * (t < attack ? t / attack : Math.exp(-(t - attack) / tau));
    ph += F(t) / SR;
  }
  return out;
}

/** count little sounds from make(), spread over dur (skew above 1 puts more of them near the start). */
function scatter(dur, count, make, skew = 1) {
  const layers = [];
  for (let k = 0; k < count; k++) layers.push([make(k), dur * Math.pow(R(), skew)]);
  return mix(...layers);
}

/** Bubbles. 1.46.0: deep gurgles that sink in pitch (rising bubbles chirped), under a wet, muffled lid. */
const bubbles = (dur, count, lo = 300, hi = 1400, skew = 1) =>
  nz(lp(scatter(dur, Math.max(1, Math.round(count * 0.6)), () => {
    const f = lo * 0.3 * Math.pow(hi / lo, R()), len = rr(0.03, 0.08);
    return ping(t => f * (1 - 0.3 * Math.min(1, t / len)), len / 2.5, rr(0.3, 1), 0.004);
  }, skew), 1400));

/** A low thump: a tone falling from f0 to f1. */
const thump = (dur, f0, f1, tau, sweep = 0.05) => osc(dur, t => f1 + (f0 - f1) * Math.exp(-t / sweep),
  t => hit(0.002, tau)(t) * Math.min(1, (dur - t) / (dur * 0.3)));

/**
 * 1.47.0: the pulse a vocal fold makes, at phase p (0 to 1) of one cycle: the slope of the puff of air it lets through
 * as it opens slowly and snaps shut (a Rosenberg pulse). The snap is what a voice is made of; `open` is how much of
 * the cycle the fold stays open: little (0.4) is a pressed, harsh voice, much (0.8) a soft, breathy one.
 */
function glottis(p, open = 0.6) {
  const rise = open * 0.66, fall = open * 0.34;
  if (p < rise) return 0.5 * Math.PI / rise * Math.sin(Math.PI * p / rise) * (2 * fall / Math.PI);
  if (p < open) return -Math.sin(0.5 * Math.PI * (p - rise) / fall);
  return 0;
}

/** 1.47.0: a voice's raw buzz: glottal pulses at pitch freq (a number or a function of time). */
function folds(dur, freq, open = 0.6, phase = 0) {
  const n = N(dur), out = new Float32Array(n), F = fn(freq);
  let ph = phase;
  for (let i = 0; i < n; i++) {
    out[i] = glottis(ph, open);
    ph += F(i / SR) / SR;
    ph -= Math.floor(ph);
  }
  return out;
}

/** 1.46.0: a sound turned inside out: its echo played backwards, so it swells up out of nothing and is sucked in. */
const suck = (x, tail = 0.6) => nz(reverse(reverb(x, { room: 0.85, wet: 1, tail })));

/**
 * 1.47.0: a sound that moves. dist(t) is how far away it is (metres) at each moment: farther is quieter and duller
 * (the air swallows the highs), and while it moves its pitch bends the way a passing car's does (Doppler), because
 * its sound takes longer or shorter to arrive.
 */
function travel(x, dist) {
  const D = fn(dist), c = 343, d0 = D(0), len = x.length / SR;
  let far = d0;
  for (let t = 0; t <= len + 1; t += 0.01) far = Math.max(far, D(t));
  const n = x.length + N((far - d0) / c + 0.01), out = new Float32Array(n);
  let z = 0;
  for (let i = 0; i < n; i++) {
    const t = i / SR, d = Math.max(0.5, D(t)), from = (t - (d - d0) / c) * SR;
    let v = 0;
    if (from >= 0 && from < x.length - 1) {
      const k = Math.floor(from);
      v = x[k] + (x[k + 1] - x[k]) * (from - k);
    }
    const a = Math.exp(-TAU * (16000 / (1 + d / 12)) / SR);
    z = v * (1 - a) + z * a;
    out[i] = z * Math.min(1, 1.5 / d);
  }
  return out;
}

/** 1.47.0: rushing past: closest (miss metres away) `when` seconds in, at speed metres a second. */
const passBy = (x, { speed = 30, miss = 2, when = 0.5 } = {}) => travel(x, t => Math.hypot(miss, speed * (t - when)));

/** 1.47.0: flying off, away from where it was made (a shot, a throw, a launch). */
const away = (x, { speed = 30, from = 1.5 } = {}) => travel(x, t => from + speed * t);

/** 1.47.0: the same sound played a little faster (rate above 1: higher and shorter) or slower. */
function resample(x, rate) {
  const n = Math.max(1, Math.floor((x.length - 1) / rate)), out = new Float32Array(n);
  for (let i = 0; i < n; i++) {
    const p = i * rate, k = Math.floor(p), b = k + 1 < x.length ? x[k + 1] : x[k];
    out[i] = x[k] + (b - x[k]) * (p - k);
  }
  return out;
}

// ------------------------------------------------------------------ real places, throats and materials (2.8.0)
//
// Until 1.47.0 most sounds were tones and noise shaped by hand, and that is what the ear calls "made by a computer". From here
// on they come from small models of what makes such a sound in the world: air pressed through vocal folds and a throat, a blow
// that sets stone, bone or iron ringing, a shock wave rolling out over the ground, and what a cave or a crypt answers.

/** Fast Fourier transform in place; the length has to be a power of two. */
function fft(re, im, back = false) {
  const n = re.length;
  for (let i = 1, j = 0; i < n; i++) {
    let bit = n >> 1;
    for (; j & bit; bit >>= 1) j ^= bit;
    j ^= bit;
    if (i < j) {
      let t = re[i]; re[i] = re[j]; re[j] = t;
      t = im[i]; im[i] = im[j]; im[j] = t;
    }
  }
  for (let size = 2; size <= n; size <<= 1) {
    const half = size >> 1, step = (back ? TAU : -TAU) / size, wr = Math.cos(step), wi = Math.sin(step);
    for (let from = 0; from < n; from += size) {
      let cr = 1, ci = 0;
      for (let k = 0; k < half; k++) {
        if ((k & 31) === 0 && k) { cr = Math.cos(step * k); ci = Math.sin(step * k); }
        const a = from + k, b = a + half, tr = re[b] * cr - im[b] * ci, ti = re[b] * ci + im[b] * cr;
        re[b] = re[a] - tr; im[b] = im[a] - ti;
        re[a] += tr; im[a] += ti;
        const r = cr * wr - ci * wi;
        ci = cr * wi + ci * wr;
        cr = r;
      }
    }
  }
  if (back) for (let i = 0; i < n; i++) { re[i] /= n; im[i] /= n; }
}

/** A sound heard in a place: h is what the place answers to one sharp crack. */
function convolve(x, h) {
  const n = x.length + h.length - 1;
  let size = 2;
  while (size < n) size <<= 1;
  const re = new Float64Array(size), im = new Float64Array(size);
  re.set(x);
  im.set(h);
  fft(re, im);
  // two real sounds went in at once: take them apart and multiply them
  const yr = new Float64Array(size), yi = new Float64Array(size);
  for (let k = 0; k < size; k++) {
    const m = (size - k) & (size - 1), xr = (re[k] + re[m]) / 2, xi = (im[k] - im[m]) / 2, hr = (im[k] + im[m]) / 2, hi = (re[m] - re[k]) / 2;
    yr[k] = xr * hr - xi * hi;
    yi[k] = xr * hi + xi * hr;
  }
  fft(yr, yi, true);
  return Float32Array.from(yr.subarray(0, n));
}

/**
 * What a place answers to a sharp crack: first the echoes off its nearest walls, worked out from its size (in metres) by
 * mirroring the sound at every wall, then a tail in which the highs die long before the lows, like in every real cave. `secs` is
 * how long the middle takes to fall silent (60 dB), `dark` where the highs begin that the walls swallow. No two are the same.
 */
function place({ size = 14, secs = 1.6, dark = 2600, soak = 0.32 } = {}) {
  const n = N(Math.min(4.5, secs * 1.15) + 0.06), out = new Float32Array(n);
  const L = [size * rr(0.85, 1.2), size * rr(0.5, 0.85), size * rr(0.3, 0.5)];
  const from = L.map(l => l * rr(0.2, 0.42)), ear = L.map(l => l * rr(0.55, 0.8));
  // (echoes that touched more walls are duller: each sort gets its own lid)
  const sorts = [0, 1, 2, 3].map(() => new Float32Array(Math.min(n, N(0.35))));
  const direct = Math.hypot(...from.map((f, i) => f - ear[i]));
  for (let x = -2; x <= 2; x++) for (let y = -2; y <= 2; y++) for (let z = -2; z <= 2; z++) for (let u = 0; u < 8; u++) {
    const m = [x, y, z], w = [u & 1, u >> 1 & 1, u >> 2 & 1];
    let d2 = 0, walls = 0;
    for (let i = 0; i < 3; i++) {
      const p = (1 - 2 * w[i]) * from[i] + 2 * m[i] * L[i] - ear[i];
      d2 += p * p;
      walls += Math.abs(m[i] - w[i]) + Math.abs(m[i]);
    }
    if (!walls || walls > 6) continue;
    const d = Math.sqrt(d2), at = (d - direct) / 343 * SR * rr(0.985, 1.015), k = Math.floor(at), f = at - k;
    const sort = sorts[Math.min(3, walls - 1)];
    if (k < 1 || k + 1 >= sort.length) continue;
    // (rough walls: not every echo comes back whole)
    const a = Math.pow(1 - soak, walls) * direct / d * rr(0.55, 1) * (R() < 0.12 ? -1 : 1);
    sort[k] += a * (1 - f);
    sort[k + 1] += a * f;
  }
  sorts.forEach((s, i) => {
    const dull = lp(s, dark * [2.2, 1.5, 1, 0.7][i], 0.6);
    for (let k = 0; k < dull.length; k++) out[k] += dull[k];
  });
  // the tail: too many echoes to tell apart
  let early = 1e-9;
  for (let i = 0; i < out.length; i++) early += out[i] * out[i];
  const begin = Math.min(0.06, 0.012 + size * 0.0022), tail = new Float32Array(n);
  for (const [lo, hi, long, level] of [[30, 260, 1.35, 1.15], [260, 1100, 1.05, 1], [1100, dark, 0.8, 0.7], [dark, 9000, 0.35, 0.28]]) {
    const band = lp(hp(noise(n / SR, 'white'), lo, 0.6), hi, 0.6);
    for (let i = 0; i < n; i++) {
      const t = i / SR;
      if (t > begin * 0.4) tail[i] += band[i] * level * Math.exp(-6.91 * t / (secs * long)) * Math.min(1, (t / begin) ** 2);
    }
  }
  let late = 1e-9;
  for (let i = 0; i < n; i++) late += tail[i] * tail[i];
  const g = Math.sqrt(early / late) * 1.05;
  let all = 0;
  for (let i = 0; i < n; i++) {
    out[i] += tail[i] * g;
    all += out[i] * out[i];
  }
  const k = 1 / Math.sqrt(all);
  for (let i = 0; i < n; i++) out[i] *= k;
  return out;
}

/**
 * The sound in such a place. `room` (0 to 1) says how big and empty it is, from a small cellar to a cathedral under the earth, wet
 * how much of the place is heard, tail how long it may ring on at most.
 */
function reverb(x, { room = 0.8, wet = 0.25, tail = 1.2, dark = 2600 } = {}) {
  const u = Math.max(0, Math.min(1, (room - 0.5) / 0.45));
  const h = place({ size: 5 + 30 * u * u, secs: 0.45 + 2.3 * u * u, dark: dark * (1 - 0.25 * u), soak: 0.42 - 0.2 * u });
  const y = convolve(x, h), n = Math.min(y.length, x.length + N(tail)), out = new Float32Array(n), fade = N(Math.min(0.5, tail * 0.5));
  for (let i = 0; i < n; i++) {
    const left = n - i;
    out[i] = (i < x.length ? x[i] : 0) + y[i] * wet * 1.5 * (left < fade ? left / fade : 1);
  }
  return out;
}

/** What rings: every mode is [Hz, level, seconds to fall to 37%], all set going by the same push x. */
function ring(x, modes, dur) {
  const n = Math.max(x.length, N(dur)), out = new Float32Array(n);
  for (const [f, level, tau] of modes) {
    if (f < 18 || f > SR * 0.42) continue;
    const w = TAU * f / SR, r = Math.exp(-1 / (tau * SR)), a = 2 * r * Math.cos(w), b = r * r, g = level * Math.sin(w);
    let y1 = 0, y2 = 0;
    for (let i = 0; i < n; i++) {
      const y = a * y1 - b * y2 + (i < x.length ? g * x[i] : 0);
      out[i] += y;
      y2 = y1;
      y1 = y;
      if (i > x.length && (i & 255) === 0 && Math.abs(y1) + Math.abs(y2) < 1e-7) break;
    }
  }
  // (whatever still rings at the end dies away: cut off it would click)
  const fade = Math.min(n >> 2, S(0.15));
  for (let i = 0; i < fade; i++) out[n - 1 - i] *= i / fade;
  return out;
}

/** A blow: something presses on something else for ms milliseconds, rough (0 to 1) with grit, and may bounce a few times. */
function blow(ms, rough = 0.3, bounces = 0) {
  const n = N(ms / 1000 * (1 + bounces * 7) + 0.004), out = new Float32Array(n);
  let at = 0, len = ms / 1000, level = 1;
  for (let k = 0; k <= bounces; k++) {
    const m = Math.max(3, S(len)), o = S(at);
    for (let i = 0; i < m && o + i < n; i++) {
      const s = Math.sin(Math.PI * i / m);
      out[o + i] += level * s * s * (1 + rough * 3 * (R() - 0.5));
    }
    at += len * rr(3, 7);
    len *= rr(0.7, 1);
    level *= rr(0.2, 0.5);
  }
  return out;
}

/** The modes of a plate that hangs free, the lowest at f: many, uneven, the higher the shorter. loss: how fast it goes dead. */
function plate(f, count, tau, loss = 1) {
  const s = rr(0.35, 0.8), list = [], px = rr(0.15, 0.45), py = rr(0.15, 0.45);
  for (let m = 1; m <= 9; m++) for (let k = 1; k <= 9; k++) {
    const q = (m * m + s * k * k) / (1 + s);
    list.push([f * q * rr(0.985, 1.015), Math.abs(Math.sin(Math.PI * m * px) * Math.sin(Math.PI * k * py)) + 0.05, q]);
  }
  return list.sort((a, b) => a[2] - b[2]).slice(0, count).map(([hz, a, q]) =>
    [hz, a * rr(0.6, 1.1) / Math.pow(q, 0.42), tau * rr(0.7, 1.25) / (1 + loss * 0.32 * (q - 1) ** 0.72)]);
}

/** Iron: a plate, bar or gate struck hard. f its lowest tone, tau how long that rings. Old iron is rusty: it rattles and dies sooner. */
function iron(dur, f, { tau = 0.5, count = 34, hard = 0.6, rust = 0.4, bounces = 1 } = {}) {
  const x = blow(0.35 + 2.2 * (1 - hard), 0.35 + rust * 0.5, bounces), modes = plate(f, count, tau, 0.7 + rust);
  // (a second plate that is nearly the same makes it beat like something welded together)
  const twin = modes.filter((m, i) => i % 3 === 0).map(([hz, a, t]) => [hz * rr(1.002, 1.009), a * 0.7, t * rr(0.7, 1)]);
  const y = ring(x, modes.concat(twin), dur);
  if (rust > 0.2) {
    // loose rivets buzz while it shakes
    const e = lp(y.map(Math.abs), 60), buzz = bp(noise(dur, 'white'), f * rr(5, 8), 2);
    for (let i = 0; i < y.length && i < buzz.length; i++) y[i] += buzz[i] * e[i] * rust * 0.7;
  }
  return nz(y);
}

/** Stone on stone: a dead, heavy knock with grit in it. size 1 is a boulder, 0.2 a pebble. */
function stone(size = 1, { grit = 0.4 } = {}) {
  const f = 95 / Math.pow(size, 0.75), modes = [];
  for (let k = 0; k < 22; k++) {
    const hz = f * Math.pow(1 + k * rr(0.35, 0.6), 1.12);
    modes.push([hz, rr(0.4, 1) / Math.pow(1 + k, 0.55), rr(0.018, 0.04) * Math.pow(size, 0.5) / (1 + hz / 2600)]);
  }
  const y = ring(blow(1.2 + 3 * size, 0.7, 2), modes, 0.12 + 0.35 * size);
  return grit ? nz(mix([nz(y), 0, 1], [grains(0.05 + 0.12 * size, Math.round(14 + 20 * size), 900, 3200, 1.6), 0.001, grit * 0.5])) : nz(y);
}

/** Bone: a hollow, dry crack. */
function bone(size = 1) {
  const f = 330 / size, modes = [];
  for (const q of [1, 2.71, 5.15, 8.43]) modes.push([f * q * rr(0.95, 1.05), rr(0.5, 1) / Math.sqrt(q), 0.05 * size / Math.sqrt(q)]);
  for (let k = 0; k < 10; k++) modes.push([f * rr(1.5, 11), rr(0.1, 0.45), rr(0.006, 0.02)]);
  return nz(ring(blow(0.5, 0.8, 1), modes, 0.25 * size + 0.05));
}

/** Wood: a beam or a door, struck. */
function wood(size = 1) {
  const f = 150 / size, modes = [];
  for (let k = 0; k < 18; k++) modes.push([f * Math.pow(1 + k * rr(0.5, 0.85), 1.1), rr(0.4, 1) / Math.pow(1 + k, 0.6), rr(0.025, 0.06) * size / (1 + k * 0.18)]);
  return nz(ring(blow(1.6, 0.5, 1), modes, 0.3 * size + 0.08));
}

/** Grit, splinters, gravel: count tiny hard knocks between lo and hi Hz, more of them at the start (skew). None is like another. */
function grains(dur, count, lo = 700, hi = 3500, skew = 1.4) {
  const out = new Float32Array(N(dur + 0.05));
  for (let k = 0; k < count; k++) {
    const o = S(dur * Math.pow(R(), skew)), f = lo * Math.pow(hi / lo, R()), tau = rr(0.0012, 0.006), a = Math.pow(R(), 2.2) + 0.06, w = TAU * f / SR;
    const r = Math.exp(-1 / (tau * SR)), c = 2 * r * Math.cos(w), b = r * r, push = ri(6, 40);
    let y1 = 0, y2 = 0;
    for (let i = 0, n = S(tau * 6); i < n && o + i < out.length; i++) {
      const y = c * y1 - b * y2 + (i < push ? (R() * 2 - 1) * a * (1 - i / push) : 0);
      out[o + i] += y;
      y2 = y1;
      y1 = y;
    }
  }
  return nz(out);
}

/** Rubble coming down: stones of every size, the big ones first. */
function rubble(dur, count = 26, size = 0.5) {
  const layers = [], kinds = [];
  for (let k = 0; k < 7; k++) kinds.push(stone(size * rr(0.18, 1), { grit: 0.3 }));
  for (let k = 0; k < count; k++) {
    const u = Math.pow(R(), 1.3);
    layers.push([lp(resample(pick(kinds), rr(0.7, 1.7)), rr(900, 3800)), dur * u, rr(0.15, 1) * (1 - 0.6 * u)]);
  }
  layers.push([grains(dur, count * 14, 500, 2600, 1.2), 0, 0.35]);
  return nz(mix(...layers));
}

/**
 * Something wet being torn, squeezed or stepped on: flesh, slime. Pockets of air open and close in it, each one a little
 * gurgle whose pitch slips, over a thick smack.
 */
function gore(dur, count = 16, deep = 1) {
  const layers = [];
  for (let k = 0; k < count; k++) {
    const len = rr(0.018, 0.07), f = rr(180, 900) / deep, slip = rr(0.5, 1.7);
    const y = bp(noise(len, 'pink', swell(len, rr(0.15, 0.5), 1.2, 1.6)), t => f * Math.pow(slip, t / len), rr(3, 9));
    layers.push([nz(y), dur * Math.pow(R(), 1.25), rr(0.15, 1)]);
  }
  const smack = lp(noise(0.09, 'pink', hit(0.002, 0.018)), 1100 / deep);
  return nz(mix([nz(smack), 0, 0.9], ...layers));
}

/** How wide a throat is from the vocal folds to the lips for each vowel (cm2), after X-ray pictures of people speaking. */
const TRACT = {
  a: [0.5, 0.5, 0.7, 0.9, 0.8, 1.4, 3.2, 5.6, 7, 6.2, 5], o: [0.5, 0.7, 1.3, 1.7, 1.3, 0.9, 1.9, 4.2, 5.6, 4, 1.1],
  u: [0.5, 1.4, 3.4, 4, 2.9, 0.8, 0.5, 3.3, 5, 3, 0.45], e: [0.5, 1.9, 4, 4.3, 3.4, 2.1, 1.4, 1.2, 1.7, 2.1, 2.3],
  i: [0.5, 2.8, 5, 5.6, 4.9, 2.9, 1, 0.4, 0.35, 0.7, 1.3], shut: [0.5, 1.4, 2.6, 3, 2.4, 1.4, 1, 1.4, 1.6, 0.9, 0.12],
};
const throatMorph = (from, to, dur, k = 1) => t => {
  const u = Math.pow(Math.min(1, Math.max(0, t / dur)), k);
  return TRACT[from].map((a, i) => a + (TRACT[to][i] - a) * u);
};

/**
 * A throat `length` cm long (a person's is 17, a bear's 30): sound runs up and down in it, thrown back wherever it gets wider or
 * narrower, until it leaves at the mouth. shape is a name from TRACT or a function of time; hiss adds breath where it is
 * narrowest, as much as says.
 */
function tract(x, shape, length = 17, hiss = 0) {
  const V = typeof shape === 'function' ? shape : () => TRACT[shape], H = fn(hiss);
  const n = Math.max(8, Math.round(length * SR / 35000)), r = new Float64Array(n + 1), l = new Float64Array(n + 1), k = new Float64Array(n + 1);
  const jr = new Float64Array(n + 1), jl = new Float64Array(n + 1), out = new Float32Array(x.length);
  let narrow = 1, lid = 0, air = 0;
  for (let i = 0; i < x.length; i++) {
    if ((i & 63) === 0) {
      const a = V(i / SR), area = j => {
        const p = j / (n - 1) * (a.length - 1), q = Math.min(a.length - 2, Math.floor(p));
        return Math.max(0.03, a[q] + (a[q + 1] - a[q]) * (p - q));
      };
      let last = area(0), least = 99;
      for (let j = 1; j < n; j++) {
        const now = area(j);
        k[j] = (last - now) / (last + now);
        if (j > 2 && now < least) { least = now; narrow = j; }
        last = now;
      }
    }
    jr[0] = l[0] * 0.72 + x[i];
    jl[n] = r[n - 1] * -0.82;
    for (let j = 1; j < n; j++) {
      const w = k[j] * (r[j - 1] + l[j]);
      jr[j] = r[j - 1] - w;
      jl[j] = l[j] + w;
    }
    for (let j = 0; j < n; j++) {
      r[j] = jr[j] * 0.9965;
      l[j] = jl[j + 1] * 0.9965;
    }
    const h = H(i / SR);
    if (h) {
      air += ((R() * 2 - 1) - air) * 0.55;
      r[narrow] += air * h;
      l[narrow] += air * h * 0.4;
    }
    lid += (r[n - 1] - lid) * 0.72;
    out[i] = lid;
  }
  return out;
}

/**
 * Vocal folds as they really are: two pairs of soft masses on springs (after Steinecke and Herzel) that the breath pushes apart
 * and that slap back together. Their pitch, their roughness and the way they break up all come out by themselves. `wild` makes
 * the left and the right pair unlike each other and blows harder: from about 0.5 on they can't agree anymore and the voice
 * tears, drops an octave and roars, the way an animal's does. Nothing here repeats itself exactly.
 */
function cords(dur, freq, { wild = 0, push = 1 } = {}) {
  const n = N(dur), out = new Float32Array(n), F = fn(freq), W = fn(wild), P = fn(push);
  const m1 = 0.125, m2 = 0.025, k1 = 0.08, k2 = 0.008, kc = 0.025, d = 0.02, c1 = 0.24, c2 = 0.024, len = 1.4, rest = 0.05;
  const s = [0.01, 0, 0.005, 0, 0.011, 0, 0.004, 0], drift = wander(dur, 3.1), shake = wander(dur, 17), flutter = wander(dur, 61);
  let last = 0;
  for (let i = 0; i < n; i++) {
    const t = i / SR, w = W(t) * (1 + 0.25 * shake[i]), q = 1 - 0.5 * Math.min(1, Math.max(0, w));
    const f = F(t) * (1 + 0.03 * drift[i] + 0.012 * shake[i] + (0.004 + 0.02 * w) * flutter[i]);
    const ps = 0.008 * P(t) * (1 + 1.7 * w) * (1 + 0.12 * shake[i]);
    // (the model speaks at about 125 Hz by itself: its time runs slower or faster to change that)
    const h = 1000 / SR * f / 125 / 3;
    let least = 0;
    for (let sub = 0; sub < 3; sub++) {
      const a1 = rest + len * (s[0] + s[4]), a2 = rest + len * (s[2] + s[6]);
      least = Math.max(0, Math.min(a1, a2));
      const p1 = a1 > 0 ? ps * (1 - (least / a1) ** 2) : 0;
      for (let side = 0; side < 8; side += 4) {
        const z = side ? q : 1;
        const x1 = s[side], v1 = s[side + 1], x2 = s[side + 2], v2 = s[side + 3];
        const f1 = len * 0.25 * p1 - d * v1 - z * k1 * x1 - (a1 < 0 ? z * c1 * a1 / (2 * len) : 0) - z * kc * (x1 - x2);
        const f2 = -d * v2 - z * k2 * x2 - (a2 < 0 ? z * c2 * a2 / (2 * len) : 0) - z * kc * (x2 - x1);
        s[side + 1] = v1 + h * f1 * z / m1;
        s[side + 3] = v2 + h * f2 * z / m2;
        s[side] = x1 + h * s[side + 1];
        s[side + 2] = x2 + h * s[side + 3];
      }
    }
    const flow = 3.76 * Math.sqrt(ps / 0.008) * least;
    // the snap when they close is what a voice is made of; and breath hisses while they are open
    out[i] = (flow - last) * 14 + flow * (R() * 2 - 1) * (0.05 + 0.12 * w);
    last = flow;
    if (!(Math.abs(s[0]) < 5)) s.fill(0.004);
  }
  return out;
}

/**
 * A creature's voice (all new in 2.8.0; the settings of old still say the same): vocal folds in a throat. f0 is its pitch, scale how big
 * its throat is (below 1: bigger than a person's), growl how fast the flesh above the folds flaps, rasp, fry and jitter how
 * torn it is, breath how much air you hear. Big ones have a chest under it and a second, deeper throat that answers.
 */
function creature(dur, { f0, vowel = 'a', scale = 1, growl = 0, growlDepth = 0.6, jitter = 0.04, breath = 0.25, rasp = 0.3,
  drive: overdrive = 2, fry = 0.35 }) {
  const n = N(dur), F0 = fn(f0), length = 17 / scale, wild = Math.min(1, 0.25 + rasp * 0.75 + fry * 0.35 + jitter * 1.5);
  const mood = wander(dur, 1.7);
  const tear = t => wild * (0.8 + 0.35 * mood[Math.min(n - 1, Math.round(t * SR))]);
  const voice = tract(cords(dur, F0, { wild: tear, push: 1.25 }), vowel, length, breath * 0.05);
  const deep = tract(cords(dur, t => F0(t) * 0.52, { wild: t => Math.min(1, tear(t) * 1.15), push: 1.4 }), vowel, length * 1.35, breath * 0.03);
  const x = new Float32Array(n), v = nz(voice), b = nz(deep), flap = wander(dur, Math.max(3, fn(growl)(0) || 9)), chest = nz(lp(voice, 210)), G = fn(growl);
  let ph = R();
  for (let i = 0; i < n; i++) {
    const t = i / SR;
    let g = 1;
    if (growl) {
      ph += G(t) * (1 + 0.35 * flap[i]) / SR;
      // (the flesh above the folds slaps shut and lets go: not a smooth wave)
      const p = ph - Math.floor(ph);
      g = 1 - growlDepth * (p < 0.35 ? 1 - p / 0.35 : (p - 0.35) / 0.65 * 0.55) * (0.75 + 0.5 * R() * 0.3);
    }
    x[i] = (v[i] + b[i] * 0.55 * Math.min(1, 1 / scale - 0.35) + chest[i] * 0.5) * g;
  }
  const air = nz(tract(noise(dur, 'pink'), vowel, length, 0.02));
  const e = lp(v.map(Math.abs), 25);
  for (let i = 0; i < n; i++) x[i] += air[i] * breath * (0.25 + 1.4 * e[i]);
  return drive(x, overdrive * 0.9);
}

/**
 * Many throats singing together on these notes: a choir of the dead in a crypt. Every one of them has its own folds, its own
 * throat, comes in at its own time and drifts on its own.
 */
function choir(dur, freqs, { vowel = 'o', scale = 0.92, attack = 0.5, release = 1, breath = 0.14 } = {}) {
  const layers = [];
  for (const f of freqs) {
    for (let v = 0; v < 3; v++) {
      const late = v ? rr(0, 0.12) : 0, d = dur - late, drift = wander(d, rr(0.8, 2)), n = N(d), tune = [1, rr(0.988, 0.995), rr(1.004, 1.012)][v];
      const s = cords(d, t => f * tune * (1 + 0.007 * drift[Math.min(n - 1, Math.round(t * SR))]), { wild: rr(0.02, 0.12), push: rr(0.95, 1.15) });
      const y = nz(tract(s, vowel, 17 / scale * rr(0.93, 1.12), breath * 0.03)), up = attack * rr(0.7, 1.3), swellOf = wander(d, rr(0.5, 1.2));
      for (let i = 0; i < y.length; i++) {
        const t = i / SR;
        y[i] *= Math.min(1, t / up) * Math.min(1, Math.max(0, (d - t) / release)) * (0.75 + 0.25 * swellOf[i]);
      }
      layers.push([y, late, rr(0.6, 1)]);
    }
  }
  return nz(lp(mix(...layers), 2600));
}

/**
 * Whispers: breath in throats that keep changing their shape, rate syllables a second, with an s, a sh, a t or a k here and
 * there. No voice and no words: it only sounds as if something is speaking, close to your ear.
 */
function whisper(dur, { rate = 6, scale = 1, level = 1 } = {}) {
  const names = ['a', 'o', 'u', 'e', 'i', 'shut'], says = [], L = fn(level);
  for (let k = 0; k <= Math.ceil(dur * rate) + 1; k++) says.push(k % 2 ? TRACT[pick(names)] : TRACT[pick(['shut', 'i', 'u', 'shut'])]);
  const shape = t => {
    const u = t * rate, k = Math.min(says.length - 2, Math.floor(u)), s = Math.min(1, (u - k) * 1.8), e = s * s * (3 - 2 * s);
    return says[k].map((a, i) => a + (says[k + 1][i] - a) * e);
  };
  const n = N(dur), loud = wander(dur, rate * 1.4), src = noise(dur, 'pink');
  for (let i = 0; i < n; i++) src[i] *= 0.25 + Math.max(0, loud[i]);
  const said = tract(src, shape, 16 / scale, t => 0.22 * Math.max(0, loud[Math.min(n - 1, Math.round(t * SR))]));
  const layers = [[nz(said), 0, 1]];
  for (let k = 0, count = Math.round(dur * rate * 0.35); k < count; k++) {
    const len = rr(0.03, 0.12), f = pick([2100, 2900, 4300, 1500]);
    layers.push([nz(bp(noise(len, 'white', swell(len, rr(0.2, 0.5), 1.4, 1.6)), f * rr(0.9, 1.1), 2.2)), rr(0, Math.max(0.01, dur - len)), rr(0.06, 0.28)]);
  }
  return gain(nz(hp(mix(...layers), 280)), t => L(Math.min(t, dur)));
}

/**
 * Thunder, the way it comes about: a bolt is kilometres of crooked, white-hot air, and every bend of it gives off a shock wave
 * of its own. They all start at once, but the far ones arrive later and duller. near is how far away it comes down, in metres.
 */
function thunder(dur, { near = 160, crack = 1, roll = 1 } = {}) {
  const n = N(dur), out = new Float32Array(n), steps = 900;
  // the waves of a shock at eight distances: farther ones are longer and rounder
  const kinds = [];
  for (let k = 0; k < 8; k++) {
    const m = S(0.0035 + 0.0022 * k), w = new Float32Array(m + 40);
    for (let i = 0; i < m; i++) w[i] = 1 - 2 * i / m;
    kinds.push(lp(lp(w, 5200 / (1 + k * 0.9)), 5200 / (1 + k * 0.8)));
  }
  let x = near, y = 0, z = 0, dx = 0, dy = 0, first = 0;
  for (let k = 0; k < steps; k++) {
    // up into the cloud, and then along it
    const up = k < steps * 0.45;
    dx = dx * 0.72 + (R() - 0.5) * (up ? 1.1 : 1.5) + (up ? 0 : 0.16);
    dy = dy * 0.72 + (R() - 0.5) * (up ? 1.1 : 1.5);
    const len = 7.5, dz = up ? 0.9 : 0.12 * (R() - 0.4);
    x += dx * len;
    y += dy * len;
    z += dz * len;
    const d = Math.hypot(x, y, z), at = d / 343;
    if (!k) first = at;
    const o = S(at - first);
    if (o >= n || o < 0) continue;
    // a piece of it that lies across the way to you is louder than one that points at you
    const along = Math.abs(dx * x + dy * y + dz * z) / (Math.hypot(dx, dy, dz) * d + 1e-9), a = Math.pow(1 - along, 1.6) * Math.pow(near / d, 0.75) * rr(0.5, 1.2);
    const w = kinds[Math.min(7, Math.floor(d / 420))], g = a * (d < near * 1.6 ? crack : roll);
    for (let i = 0; i < w.length && o + i < n; i++) out[o + i] += w[i] * g;
  }
  // hills and the ground answer for a long time
  const land = place({ size: 90, secs: Math.min(3.8, dur * 0.95), dark: 700, soak: 0.3 }), far = convolve(out, land);
  const y0 = new Float32Array(n), body = nz(out), roar = nz(lp(far.subarray(0, n), 900));
  for (let i = 0; i < n; i++) y0[i] = body[i] + roar[i] * 1.1 * roll;
  const low = nz(lp(noise(dur, 'brown', t => Math.min(1, t / 0.08) * Math.exp(-t / (dur * 0.38))), 75));
  return drive(mix([y0, 0, 1], [low, 0, 0.35 * roll]), 1.9);
}

/** A bolt that strikes right next to you: a tearing hiss for a blink, then a crack like a cannon's. */
function lightningCrack(dur) {
  const tear = nz(gain(hp(mul(noise(0.05, 'white'), grains(0.05, 90, 1500, 6000, 0.6)), 900), t => (t / 0.05) ** 2));
  const bang = thunder(dur, { near: 26, crack: 1.3, roll: 0.55 });
  const sizzle = grains(dur * 0.6, 260, 1200, 5200, 2.4);
  return reverb(drive(mix([tear, 0, 0.4], [bang, 0.035, 1], [sizzle, 0.05, 0.22], [thump(0.9, 74, 29, 0.26, 0.05), 0.04, 0.75]), 2.1),
    { room: 0.72, wet: 0.16, tail: 0.8 });
}

/** One sound as loud as the other says, sample by sample. */
function mul(a, b) {
  const n = Math.min(a.length, b.length), y = new Float32Array(n);
  for (let i = 0; i < n; i++) y[i] = a[i] * b[i];
  return y;
}

/** A noise that boils: slow and fast turbulence on top of each other, like fire, wind or a cloud of dust. */
function boil(dur, color = 'pink', depth = 0.8) {
  const y = noise(dur, color), a = wander(dur, 5), b = wander(dur, 13), c = wander(dur, 37), d = wander(dur, 90);
  for (let i = 0; i < y.length; i++) y[i] *= Math.max(0, 1 + depth * (0.5 * a[i] + 0.4 * b[i] + 0.32 * c[i] + 0.22 * d[i]));
  return y;
}

/**
 * An explosion: the shock wave and its echo off the ground, the fire that boils up after it, a blow in the chest and what comes
 * down again. Too loud for any microphone, so it is a little torn.
 */
function explosion(dur, { size = 1, bright = 1, debris = 1 } = {}) {
  const wave = ms => {
    const n = N(ms * 5 / 1000), y = new Float32Array(n);
    for (let i = 0; i < n; i++) y[i] = (1 - i / S(ms / 1000)) * Math.exp(-1.6 * i / S(ms / 1000));
    return y;
  };
  const shock = mix([wave(6 * size), 0, 1], [lp(wave(9 * size), 900), rr(0.006, 0.011), 0.7], [lp(wave(13 * size), 380), rr(0.018, 0.03), 0.6]);
  const fire = nz(lp(boil(dur, 'pink', 1), t => 120 + 3400 * bright * Math.exp(-t / (0.09 * size)) + 420 * Math.exp(-t / (0.5 * size)), 0.8));
  const cloud = gain(fire, t => Math.min(1, t / 0.004) * (0.75 * Math.exp(-t / (0.11 * size)) + 0.4 * Math.exp(-t / (0.62 * size))));
  const deep = nz(gain(lp(boil(dur, 'brown', 0.7), 95), t => Math.min(1, t / 0.02) * Math.exp(-t / (0.6 * size))));
  const chest = thump(dur, 78, 27, 0.33 * size, 0.09);
  const down = rubble(dur * 0.7, Math.round(20 * debris) + 3, 0.45);
  const x = mix([nz(shock), 0, 1], [cloud, 0, 1.1], [deep, 0, 0.75], [chest, 0, 0.85], [down, 0.16, 0.2 * debris]);
  return reverb(drive(x, 2.6), { room: 0.82, wet: 0.2, tail: 1.2, dark: 1900 });
}

/** A heart, heard from inside the chest: two soft valves, flesh and the blood that rushes after them. */
function heartbeat() {
  const beat = (f, len) => {
    const muscle = ring(blow(16, 0.25), [[f, 0.5, 0.05 * len], [f * 1.62, 1.3, 0.036 * len], [f * 2.6, 1.4, 0.028 * len], [f * 3.9, 0.7, 0.02], [f * 6, 0.25, 0.012]], 0.4);
    return mix([nz(muscle), 0, 1], [nz(lp(boil(0.32, 'brown', 0.8), 120)), 0, 0.12]);
  };
  const rush = nz(gain(bp(boil(0.75, 'pink', 0.6), 210, 0.8), t => Math.exp(-(((t - 0.2) / 0.1) ** 2)) + 0.5 * Math.exp(-(((t - 0.5) / 0.09) ** 2))));
  return lp(drive(mix([beat(rr(51, 55), 1), 0, 1], [beat(rr(60, 65), 0.8), 0.27, 0.72], [rush, 0, 0.09]), 1.7), 420);
}

/**
 * Metal under strain: a gate, a chain or a ship's hull that sticks and slips, sticks and slips. Every slip is a tiny blow on iron.
 * rate is how often it slips a second (a number or a function of time).
 */
function groan(dur, f, { rate = 45, tau = 0.12, count = 26, wet = 0 } = {}) {
  const n = N(dur), x = new Float32Array(n), Rt = fn(rate), load = wander(dur, 2.4), grip = wander(dur, 9);
  let t = 0;
  while (t < dur) {
    const i = Math.min(n - 1, S(t)), a = Math.pow(0.55 + 0.45 * load[i], 1.5) * rr(0.5, 1);
    for (let k = 0; k < 24 && i + k < n; k++) x[i + k] += a * Math.sin(Math.PI * k / 24) * (0.7 + 0.6 * R());
    t += rr(0.82, 1.2) / Math.max(4, Rt(t) * (1 + 0.35 * grip[i]));
  }
  const y = nz(ring(x, plate(f, count, tau, 0.9), dur + tau * 2));
  return wet ? reverb(y, { room: 0.9, wet, tail: 1 }) : y;
}

/** Wind that howls through a gap: the faster it goes, the higher and the louder it sings, and it never holds a tone. */
function howl(dur, lo = 180, hi = 520, q = 14) {
  const gust = wander(dur, 1.1), eddy = wander(dur, 6), n = N(dur), src = boil(dur, 'pink', 0.5);
  const speed = t => {
    const i = Math.min(n - 1, Math.round(t * SR));
    return Math.max(0.05, 0.5 + 0.4 * gust[i] + 0.1 * eddy[i]);
  };
  const y = mix([bp(src, t => lo + (hi - lo) * speed(t), q), 0, 1], [bp(src, t => (lo + (hi - lo) * speed(t)) * 1.51, q * 0.8), 0, 0.4], [bp(src, t => lo * 0.6 * (0.6 + speed(t)), 2), 0, 0.5]);
  return nz(gain(y, t => speed(t) ** 2.2));
}

/** Fire: gas roaring up, and wood that cracks in it. */
function blaze(dur, crackles = 40) {
  const roar = lp(hp(boil(dur, 'brown', 1), 45), 520);
  const snaps = [];
  for (let k = 0; k < crackles * dur; k++) snaps.push([resample(grains(0.02, ri(2, 7), 900, 3800, 2), rr(0.6, 1.3)), rr(0, dur), Math.pow(R(), 2.5) + 0.05]);
  return nz(mix([nz(roar), 0, 1], [nz(lp(boil(dur, 'pink', 1), 1500)), 0, 0.3], ...snaps.map(([s, at, a]) => [s, at, a * 0.55])));
}

// ================================================================== the sounds

/** Every sound: its name (the Minecraft sound whose job it does), settings and how to make it. */
const SOUNDS = {};

/**
 * opts: variants (how many takes; the game picks one at random each time), peak (how loud its loudest moment is,
 * up to 1), stream (long sounds the game plays while loading).
 */
function def(key, opts, make) {
  SOUNDS[key] = { opts, make };
}

// ------------------------------------------------ small tools for the sounds below

/** Something heavy that hits the ground: a dead blow you feel, with dirt in it. size 1 is a man, 2 a horse, 0.3 a fist. */
function thud(size = 1, hard = 0.4) {
  const f = 62 / Math.pow(size, 0.55), len = 0.05 + 0.035 * size;
  const body = ring(blow(3 + 9 * size * (1 - hard), 0.3), [[f, 1, len], [f * 1.58, 0.75, len * 0.7], [f * 2.31, 0.5, len * 0.5], [f * 3.6, 0.3, len * 0.33], [f * 5.4, 0.18, 0.012]], 0.25 + 0.3 * size);
  return nz(mix([nz(body), 0, 1], [thump(0.3 + 0.3 * size, f * 1.7, f * 0.62, 0.055 + 0.06 * size, 0.03), 0, 0.55],
    [nz(lp(noise(0.12 + 0.1 * size, 'pink', hit(0.002, 0.018 + 0.02 * size)), 500 + 1500 * hard)), 0, 0.4], [grains(0.05 + 0.07 * size, Math.round(10 + 22 * hard), 500, 2600, 2), 0, 0.12 + 0.2 * hard]));
}

/** A deep blow that everything shakes with. */
const quake = (dur = 1.1, size = 1) => drive(mix([thump(dur, 96, 27, 0.32 * size, 0.06), 0, 1], [thud(2.2 * size, 0.2), 0, 0.8],
  [nz(gain(lp(boil(dur, 'brown', 0.9), 110), hit(0.012, 0.3 * size))), 0, 0.6]), 1.9);

/** A string of gut or wire, plucked: it goes round and round and loses its highs as it goes. */
function pluck(dur, f, { bright = 0.5, tau = 0.5, body = 1 } = {}) {
  const n = N(dur), out = new Float32Array(n), d = SR / f - 0.5, cap = Math.ceil(d) + 2, line = new Float32Array(cap), at = 0.17, loss = Math.exp(-1 / (tau * f));
  for (let i = 0; i < cap; i++) line[i] = (R() * 2 - 1) * (i < cap * at ? 1 : 0.35);
  let w = 0, z = 0, z2 = 0;
  for (let i = 0; i < n; i++) {
    let p = w - d;
    if (p < 0) p += cap;
    const k = Math.floor(p), v = line[k] + (line[(k + 1) % cap] - line[k]) * (p - k);
    z += (v - z) * (0.25 + 0.7 * bright);
    line[w] = z * loss;
    if (++w === cap) w = 0;
    z2 += (z - z2) * 0.5;
    out[i] = z2 * (i < 60 ? i / 60 : 1);
  }
  const box = ring(out, [[104, 0.25, 0.02], [196, 0.2, 0.016], [310, 0.12, 0.01]].map(([a, b, c]) => [a * body, b, c]), dur);
  return nz(mix([nz(out), 0, 1], [nz(box), 0, 0.35], [wood(0.7), 0, 0.12]));
}

/** A war horn: rough lips on a long, bent tube, a few players who are never quite together. The harder they blow, the more it tears. */
function horns(dur, root, { steps = [0, 7, 12], bright = 1, attack = 0.05 } = {}) {
  const layers = [];
  for (const s of steps) for (let k = 0; k < 2; k++) {
    const late = rr(0, 0.03), d = dur - late, f = root * Math.pow(2, s / 12) * rr(0.994, 1.006), drift = wander(d, 3), n = N(d), spit = wander(d, 30);
    const lips = folds(d, t => f * (1 + 0.004 * drift[Math.min(n - 1, Math.round(t * SR))] - 0.03 * Math.exp(-t / 0.04)), 0.5, R());
    const air = noise(d, 'pink');
    for (let i = 0; i < n; i++) lips[i] = lips[i] * (1 + 0.12 * spit[i]) + air[i] * 0.05;
    const open = t => f * (1.3 + 7.5 * bright * Math.min(1, t / (attack * 1.4)) * Math.exp(-t / (dur * 0.45)));
    const y = mix([lp(lips, open, 0.9), 0, 1], [bp(lips, 460, 1.4), 0, 0.5], [bp(lips, 1150, 2), 0, 0.22 * bright]);
    layers.push([gain(drive(y, 2.3), t => Math.min(1, t / attack) * Math.pow(Math.max(0, 1 - t / d), 0.9)), late, rr(0.7, 1) / Math.pow(1.03, s)]);
  }
  layers.push([thump(dur, root * 0.52, root * 0.5, dur * 0.4, 0.05), 0, 0.5]);
  return nz(mix(...layers));
}

/** A blade or a wing through the air: the air behind it curls and flutters, and it passes. */
function slash(dur, top = 1500, { low = 260, when = 0.42, body = 0.5 } = {}) {
  const v = t => Math.exp(-(((t / dur - when) / 0.17) ** 2)), src = boil(dur, 'pink', 0.55), deep = boil(dur, 'brown', 0.6);
  return nz(mix([gain(bp(src, t => low + (top - low) * v(t), 1.5), t => v(t) ** 1.5), 0, 1], [gain(bp(src, t => (low + (top - low) * v(t)) * 2.1, 2.2), t => v(t) ** 2.4), 0, 0.28],
    [gain(lp(deep, 260), t => v(t) ** 1.2), 0, body]));
}

/** A breath: in (it ends in a gasp) or out. */
function breath(dur, inward = false, size = 1) {
  const src = boil(dur, 'pink', 0.35), y = tract(src, inward ? throatMorph('shut', 'a', dur * 0.8) : throatMorph('a', 'u', dur), 17 * size, 0.12);
  return nz(gain(hp(y, 160), inward ? swell(dur, 0.78, 1.6, 0.9) : swell(dur, 0.18, 0.8, 1.7)));
}

/** A struck bowl or bell of old bronze: f its strike tone. The two halves of it never ring quite alike, so it beats. */
function bronze(dur, f, { tau = 1.4, soft = 0.5, deep = 0.5 } = {}) {
  const modes = [];
  for (const [q, a, t] of [[0.5, deep, 1.5], [1, 1, 1], [1.183, 0.55, 0.8], [1.506, 0.35, 0.6], [2, 0.42, 0.5], [2.514, 0.2, 0.33], [2.662, 0.16, 0.3], [3.011, 0.14, 0.24], [4.166, 0.1, 0.16], [5.433, 0.07, 0.11], [6.8, 0.05, 0.08]]) {
    for (const d of [-1, 1]) modes.push([f * q * (1 + d * rr(0.0006, 0.0022)), a * rr(0.4, 0.65), tau * t * rr(0.85, 1.1)]);
  }
  const y = ring(blow(0.6 + 3.2 * soft, 0.25), modes, dur);
  return nz(mix([nz(y), 0, 1], [wood(0.5), 0, 0.16 * (1 - soft)], [thud(0.4, 0.2), 0, 0.12]));
}

/** Glass, thick and dark: panes that crack and fall apart. */
function shards(dur, count = 26, f = 900) {
  const layers = [];
  for (let k = 0; k < count; k++) {
    const hz = f * Math.pow(4.2, R()), tau = rr(0.012, 0.07), modes = [1, 2.32, 3.9, 5.4].map((q, i) => [hz * q * rr(0.96, 1.05), 1 / (1 + i), tau / (1 + i * 0.5)]);
    layers.push([ring(blow(0.15, 0.9), modes, tau * 6), dur * Math.pow(R(), 1.7), Math.pow(R(), 1.5) + 0.08]);
  }
  return nz(mix([grains(0.05, 60, 1100, 4800, 1.2), 0, 0.7], [nz(mix(...layers)), 0, 0.8]));
}

// ------------------------------------------------ notes: they keep Minecraft's tuning, so the plugin's tunes stay in key

// (all in F#, like Minecraft's: a gut string, a church bell, a struck bowl, an old piano, a hollow bone, a dry knock, a war drum)
def('block.note_block.bass', { peak: 0.9, tuned: true }, () => drive(mix([pluck(1.1, note('F#2'), { bright: 0.35, tau: 0.42 }), 0, 1], [thud(0.5, 0.2), 0, 0.3]), 1.5));

def('block.note_block.bell', { peak: 0.85, tuned: true }, () => reverb(bronze(3.0, note('F#4'), { tau: 1.5, soft: 0.35, deep: 0.6 }), { room: 0.88, wet: 0.3, tail: 1.6 }));

def('block.note_block.chime', { peak: 0.8, tuned: true }, () => {
  const f = note('F#4'), modes = [];
  for (const [q, a, t] of [[0.5, 0.4, 1.3], [1, 1, 1.4], [2.71, 0.3, 0.5], [5.15, 0.09, 0.2]]) for (const d of [0.9988, 1.0012]) modes.push([f * q * d, a * 0.5, t]);
  return reverb(mix([nz(ring(blow(2.4, 0.2), modes, 2.6)), 0, 1], [thud(0.3, 0.1), 0, 0.2]), { room: 0.85, wet: 0.3, tail: 1.3 });
});

def('block.note_block.pling', { peak: 0.85, tuned: true }, () => {
  const f = note('F#3'), modes = [];
  for (let k = 1; k <= 14; k++) for (const d of [0.9994, 1.0007]) modes.push([f * k * Math.sqrt(1 + 0.00045 * k * k) * d, Math.abs(Math.sin(k * 0.42)) / Math.pow(k, 1.15) * 0.5, 0.95 / Math.pow(k, 0.65)]);
  return reverb(mix([nz(ring(blow(2.8, 0.3), modes, 1.9)), 0, 1], [wood(1.6), 0, 0.12]), { room: 0.75, wet: 0.24, tail: 0.9 });
});

def('block.note_block.bit', { peak: 0.6, tuned: true }, () => {
  const f = note('F#3');
  return mix([nz(ring(blow(0.8, 0.5), [[f, 1, 0.07], [f * 2.24, 0.5, 0.035], [f * 3.95, 0.3, 0.02], [f * 6.1, 0.16, 0.012]], 0.4)), 0, 1], [bone(0.7), 0, 0.3]);
});

def('block.note_block.hat', { variants: 3, peak: 0.6 }, () => mix([bone(rr(0.75, 1)), 0, 0.8], [wood(0.45), 0.001, 0.6]));

def('block.note_block.basedrum', { peak: 0.9 }, () => {
  const f = 47, skin = ring(blow(5, 0.4), [1, 1.59, 2.14, 2.3, 2.65, 2.92, 3.5].map((q, i) => [f * q, 1 / (1 + i * 0.6), 0.24 / (1 + i * 0.55)]), 0.8);
  return reverb(drive(mix([nz(skin), 0, 1], [thump(0.6, 118, 44, 0.16, 0.03), 0, 0.8], [wood(1.3), 0, 0.16], [grains(0.03, 14, 700, 2400, 2), 0, 0.1]), 1.9), { room: 0.78, wet: 0.2, tail: 0.7 });
});

// ------------------------------------------------ menus

def('ui.button.click', { variants: 3, peak: 0.5 }, () => mix([bone(rr(0.8, 1.05)), 0, 0.7], [stone(0.16, { grit: 0.2 }), 0.002, 0.5]));

// horns over a battlefield, war drums and the dead singing under them
def('ui.toast.challenge_complete', { peak: 0.9 }, () => {
  const D = note('D2'), layers = [
    [horns(0.5, D, { steps: [0, 7, 12], bright: 0.7 }), 0, 0.6], [horns(0.5, D * Math.pow(2, 3 / 12), { steps: [0, 7, 12], bright: 0.8 }), 0.3, 0.6],
    [horns(2.3, D, { steps: [0, 7, 12, 15], bright: 1.1 }), 0.62, 1], [choir(2.2, [note('D3'), note('F3'), note('A3'), note('D#4')], { attack: 0.2, release: 1.2 }), 0.62, 0.4]];
  for (const at of [0, 0.3, 0.62]) layers.push([quake(0.9, 0.8), at, 0.85]);
  layers.push([rubble(1.4, 12, 0.3), 0.7, 0.08]);
  return reverb(mix(...layers), { room: 0.92, wet: 0.32, tail: 1.6 });
});

// ------------------------------------------------ rewards and magic

def('entity.player.levelup', { peak: 0.85 }, () => reverb(mix([horns(1.7, note('D2'), { steps: [0, 7, 12, 15], bright: 0.8 }), 0, 0.8], [quake(1.2), 0, 0.9],
  [breath(1.1, false, 1.6), 0.05, 0.25], [iron(1.2, 92, { tau: 0.7, rust: 0.5 }), 0, 0.14]), { room: 0.88, wet: 0.3, tail: 1.3 }));

// taken in, and swallowed
def('entity.experience_orb.pickup', { peak: 0.6 }, () => mix([breath(0.24, true, 1.2), 0, 0.5], [gore(0.12, 5, 1.6), 0.2, 0.5], [thud(0.5, 0.1), 0.22, 0.7]));

def('entity.illusioner.cast_spell', { peak: 0.85 }, () => reverb(mix([quake(1.0, 0.8), 0, 0.9], [groan(1.2, 74, { rate: t => 70 - 30 * t, tau: 0.35 }), 0, 0.42],
  [whisper(1.3, { rate: 8, level: t => Math.exp(-t / 0.55) }), 0.02, 0.4], [slash(0.45, 1100, { when: 0.2 }), 0, 0.4]), { room: 0.9, wet: 0.34, tail: 1.3 }));

// a chant from something that isn't human
def('entity.evoker.cast_spell', { peak: 0.8 }, () => {
  const d = 1.3, voice = gain(creature(d, { f0: glide(58, 74, 1.0), vowel: throatMorph('o', 'a', 0.9), scale: 0.6, breath: 0.5, rasp: 0.4, drive: 1.7, fry: 0.5 }), swell(d, 0.55, 1.2, 1.4));
  return reverb(mix([voice, 0, 0.9], [choir(d, [note('D2'), note('G#2')], { attack: 0.3, release: 0.7 }), 0, 0.35], [whisper(d, { rate: 9, level: swell(d, 0.5, 1.2, 1.4) }), 0, 0.4]), { room: 0.9, wet: 0.36, tail: 1.1 });
});

// something heavy is dragged closer, faster and faster
def('entity.evoker.prepare_attack', { peak: 0.8 }, () => {
  const d = 1.5;
  return reverb(mix([gain(groan(d, 66, { rate: t => 22 * Math.pow(6, t / d), tau: 0.2 }), swell(d, 0.88, 1.3, 0.6)), 0, 0.9], [gain(howl(d, 160, 620), swell(d, 0.88, 1.6, 0.6)), 0, 0.4],
    [whisper(d, { rate: 10, level: swell(d, 0.88, 1.8, 0.6) }), 0, 0.4]), { room: 0.85, wet: 0.3, tail: 0.9 });
});

def('entity.illusioner.mirror_move', { variants: 3, peak: 0.8 }, () => {
  const gasp = suck(mix([breath(0.25, false), 0, 1], [groan(0.3, 90, { rate: 60 }), 0, 0.5]), 0.3), at = gasp.length / SR - 0.03;
  return reverb(mix([gasp, 0, 0.7], [slash(0.35, 900, { when: 0.15 }), at, 0.7], [thud(0.8, 0.1), at, 0.6], [whisper(0.6, { rate: 9, level: t => Math.exp(-t / 0.25) }), at, 0.3]), { room: 0.85, wet: 0.32, tail: 0.8 });
});

def('block.enchantment_table.use', { peak: 0.75 }, () => {
  const d = 1.6;
  return reverb(mix([choir(d, [note('A2'), note('E3'), note('A#3')], { attack: 0.35, release: 0.9 }), 0, 0.6], [whisper(d, { rate: 7, level: swell(d, 0.4, 1.2, 1.4) }), 0, 0.55],
    [gain(groan(d, 52, { rate: 16, tau: 0.25 }), swell(d, 0.3, 1.2, 1.5)), 0, 0.4]), { room: 0.92, wet: 0.36, tail: 1.1 });
});

// it charges right past you
def('entity.vex.charge', { peak: 0.8 }, () => {
  const d = 0.95, snarl = creature(d, { f0: glide(120, 210, d * 0.8), vowel: throatMorph('o', 'a', d), scale: 0.95, growl: 21, growlDepth: 0.4, breath: 0.5, rasp: 0.75, drive: 2.4, fry: 0.4 });
  return reverb(passBy(gain(mix([snarl, 0, 0.8], [nz(bp(boil(d, 'pink', 0.7), 700, 0.8)), 0, 0.5]), swell(d, 0.65, 1.2, 1.5)), { speed: 20, miss: 1.5, when: 0.6 }), { room: 0.75, wet: 0.24, tail: 0.7 });
});

// death lets go: the world is sucked in, a bell tolls, and those who stay behind sing
def('item.totem.use', { peak: 0.9 }, () => {
  const inhale = suck(mix([breath(0.35, false, 1.5), 0, 1], [bronze(0.4, note('C3'), { tau: 0.2 }), 0, 0.5]), 0.3), at = inhale.length / SR - 0.03;
  return reverb(mix([inhale, 0, 0.6], [bronze(3.0, note('C3'), { tau: 1.7, deep: 0.8 }), at, 0.9], [choir(2.8, [note('C3'), note('D#3'), note('G3')], { attack: 0.18, release: 1.5 }), at, 0.45],
    [quake(1.3), at, 0.9]), { room: 0.94, wet: 0.36, tail: 1.8 });
});

// ------------------------------------------------ power: coming on, going off, chosen

// a stone gate grinds open somewhere below, something breathes behind it, and it slams
def('block.beacon.activate', { peak: 0.8 }, () => {
  const d = 2.2, drag = nz(gain(lp(mix([nz(boil(d, 'brown', 1)), 0, 1], [grains(d, 700, 260, 1500, 1), 0, 0.7]), t => 260 + 700 * t / d), env([[0, 0], [0.1, 1], [1.45, 0.9], [1.6, 0], [d, 0]])));
  return reverb(mix([drag, 0, 0.9], [gain(groan(d, 48, { rate: t => 13 + 16 * t, tau: 0.3 }), env([[0, 0], [0.4, 0.7], [1.5, 1], [1.7, 0], [d, 0]])), 0, 0.6],
    [gain(breath(1.5, true, 1.9), 1), 0.1, 0.35], [stone(1.7), 1.55, 0.9], [quake(0.9, 0.9), 1.55, 0.8]), { room: 0.9, wet: 0.32, tail: 1.2 });
});

def('block.beacon.deactivate', { peak: 0.8 }, () => {
  const d = 1.9;
  return reverb(mix([gain(groan(d, 60, { rate: t => 60 * Math.pow(0.18, t / d), tau: 0.3 }), env([[0, 0], [0.03, 1], [1.2, 0.6], [d, 0]])), 0, 0.9], [breath(1.5, false, 1.9), 0.05, 0.6],
    [nz(gain(lp(boil(d, 'brown', 0.8), 120), swell(d, 0.1, 1, 1.4))), 0, 0.6], [stone(1.2), 1.3, 0.4]), { room: 0.88, wet: 0.3, tail: 1.0 });
});

// the lock of something that should have stayed shut
def('block.beacon.power_select', { peak: 0.85 }, () => reverb(mix([iron(1.6, 58, { tau: 0.8, rust: 0.6 }), 0, 0.8], [iron(1.3, 83, { tau: 0.5, rust: 0.5 }), 0.085, 0.5], [quake(1.1, 0.9), 0, 0.9],
  [breath(0.9, false, 1.5), 0.05, 0.25]), { room: 0.9, wet: 0.32, tail: 1.2 }));

def('block.beacon.ambient', { peak: 0.6 }, () => {
  const d = 3.4;
  return gain(mix([howl(d, 90, 230, 9), 0, 0.55], [nz(lp(boil(d, 'brown', 0.8), 130)), 0, 1], [gain(groan(d, 41, { rate: 7, tau: 0.4 }), swell(d, 0.5, 1.5, 1.5)), 0, 0.4], [whisper(d, { rate: 4, scale: 0.8 }), 0, 0.12]),
    env([[0, 0], [0.6, 1], [d - 0.9, 1], [d, 0]]));
});

// from the bottom of the sea
def('block.conduit.activate', { peak: 0.8 }, () => {
  const d = 2.4, whale = gain(creature(d, { f0: glide(38, 66, 1.8), vowel: throatMorph('u', 'o', d), scale: 0.42, breath: 0.1, rasp: 0.05, fry: 0.1, jitter: 0.02, drive: 1.2 }), swell(d, 0.6, 1.2, 1.4));
  return reverb(lp(mix([whale, 0, 0.9], [bubbles(1.9, 46, 220, 900), 0.05, 0.4], [nz(lp(boil(d, 'brown', 0.8), 150)), 0, 0.6], [quake(1.0, 0.8), 1.3, 0.5]), 1500), { room: 0.94, wet: 0.42, tail: 1.3 });
});

def('block.conduit.deactivate', { peak: 0.8 }, () => {
  const d = 2.0, whale = gain(creature(d, { f0: glide(62, 34, d), vowel: throatMorph('o', 'u', d), scale: 0.42, breath: 0.1, rasp: 0.08, fry: 0.15, drive: 1.2 }), swell(d, 0.12, 1, 1.5));
  return reverb(lp(mix([whale, 0, 0.9], [bubbles(1.3, 26, 180, 600), 0, 0.35], [nz(gain(lp(boil(d, 'brown', 0.8), 140), swell(d, 0.1, 1, 1.5))), 0, 0.7]), 1300), { room: 0.92, wet: 0.4, tail: 1.0 });
});

def('block.respawn_anchor.charge', { peak: 0.85 }, () => mix([stone(1.4), 0, 0.9], [quake(0.6, 0.6), 0, 0.8], [gain(groan(0.7, 70, { rate: t => 40 + 130 * t, tau: 0.12 }), swell(0.7, 0.7, 1.1, 1)), 0.02, 0.5], [iron(0.7, 110, { tau: 0.25 }), 0, 0.25]));

def('block.respawn_anchor.deplete', { peak: 0.85 }, () => reverb(mix([rubble(1.0, 22, 0.7), 0, 0.8], [quake(0.9, 0.8), 0, 0.9], [breath(1.0, false, 1.8), 0.05, 0.3]), { room: 0.82, wet: 0.24, tail: 0.8 }));

// Void: the ground is gone, and something down there whispers
def('block.end_portal_frame.fill', { peak: 0.9 }, () => reverb(mix([quake(1.4, 1.3), 0, 1.1], [stone(2), 0, 0.5], [gain(howl(1.3, 70, 260, 8), t => Math.exp(-t / 0.5)), 0, 0.5],
  [whisper(1.3, { rate: 9, level: t => Math.exp(-t / 0.45) }), 0.04, 0.4], [gain(groan(1.2, 44, { rate: 24, tau: 0.4 }), t => Math.exp(-t / 0.4)), 0, 0.4]), { room: 0.93, wet: 0.36, tail: 1.3 }));

def('block.end_portal.spawn', { peak: 0.9 }, () => {
  const d = 4.5;
  return reverb(mix([explosion(2.6, { size: 1.4, bright: 0.5, debris: 1.2 }), 0, 1], [choir(d - 0.3, [note('A1'), note('A2'), note('C3'), note('E3'), note('F3')], { attack: 1.1, release: 1.8 }), 0.2, 0.6],
    [gain(howl(d, 90, 340, 10), swell(d, 0.4, 1.2, 1.4)), 0, 0.45], [whisper(2.8, { rate: 7, level: swell(2.8, 0.4, 1.3, 1.4) }), 1.1, 0.35]), { room: 0.95, wet: 0.36, tail: 2 });
});

// ------------------------------------------------ crystal and glass

const CRYSTAL = [261.6, 311.1, 349.2, 392, 415.3, 466.2];

// (an ability is ready again) a bowl of black bronze, struck softly in an empty room
def('block.amethyst_block.chime', { variants: 3, peak: 0.7 }, () => reverb(mix([bronze(1.7, pick(CRYSTAL) / 2, { tau: 0.75, soft: 0.8, deep: 0.5 }), 0, 1], [breath(0.7, false, 1.4), 0, 0.14], [thud(0.4, 0.05), 0, 0.3]),
  { room: 0.88, wet: 0.36, tail: 1.1 }));

def('block.amethyst_block.resonate', { peak: 0.7 }, () => reverb(mix([bronze(2.6, 110, { tau: 1.5, soft: 0.9, deep: 0.9 }), 0, 1], [whisper(1.5, { rate: 5, level: swell(1.5, 0.3, 1.2, 1.5) }), 0.05, 0.22], [thud(0.9, 0.05), 0, 0.35]),
  { room: 0.93, wet: 0.4, tail: 1.3 }));

def('block.amethyst_cluster.break', { peak: 0.8 }, () => reverb(mix([shards(0.4, 22, 620), 0, 0.8], [stone(0.7), 0, 0.8], [thud(0.6, 0.3), 0, 0.5]), { room: 0.8, wet: 0.26, tail: 0.7 }));

def('block.amethyst_cluster.place', { peak: 0.7 }, () => reverb(mix([stone(0.4), 0, 0.9], [shards(0.12, 6, 520), 0, 0.35], [thud(0.4, 0.2), 0, 0.4]), { room: 0.78, wet: 0.24, tail: 0.6 }));

def('block.glass.break', { variants: 2, peak: 0.85 }, () => reverb(mix([shards(0.6, 38, 760), 0, 1], [stone(0.8), 0, 0.5], [thud(0.8, 0.4), 0, 0.6], [grains(0.5, 80, 900, 3600, 2), 0.03, 0.3]), { room: 0.72, wet: 0.2, tail: 0.6 }));

def('entity.item.break', { variants: 2, peak: 0.8 }, () => mix([bone(1.3), 0, 1], [wood(0.7), 0.006, 0.7], [grains(0.16, 34, 600, 3000, 2), 0.004, 0.4], [bone(0.8), 0.045, 0.4]));

def('entity.splash_potion.break', { peak: 0.85 }, () => reverb(mix([shards(0.3, 14, 900), 0, 0.6], [gore(0.4, 14, 1.1), 0.01, 0.7], [nz(gain(hp(boil(0.8, 'white', 0.6), 1400), t => Math.exp(-t / 0.22))), 0.03, 0.22], [thud(0.6, 0.2), 0, 0.5]),
  { room: 0.7, wet: 0.2, tail: 0.6 }));

// a frozen lake that gives way under you
def('entity.player.hurt_freeze', { peak: 0.85 }, () => reverb(mix([gain(groan(0.8, 210, { rate: t => 150 * Math.exp(-t * 3) + 14, tau: 0.035, count: 30 }), t => Math.exp(-t / 0.3)), 0, 0.8], [shards(0.3, 12, 1000), 0, 0.35],
  [stone(1.1), 0, 0.8], [quake(0.7, 0.5), 0, 0.6]), { room: 0.86, wet: 0.32, tail: 0.9 }));

// ------------------------------------------------ blasts and booms

def('entity.generic.explode', { variants: 3, peak: 0.95 }, () => explosion(2.4, { size: rr(0.95, 1.2), bright: rr(0.8, 1.1), debris: 1.2 }));

def('entity.dragon_fireball.explode', { peak: 0.95 }, () => mix([explosion(2.0, { size: 0.9, bright: 1.1, debris: 0.5 }), 0, 1], [gain(blaze(1.7, 26), t => Math.min(1, t / 0.05) * Math.exp(-t / 0.55)), 0.03, 0.6],
  [gain(creature(1.2, { f0: glide(70, 46, 1.2), vowel: 'o', scale: 0.55, growl: 24, breath: 0.5, rasp: 0.7, drive: 2.6 }), swell(1.2, 0.15, 1, 1.5)), 0.04, 0.35]));

def('entity.firework_rocket.blast', { peak: 0.9 }, () => reverb(mix([explosion(0.9, { size: 0.35, bright: 1.1, debris: 0.3 }), 0, 1], [thud(0.9, 0.5), 0, 0.5]), { room: 0.9, wet: 0.24, tail: 1.0 }));

def('entity.firework_rocket.large_blast', { peak: 0.95 }, () => reverb(explosion(1.7, { size: 0.75, bright: 0.9, debris: 0.6 }), { room: 0.95, wet: 0.3, tail: 1.4 }));

def('entity.firework_rocket.launch', { peak: 0.8 }, () => mix([away(gain(blaze(1.1, 60), swell(1.1, 0.08, 1, 1.3)), { speed: 38 }), 0, 1], [thud(0.8, 0.5), 0, 0.7], [grains(0.12, 40, 700, 3200, 2), 0, 0.3]));

def('entity.firework_rocket.twinkle', { peak: 0.7 }, () => reverb(mix([gain(blaze(1.7, 90), t => Math.exp(-t / 0.7)), 0, 1], [rubble(1.4, 14, 0.16), 0.1, 0.35]), { room: 0.85, wet: 0.26, tail: 0.9 }));

def('entity.wither.break_block', { peak: 0.95 }, () => reverb(drive(mix([explosion(1.2, { size: 0.6, bright: 0.7, debris: 0 }), 0, 0.8], [stone(2.2), 0, 1], [rubble(1.1, 30, 0.8), 0.03, 0.8], [quake(1.0), 0, 0.8]), 1.8), { room: 0.82, wet: 0.22, tail: 0.8 }));

// a roar so deep that it is only pressure: it hits your chest, and the cave throws it back
def('entity.warden.sonic_boom', { peak: 0.95 }, () => {
  const roar = creature(1.6, { f0: glide(64, 30, 1.2), vowel: throatMorph('a', 'u', 1.4), scale: 0.4, growl: 19, growlDepth: 0.5, breath: 0.5, rasp: 0.9, fry: 0.7, drive: 3.2 });
  return reverb(mix([explosion(1.6, { size: 0.9, bright: 0.7, debris: 0.2 }), 0, 1], [gain(roar, t => Math.min(1, t / 0.01) * Math.exp(-t / 0.5)), 0, 0.75], [quake(1.6, 1.4), 0, 0.9], [gain(howl(1.3, 90, 420, 9), t => Math.exp(-t / 0.35)), 0.03, 0.3]),
    { room: 0.94, wet: 0.36, tail: 1.6 });
});

def('entity.lightning_bolt.impact', { variants: 2, peak: 0.95 }, () => lightningCrack(1.3));

def('entity.lightning_bolt.thunder', { variants: 2, peak: 0.95 }, () => thunder(rr(4.2, 4.9), { near: rr(120, 260) }));

def('item.trident.thunder', { peak: 0.95 }, () => mix([lightningCrack(1.1), 0, 0.95], [thunder(3.6, { near: 90, crack: 0.6 }), 0.04, 0.8]));

// ------------------------------------------------ fire, ice, water, slime

def('entity.blaze.shoot', { variants: 2, peak: 0.85 }, () => reverb(mix([explosion(0.6, { size: 0.28, bright: 0.6, debris: 0 }), 0, 0.7], [away(gain(blaze(1.1, 50), swell(1.1, 0.07, 1, 1.2)), { speed: 22 }), 0.01, 1], [thud(0.9, 0.2), 0, 0.5]),
  { room: 0.72, wet: 0.16, tail: 0.6 }));

def('item.firecharge.use', { peak: 0.85 }, () => mix([gain(blaze(1.0, 60), env([[0, 0], [0.09, 1, 1.4], [1.0, 0, 0.5]])), 0, 1], [nz(gain(lp(boil(0.5, 'pink', 0.5), glide(300, 2400, 0.12)), hit(0.05, 0.1))), 0, 0.6], [thud(0.9, 0.1), 0.05, 0.6]));

def('block.fire.extinguish', { variants: 2, peak: 0.7 }, () => mix([nz(gain(hp(boil(1.0, 'white', 0.7), t => 900 + 1400 * t), hit(0.008, 0.24))), 0, 0.8], [nz(gain(lp(boil(0.9, 'pink', 0.9), 700), hit(0.01, 0.2))), 0, 0.6], [gain(blaze(0.5, 120), t => Math.exp(-t / 0.1)), 0, 0.5]));

/** Something falls into deep, black water. */
const plunge = (dur, size) => reverb(mix([nz(gain(lp(boil(dur, 'white', 0.8), t => 2600 * Math.exp(-t / 0.12) + 350), hit(0.003, 0.13 * size))), 0, 1], [thud(1.1 * size, 0.1), 0, 0.8], [gore(dur * 0.45, 12, 1.4), 0.01, 0.4],
  [bubbles(dur * 0.9, Math.round(34 * size), 180, 900, 1.3), 0.06, 0.55]), { room: 0.8, wet: 0.22, tail: 0.7 });

def('entity.player.splash', { variants: 2, peak: 0.85 }, () => plunge(1.1, 1));

def('entity.puffer_fish.blow_up', { peak: 0.85 }, () => mix([gain(groan(0.7, 80, { rate: t => 24 + 90 * t, tau: 0.05 }), swell(0.7, 0.8, 1, 1)), 0, 0.7], [gore(0.6, 18, 1.8), 0.05, 0.6], [quake(0.6, 0.5), 0.52, 0.9]));

def('entity.elder_guardian.ambient', { peak: 0.75 }, () => {
  const d = 2.4;
  return reverb(gain(creature(d, { f0: glide(52, 38, d), vowel: throatMorph('u', 'o', d), scale: 0.5, breath: 0.3, rasp: 0.25, fry: 0.3, drive: 1.4 }), swell(d, 0.4, 1.2, 1.3)), { room: 0.93, wet: 0.42, tail: 1.2 });
});

def('entity.slime.squish', { peak: 0.85 }, () => mix([gore(0.3, 16, 1.2), 0, 1], [thud(1, 0.05), 0, 0.8]));

def('block.brewing_stand.brew', { peak: 0.75 }, () => reverb(mix([lp(bubbles(1.4, 44, 220, 1000), 1200), 0, 0.9], [gore(1.2, 12, 1.8), 0.05, 0.3], [gain(blaze(1.4, 18), swell(1.4, 0.3, 1, 1.4)), 0, 0.4]), { room: 0.8, wet: 0.26, tail: 0.7 }));

// ------------------------------------------------ hits, metal and machines

def('entity.zombie.attack_iron_door', { peak: 0.9 }, () => reverb(mix([iron(1.2, 71, { tau: 0.5, rust: 0.6 }), 0, 1], [thud(1.6, 0.5), 0, 0.8], [gain(groan(0.8, 120, { rate: 34, tau: 0.08 }), swell(0.8, 0.2, 1, 1.5)), 0.06, 0.3]), { room: 0.84, wet: 0.26, tail: 0.8 }));

def('block.anvil.land', { peak: 0.95 }, () => reverb(mix([iron(1.6, 205, { tau: 0.75, rust: 0.15, hard: 0.85, count: 26 }), 0, 0.8], [stone(1.6), 0, 0.8], [thud(1.8, 0.6), 0, 1]), { room: 0.78, wet: 0.2, tail: 0.8 }));

def('block.iron_door.close', { peak: 0.9 }, () => reverb(mix([iron(0.9, 84, { tau: 0.3, rust: 0.6 }), 0, 0.9], [thud(1.5, 0.5), 0, 1], [iron(0.3, 330, { tau: 0.06, rust: 0.3 }), 0.075, 0.35]), { room: 0.84, wet: 0.24, tail: 0.7 }));

def('entity.iron_golem.attack', { peak: 0.9 }, () => drive(mix([slash(0.22, 900, { when: 0.6 }), 0, 0.5], [thud(1.9, 0.5), 0.1, 1], [iron(0.6, 104, { tau: 0.14, rust: 0.5 }), 0.1, 0.35], [bone(1.4), 0.103, 0.3]), 1.6));

def('block.piston.extend', { peak: 0.8 }, () => mix([nz(gain(lp(mix([nz(boil(0.2, 'brown', 1)), 0, 1], [grains(0.18, 90, 300, 1800, 1), 0, 0.7]), 1300), swell(0.2, 0.6, 1, 1))), 0, 0.6], [stone(1), 0.12, 0.9], [iron(0.5, 140, { tau: 0.12, rust: 0.5 }), 0.12, 0.4]));

def('item.shield.block', { peak: 0.85 }, () => mix([wood(1.5), 0, 1], [iron(0.7, 170, { tau: 0.16, rust: 0.4 }), 0, 0.5], [thud(1, 0.5), 0, 0.7]));

// steel through the air, and a hair of its ring
def('entity.player.attack.sweep', { variants: 3, peak: 0.8 }, () => {
  const d = rr(0.34, 0.42);
  return mix([slash(d, rr(1500, 2100)), 0, 1], [gain(iron(0.5, rr(520, 640), { tau: 0.16, rust: 0, hard: 0.9, count: 12, bounces: 0 }), swell(0.5, 0.35, 1.5, 1.5)), d * 0.25, 0.07]);
});

def('item.trident.hit', { peak: 0.85 }, () => reverb(mix([iron(0.8, 300, { tau: 0.22, rust: 0.1, hard: 0.9, count: 18 }), 0, 0.55], [gore(0.18, 9, 1), 0.002, 0.7], [bone(1.1), 0.004, 0.5], [thud(0.9, 0.4), 0, 0.7]), { room: 0.68, wet: 0.14, tail: 0.5 }));

def('item.trident.riptide_1', { peak: 0.85 }, () => {
  const d = 1.4;
  return reverb(mix([gain(howl(d, 160, 620, 6), swell(d, 0.4, 1, 1.4)), 0, 0.7], [nz(gain(lp(boil(d, 'pink', 1), t => 500 + 1800 * Math.sin(Math.PI * Math.min(1, t / d))), swell(d, 0.35, 1, 1.4))), 0, 0.9], [bubbles(1.1, 26, 200, 900), 0.1, 0.3], [thud(1.2, 0.1), 0, 0.6]),
    { room: 0.82, wet: 0.24, tail: 0.7 });
});

def('item.trident.return', { peak: 0.8 }, () => reverb(mix([travel(nz(gain(boil(0.75, 'pink', 0.7), swell(0.75, 0.9, 1.2, 1))), t => Math.max(1.2, 24 * (0.66 - t))), 0, 0.9],
  [iron(1.0, 190, { tau: 0.35, rust: 0.1, hard: 0.8, count: 20 }), 0.66, 0.4], [thud(0.8, 0.4), 0.66, 0.6]), { room: 0.8, wet: 0.24, tail: 0.8 }));

def('entity.arrow.hit', { variants: 2, peak: 0.8 }, () => mix([wood(0.7), 0, 0.8], [gore(0.1, 4, 1), 0.002, 0.4], [thud(0.5, 0.4), 0, 0.7]));

def('entity.arrow.shoot', { peak: 0.75 }, () => mix([pluck(0.4, 74, { bright: 0.6, tau: 0.07 }), 0, 0.7], [wood(0.9), 0, 0.4], [away(slash(0.5, 1700, { when: 0.12, body: 0.2 }), { speed: 45 }), 0.005, 0.8]));

def('entity.phantom.bite', { peak: 0.85 }, () => mix([bone(1), 0, 0.8], [gore(0.2, 12, 0.9), 0.004, 0.8], [bone(0.8), 0.04, 0.5], [thud(0.7, 0.3), 0, 0.5],
  [gain(creature(0.35, { f0: glide(210, 120, 0.3), vowel: 'e', scale: 1, growl: 30, breath: 0.6, rasp: 0.9, drive: 2.2 }), hit(0.008, 0.08)), 0, 0.4]));

// one moment here, the next moment behind you
def('entity.enderman.teleport', { variants: 2, peak: 0.8 }, () => {
  const gasp = suck(mix([breath(0.2, false, 1.3), 0, 1], [thud(0.6, 0.1), 0, 0.6]), 0.14), at = gasp.length / SR - 0.02;
  return reverb(mix([gasp, 0, 0.7], [quake(0.6, 0.45), at, 0.9], [slash(0.4, 900, { when: 0.12 }), at, 0.6], [whisper(0.7, { rate: 11, level: t => Math.exp(-t / 0.22) }), at, 0.45]), { room: 0.86, wet: 0.3, tail: 0.8 });
});

// ------------------------------------------------ creatures: throats, flesh and breath. None of it is recorded

def('entity.ender_dragon.growl', { peak: 0.9 }, () => {
  const d = 3.0, voice = creature(d, { f0: env([[0, 40], [0.7, 62, 0.7], [1.8, 54], [d, 34]]), vowel: throatMorph('o', 'a', 1.3), scale: 0.46, growl: 19, growlDepth: 0.45, breath: 0.55, rasp: 0.85, fry: 0.6, drive: 2.8 });
  return reverb(mix([gain(voice, env([[0, 0], [0.2, 1, 0.7], [2.0, 0.85], [d, 0, 0.7]])), 0, 1], [gain(gore(d, 26, 2.2), swell(d, 0.5, 1, 1)), 0, 0.16], [nz(gain(lp(boil(d, 'brown', 0.8), 90), swell(d, 0.4, 1, 1.3))), 0, 0.35]), { room: 0.92, wet: 0.34, tail: 1.4 });
});

/** One beat of leather wings, w metres wide. */
const wing = (dur, w) => mix([nz(gain(lp(boil(dur, 'pink', 0.7), t => 180 + 900 / w * Math.sin(Math.PI * Math.min(1, t / (dur * 0.7)))), env([[0, 0], [dur * 0.14, 1, 0.6], [dur * 0.85, 0, 0.6]]))), 0, 1],
  [thud(0.7 * w, 0.05), dur * 0.09, 0.7], [gain(groan(dur * 0.6, 160 / w, { rate: 40, tau: 0.02 }), hit(0.02, 0.07)), dur * 0.05, 0.16]);

def('entity.ender_dragon.flap', { peak: 0.85 }, () => wing(0.85, 2.2));

def('entity.ender_dragon.shoot', { peak: 0.9 }, () => {
  const d = 1.3;
  return reverb(mix([gain(creature(0.8, { f0: glide(66, 44, 0.8), vowel: 'a', scale: 0.48, growl: 22, breath: 0.6, rasp: 0.95, fry: 0.6, drive: 3 }), hit(0.02, 0.26)), 0, 0.9], [away(gain(blaze(d, 60), swell(d, 0.12, 1, 1.3)), { speed: 17 }), 0.05, 0.8],
    [thud(1.5, 0.1), 0.02, 0.5]), { room: 0.86, wet: 0.24, tail: 0.8 });
});

def('entity.warden.heartbeat', { peak: 0.95, raw: true }, () => heartbeat());

def('entity.wither.spawn', { peak: 0.95 }, () => {
  const d = 4.8, scream = creature(3.0, { f0: env([[0, 95], [0.4, 170, 0.6], [3.0, 60]]), vowel: throatMorph('a', 'u', 3.0), scale: 0.62, growl: 16, growlDepth: 0.4, breath: 0.6, rasp: 0.95, fry: 0.6, drive: 2.6 });
  return reverb(mix([explosion(3.0, { size: 1.6, bright: 0.6, debris: 1.4 }), 0, 1], [choir(d - 0.4, [note('D2'), note('A2'), note('D3'), note('F3'), note('G#3')], { attack: 0.8, release: 2 }), 0.15, 0.55], [gain(scream, swell(3.0, 0.25, 1.2, 1.2)), 0.2, 0.5],
    [groan(2.6, 39, { rate: 11, tau: 0.5 }), 0.3, 0.3]), { room: 0.95, wet: 0.36, tail: 2 });
});

// a skull that moans while it flies off
def('entity.wither.shoot', { peak: 0.85 }, () => {
  const moan = gain(creature(1.1, { f0: glide(105, 66, 1.1), vowel: throatMorph('o', 'u', 1.1), scale: 0.66, breath: 0.6, rasp: 0.7, drive: 2 }), swell(1.1, 0.08, 1, 1.4));
  return mix([explosion(0.7, { size: 0.32, bright: 0.7, debris: 0 }), 0, 0.9], [away(moan, { speed: 17 }), 0.02, 0.8], [bone(1.4), 0, 0.3]);
});

def('entity.ravager.roar', { peak: 0.9 }, () => {
  const d = 1.8;
  return reverb(gain(creature(d, { f0: env([[0, 58], [0.35, 96, 0.7], [1.1, 84], [d, 52]]), vowel: throatMorph('o', 'a', 0.6), scale: 0.55, growl: 25, growlDepth: 0.45, breath: 0.5, rasp: 0.9, fry: 0.55, drive: 2.7 }), env([[0, 0], [0.1, 1, 0.7], [1.2, 0.85], [d, 0, 0.6]])),
    { room: 0.84, wet: 0.26, tail: 1.0 });
});

def('entity.wolf.growl', { peak: 0.85 }, () => {
  const d = 1.5;
  return mix([lp(gain(creature(d, { f0: t => 78 + 7 * Math.sin(TAU * 1.3 * t), vowel: 'u', scale: 0.82, growl: 24, growlDepth: 0.75, breath: 0.6, rasp: 0.7, fry: 0.6, drive: 2 }), swell(d, 0.25, 0.9, 1.1)), 2000), 0, 1], [gain(gore(d, 10, 1.1), swell(d, 0.4, 1, 1)), 0, 0.14]);
});

def('entity.phantom.flap', { peak: 0.85 }, () => wing(0.6, 1.2));

// something big rushes past your head
def('entity.phantom.swoop', { peak: 0.8 }, () => {
  const d = 1.3, hiss = gain(creature(d, { f0: glide(170, 110, d), vowel: 'a', scale: 0.85, breath: 1, rasp: 0.9, drive: 2 }), swell(d, 0.45, 1.4, 1.4));
  return reverb(passBy(gain(mix([nz(bp(boil(d, 'pink', 0.8), 620, 0.6)), 0, 1], [nz(lp(boil(d, 'brown', 0.8), 280)), 0, 0.7], [hiss, 0, 0.28]), swell(d, 0.5, 1.2, 1.2)), { speed: 26, miss: 2.2, when: 0.58 }), { room: 0.8, wet: 0.24, tail: 0.7 });
});

// something that was a person once
def('block.sculk_shrieker.shriek', { peak: 0.8 }, () => {
  const d = 1.9, e = env([[0, 0], [0.1, 1, 0.7], [1.3, 0.8], [d, 0, 0.6]]);
  const high = creature(d, { f0: t => (210 + 190 * Math.min(1, t / 0.35)) * (1 - 0.12 * Math.max(0, t - 0.8)), vowel: throatMorph('o', 'a', 0.5), scale: 0.98, breath: 0.6, rasp: 1, fry: 0.7, jitter: 0.08, drive: 2 });
  const low = creature(d, { f0: glide(84, 60, d), vowel: 'a', scale: 0.6, growl: 14, breath: 0.4, rasp: 1, fry: 0.7, drive: 2.4 });
  return reverb(gain(mix([high, 0, 0.8], [low, 0, 0.5]), e), { room: 0.93, wet: 0.42, tail: 1.3 });
});

def('entity.allay.item_thrown', { peak: 0.75 }, () => mix([away(slash(0.45, 1100, { when: 0.2 }), { speed: 28 }), 0, 1], [iron(0.4, 330, { tau: 0.08, rust: 0.1, hard: 0.8, count: 12 }), 0.01, 0.14], [thud(0.4, 0.2), 0, 0.4]));

def('entity.breeze.wind_burst', { peak: 0.85 }, () => mix([nz(gain(lp(boil(1.1, 'pink', 0.9), t => 260 + 2800 * Math.exp(-t / 0.16)), env([[0, 0], [0.03, 1, 0.5], [1.1, 0, 0.5]]))), 0, 1], [gain(howl(1.1, 170, 560, 8), t => Math.min(1, t / 0.05) * Math.exp(-t / 0.4)), 0, 0.5], [thud(1.4, 0.05), 0, 0.6]));

// ------------------------------------------------ small things

/** A few links of an iron chain. */
function chain(dur, count = 7, f = 420) {
  const layers = [];
  for (let k = 0; k < count; k++) layers.push([iron(0.22, f * rr(0.75, 1.5), { tau: rr(0.02, 0.05), rust: 0.5, hard: 0.7, count: 12 }), dur * Math.pow(R(), 0.8), rr(0.25, 1)]);
  return nz(mix(...layers));
}

def('entity.fishing_bobber.throw', { peak: 0.7 }, () => mix([slash(0.4, 1200, { when: 0.45 }), 0, 0.9], [chain(0.3, 6), 0.05, 0.35]));

def('entity.fishing_bobber.retrieve', { peak: 0.7 }, () => mix([chain(0.5, 12), 0, 0.7], [slash(0.5, 900, { when: 0.7 }), 0, 0.6]));

def('block.tripwire.attach', { peak: 0.7 }, () => mix([pluck(0.45, 130, { bright: 0.7, tau: 0.09 }), 0, 0.8], [iron(0.2, 520, { tau: 0.03, count: 10 }), 0, 0.35]));

def('block.tripwire.click_on', { peak: 0.65 }, () => mix([iron(0.15, 460, { tau: 0.018, rust: 0.2, count: 12, bounces: 0 }), 0, 0.7], [bone(0.7), 0, 0.6]));

def('block.tripwire.click_off', { peak: 0.65 }, () => mix([iron(0.15, 350, { tau: 0.018, rust: 0.2, count: 12, bounces: 0 }), 0, 0.7], [bone(0.9), 0, 0.6]));

// (dealing the Cards of Fate) old, heavy parchment
def('item.book.page_turn', { variants: 3, peak: 0.65 }, () => {
  const d = 0.42, flutter = env([[0, 0], [0.03, 0.6], [0.06, 0.3], [0.1, 1], [0.14, 0.5], [0.2, 0.8], [0.3, 0.2], [d, 0]]);
  return mix([nz(gain(bp(mul(boil(d, 'pink', 0.6), nz(lp(grains(d, 500, 200, 900, 1), 300).map(v => 0.4 + Math.abs(v) * 3))), t => 1100 + 700 * Math.sin(TAU * 3 * t), 0.7), flutter)), 0, 1], [thud(0.25, 0.3), 0.1, 0.35]);
});

def('block.chest.locked', { peak: 0.75 }, () => mix([iron(0.3, 240, { tau: 0.05, rust: 0.6 }), 0, 0.8], [iron(0.3, 215, { tau: 0.05, rust: 0.6 }), 0.08, 0.8], [wood(1.1), 0.08, 0.6]));

// a funeral
def('block.bell.resonate', { peak: 0.9, raw: true }, () => reverb(mix([bronze(4.0, 164.8, { tau: 2.1, soft: 0.45, deep: 0.9 }), 0, 1], [thud(1.6, 0.1), 0, 0.3]), { room: 0.95, wet: 0.36, tail: 2 }));

def('entity.player.hurt_sweet_berry_bush', { peak: 0.75 }, () => {
  const layers = [[gore(0.25, 12, 0.8), 0.02, 0.6], [thud(0.7, 0.3), 0, 0.6]];
  for (let k = 0; k < 6; k++) layers.push([grains(rr(0.04, 0.1), ri(20, 50), 900, 3400, 1), rr(0, 0.25), rr(0.3, 0.9)]);
  return mix(...layers);
});

// roots that push up through old wood
def('block.chorus_flower.grow', { peak: 0.8 }, () => reverb(mix([gain(groan(1.1, 118, { rate: t => 17 + 15 * Math.sin(TAU * 0.9 * t), tau: 0.03 }), swell(1.1, 0.6, 1.1, 1.1)), 0, 0.9], [wood(1.3), 0.72, 0.6], [grains(0.9, 90, 400, 2000, 0.7), 0.1, 0.25], [gore(0.4, 6, 1.6), 0.6, 0.25]),
  { room: 0.76, wet: 0.2, tail: 0.6 }));

/**
 * 1.47.0: the sounds the powers' abilities make on every cast and every hit (the cast and impact sounds of the themes
 * in Power.java). Hearing the very same sound again and again is what gives a made sound away, so each of these has
 * at least three takes: the game picks one at random every time, and each take is a little lower or higher
 * (TAKE_PITCH) on top of its own randomness. Add a new theme sound here too.
 */
const ABILITY_SOUNDS = [
  'block.amethyst_block.chime', 'block.amethyst_block.resonate', 'block.amethyst_cluster.break', 'block.amethyst_cluster.place',
  'block.anvil.land', 'block.beacon.activate', 'block.beacon.deactivate', 'block.beacon.power_select', 'block.bell.resonate',
  'block.brewing_stand.brew', 'block.chorus_flower.grow', 'block.conduit.activate', 'block.conduit.deactivate',
  'block.enchantment_table.use', 'block.end_portal_frame.fill', 'block.glass.break', 'block.piston.extend',
  'block.respawn_anchor.charge', 'block.respawn_anchor.deplete', 'block.sculk_shrieker.shriek', 'entity.allay.item_thrown',
  'entity.arrow.hit', 'entity.blaze.shoot', 'entity.breeze.wind_burst', 'entity.elder_guardian.ambient',
  'entity.ender_dragon.flap', 'entity.ender_dragon.growl', 'entity.ender_dragon.shoot', 'entity.generic.explode',
  'entity.illusioner.cast_spell', 'entity.illusioner.mirror_move', 'entity.iron_golem.attack', 'entity.lightning_bolt.impact',
  'entity.lightning_bolt.thunder', 'entity.phantom.bite', 'entity.phantom.flap', 'entity.phantom.swoop',
  'entity.player.attack.sweep', 'entity.player.hurt_freeze', 'entity.player.hurt_sweet_berry_bush',
  'entity.puffer_fish.blow_up', 'entity.ravager.roar', 'entity.slime.squish', 'entity.splash_potion.break', 'entity.vex.charge',
  'entity.warden.heartbeat', 'entity.warden.sonic_boom', 'entity.wither.break_block', 'entity.wither.shoot',
  'entity.wolf.growl', 'entity.zombie.attack_iron_door', 'item.firecharge.use', 'item.trident.hit', 'item.trident.thunder',
];
for (const key of ABILITY_SOUNDS) {
  const s = SOUNDS[key];
  if (!s) throw new Error('ABILITY_SOUNDS names a sound that is not made here: ' + key);
  if (!s.opts.tuned) s.opts.variants = Math.max(s.opts.variants || 1, 3);
}

// ================================================================== making them

/**
 * 2.8.0: where a dark sound has its weight: how loud each of these bands may at most, and should at least, be compared to the
 * loudest one, in dB. A rumble that is all below 80 Hz is only heard on big speakers; a growl needs its throat (200 to 2000 Hz)
 * to be frightening. (Measured on recordings of beasts, thunder, stone and iron.)
 */
const WEIGHT = [
  // [middle of the band in Hz, its edges, at most, at least]
  [42, 20, 80, -3.5, -40], [126, 80, 200, 0, -5], [346, 200, 600, 0, -6.5], [1095, 600, 2000, -1, -10], [3460, 2000, 6000, -8, -19], [9000, 6000, 20000, -20, -40],
];

/** Brings a sound two thirds of the way to where its weight should be (WEIGHT), without a sharp edge anywhere. */
function balance(x) {
  let size = 2;
  while (size < x.length + 4096) size <<= 1;
  const re = new Float64Array(size), im = new Float64Array(size);
  re.set(x);
  fft(re, im);
  const power = WEIGHT.map(([, lo, hi]) => {
    let e = 1e-12;
    for (let k = Math.max(1, Math.round(lo * size / SR)), to = Math.round(hi * size / SR); k < to; k++) e += re[k] * re[k] + im[k] * im[k];
    return 10 * Math.log10(e);
  });
  const top = Math.max(power[1], power[2], power[3], power[0] - 6);
  const change = power.map((p, i) => {
    const at = p - top, [, , , most, least] = WEIGHT[i];
    return Math.max(-10, Math.min(9, 0.67 * (at > most ? most - at : at < least ? least - at : 0)));
  });
  for (let k = 1; k <= size / 2; k++) {
    const hz = k * SR / size;
    let i = 0;
    while (i < WEIGHT.length - 1 && hz > WEIGHT[i + 1][0]) i++;
    let db = change[i];
    if (hz < WEIGHT[0][0]) db = change[0];
    else if (i < WEIGHT.length - 1) {
      const u = Math.log(hz / WEIGHT[i][0]) / Math.log(WEIGHT[i + 1][0] / WEIGHT[i][0]), e = u * u * (3 - 2 * u);
      db += (change[i + 1] - change[i]) * e;
    }
    // (nothing under 24 Hz: it only eats up loudness)
    const g = Math.pow(10, db / 20) / Math.sqrt(1 + Math.pow(24 / hz, 6));
    re[k] *= g;
    im[k] *= g;
    if (k < size / 2) {
      re[size - k] *= g;
      im[size - k] *= g;
    }
  }
  re[0] = im[0] = 0;
  fft(re, im, true);
  return Float32Array.from(re.subarray(0, x.length));
}

/** 2.8.0: how many dB louder or softer a sound comes out, so that it is as loud in the game as the one it replaced. */
const LEVEL = {
  'block.amethyst_block.chime': 8, 'block.amethyst_block.resonate': 8, 'block.amethyst_cluster.break': 2.2, 'block.amethyst_cluster.place': 8,
  'block.anvil.land': 3.8, 'block.beacon.activate': -1.5, 'block.beacon.ambient': -3.1, 'block.beacon.power_select': 2.2, 'block.bell.resonate': 7.6,
  'block.chest.locked': 5.8, 'block.conduit.activate': -2.5, 'block.conduit.deactivate': 6.5, 'block.end_portal.spawn': 8, 'block.glass.break': -2.2,
  'block.iron_door.close': 3.1, 'block.note_block.basedrum': 5.6, 'block.note_block.bit': 8, 'block.piston.extend': 2.5,
  'block.respawn_anchor.charge': 7.8, 'block.respawn_anchor.deplete': 8, 'block.sculk_shrieker.shriek': 6.1, 'block.tripwire.attach': 5.1,
  'block.tripwire.click_off': -2.2, 'block.tripwire.click_on': -1.9, 'entity.allay.item_thrown': 4.3, 'entity.arrow.shoot': 8,
  'entity.elder_guardian.ambient': 6.8, 'entity.ender_dragon.flap': -2.5, 'entity.ender_dragon.growl': 3.8, 'entity.ender_dragon.shoot': 4.5,
  'entity.enderman.teleport': 8, 'entity.evoker.cast_spell': 8, 'entity.evoker.prepare_attack': 7.5, 'entity.firework_rocket.blast': -1.6,
  'entity.firework_rocket.large_blast': 6.1, 'entity.firework_rocket.launch': 2.9, 'entity.firework_rocket.twinkle': -8.2,
  'entity.fishing_bobber.retrieve': 1.8, 'entity.fishing_bobber.throw': 2.3, 'entity.generic.explode': 3.9, 'entity.illusioner.mirror_move': 6.8,
  'entity.item.break': -5.2, 'entity.lightning_bolt.impact': -4.1, 'entity.lightning_bolt.thunder': -5.6, 'entity.phantom.bite': -2.5,
  'entity.phantom.flap': -2.2, 'entity.player.attack.sweep': 3.6, 'entity.player.levelup': -2.1, 'entity.puffer_fish.blow_up': 8,
  'entity.ravager.roar': 8, 'entity.slime.squish': -2, 'entity.warden.heartbeat': 8, 'entity.wither.break_block': 6, 'entity.wither.shoot': 8,
  'entity.wither.spawn': -3.4, 'entity.wolf.growl': 8, 'entity.zombie.attack_iron_door': 4.1, 'item.book.page_turn': 3.8, 'item.totem.use': 6.7,
  'item.trident.hit': 4.1, 'item.trident.return': 8, 'item.trident.thunder': -3.3, 'ui.button.click': -2.1, 'ui.toast.challenge_complete': -7,
};

/**
 * Cleans a finished sound up: its weight where it belongs (balance), rounded off gently the way tape does it, the set loudness, no
 * clicks at the ends and no silence at the end. opts.raw leaves its weight as it is (notes, a heart).
 */
function finish(x, opts, level = 0) {
  let y = opts.raw || opts.tuned ? lp(x, 9000, 0.6) : balance(lp(x, 11000, 0.6));
  const top = peakOf(y), warmth = 1.35, t1 = Math.tanh(warmth);
  if (top > 1e-9) for (let i = 0; i < y.length; i++) y[i] = Number.isFinite(y[i]) ? Math.tanh(y[i] / top * warmth) / t1 : 0;
  if (level > 0) {
    // louder without going over the top: its peaks are pressed down a little instead
    const k = Math.pow(10, level / 20);
    for (let i = 0; i < y.length; i++) y[i] = Math.tanh(y[i] * k);
  }
  y = hp(y, 22, 0.7);
  const p = peakOf(y), g = p > 1e-9 ? (opts.peak || 0.85) * Math.pow(10, Math.min(0, level) / 20) / p : 0;
  for (let i = 0; i < y.length; i++) y[i] *= g;
  let end = y.length;
  while (end > 1 && Math.abs(y[end - 1]) < 5e-4) end--;
  const z = y.slice(0, Math.min(y.length, Math.max(end + S(0.01), S(0.02))));
  const fin = Math.min(S(0.001), z.length >> 2), fout = Math.min(S(0.012), z.length >> 2);
  for (let i = 0; i < fin; i++) z[i] *= i / fin;
  for (let i = 0; i < fout; i++) z[z.length - 1 - i] *= i / fout;
  return z;
}

/**
 * 1.47.0: each further take of a sound is played a little lower or higher than the first (on top of its own
 * randomness), as if a different blow or a different throat made it. Not for tuned notes (opts.tuned).
 */
const TAKE_PITCH = [1, 0.95, 1.045, 0.975, 1.03];

/** Makes one take of a sound. The seed comes from its name, so a sound never changes unless its recipe does. */
function render(key, variant = 0) {
  const d = SOUNDS[key];
  if (!d) throw new Error('no sound called ' + key);
  R = seeded(hashOf(key + '#' + variant));
  let x = d.make(variant);
  if (variant > 0 && !d.opts.tuned) x = resample(x, TAKE_PITCH[variant % TAKE_PITCH.length]);
  let bad = 0;
  for (let i = 0; i < x.length; i++) if (!Number.isFinite(x[i])) bad++;
  if (bad) throw new Error(key + ' has ' + bad + ' broken samples');
  return finish(x, d.opts, LEVEL[key]);
}

function statsOf(x) {
  let p = 0, s = 0;
  for (let i = 0; i < x.length; i++) {
    const a = Math.abs(x[i]);
    if (a > p) p = a;
    s += x[i] * x[i];
  }
  return { seconds: x.length / SR, peak: p, rms: Math.sqrt(s / x.length) };
}

// ================================================================== the pack (Node only)

function wavBytes(samples) {
  const n = samples.length, buf = Buffer.alloc(44 + n * 2);
  buf.write('RIFF', 0, 'ascii');
  buf.writeUInt32LE(36 + n * 2, 4);
  buf.write('WAVE', 8, 'ascii');
  buf.write('fmt ', 12, 'ascii');
  buf.writeUInt32LE(16, 16);
  buf.writeUInt16LE(1, 20);
  buf.writeUInt16LE(1, 22);
  buf.writeUInt32LE(SR, 24);
  buf.writeUInt32LE(SR * 2, 28);
  buf.writeUInt16LE(2, 32);
  buf.writeUInt16LE(16, 34);
  buf.write('data', 36, 'ascii');
  buf.writeUInt32LE(n * 2, 40);
  for (let i = 0; i < n; i++) buf.writeInt16LE(Math.max(-32767, Math.min(32767, Math.round(samples[i] * 32767))), 44 + i * 2);
  return buf;
}

const CRC_TABLE = (() => {
  const t = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xEDB88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c >>> 0;
  }
  return t;
})();

function crc32(bytes) {
  let c = 0xFFFFFFFF;
  for (let i = 0; i < bytes.length; i++) c = CRC_TABLE[(c ^ bytes[i]) & 0xFF] ^ (c >>> 8);
  return (c ^ 0xFFFFFFFF) >>> 0;
}

/** A zip with one fixed date on every file, so the same files always make the same zip (and the same checksum). */
function zipBytes(files, zlib) {
  const time = 0, date = ((2026 - 1980) << 9) | (1 << 5) | 1;
  const parts = [], central = [];
  let offset = 0;
  for (const [name, data] of files) {
    const nameBuf = Buffer.from(name, 'ascii'), crc = crc32(data);
    const squeeze = !name.endsWith('.ogg') && !name.endsWith('.png');
    const body = squeeze ? zlib.deflateRawSync(data, { level: 9 }) : data;
    const method = squeeze ? 8 : 0;
    const local = Buffer.alloc(30);
    local.writeUInt32LE(0x04034b50, 0);
    local.writeUInt16LE(20, 4);
    local.writeUInt16LE(0, 6);
    local.writeUInt16LE(method, 8);
    local.writeUInt16LE(time, 10);
    local.writeUInt16LE(date, 12);
    local.writeUInt32LE(crc, 14);
    local.writeUInt32LE(body.length, 18);
    local.writeUInt32LE(data.length, 22);
    local.writeUInt16LE(nameBuf.length, 26);
    local.writeUInt16LE(0, 28);
    parts.push(local, nameBuf, body);
    const entry = Buffer.alloc(46);
    entry.writeUInt32LE(0x02014b50, 0);
    entry.writeUInt16LE(20, 4);
    entry.writeUInt16LE(20, 6);
    entry.writeUInt16LE(0, 8);
    entry.writeUInt16LE(method, 10);
    entry.writeUInt16LE(time, 12);
    entry.writeUInt16LE(date, 14);
    entry.writeUInt32LE(crc, 16);
    entry.writeUInt32LE(body.length, 20);
    entry.writeUInt32LE(data.length, 24);
    entry.writeUInt16LE(nameBuf.length, 28);
    entry.writeUInt32LE(offset, 42);
    central.push(entry, nameBuf);
    offset += 30 + nameBuf.length + body.length;
  }
  const centralSize = central.reduce((s, b) => s + b.length, 0);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0);
  end.writeUInt16LE(files.length, 8);
  end.writeUInt16LE(files.length, 10);
  end.writeUInt32LE(centralSize, 12);
  end.writeUInt32LE(offset, 16);
  return Buffer.concat([...parts, ...central, end]);
}

// ================================================================== the Reverse Card's picture (1.45.2)

/**
 * The custom model data the plugin gives the Reverse Card (reroll-card.custom-model-data): paper with this number shows
 * the card's picture in this pack.
 */
const CARD_MODEL = 7140;
/** The picture's name in the Bedrock pack (its item_texture.json key and file name, and the icon in Geyser's mapping). */
const CARD_ICON = 'mythicpowers_reverse_card';

/**
 * Geyser's mapping (format 2, a "legacy" item: paper whose first custom model data number is CARD_MODEL) that shows the
 * Reverse Card to Bedrock players as its own item with the picture from the Bedrock pack. The creative category lets
 * Bedrock show the card's crafting recipe. more = the same for the orbs and icons (orbs.js).
 */
function geyserMappings(more) {
  return {
    format_version: 2,
    items: {
      'minecraft:paper': [{
        type: 'legacy',
        custom_model_data: CARD_MODEL,
        bedrock_identifier: 'mythicpowers:reverse_card',
        display_name: 'Reverse Card',
        bedrock_options: { icon: CARD_ICON, allow_offhand: true, creative_category: 'items' },
      }],
      ...more,
    },
  };
}

/**
 * The Reverse Card's picture, 32 by 32 pixels, worked out here pixel by pixel: a red card in a white border with a dark
 * edge, a tilted white oval in the middle and two red arrows in it pointing opposite ways (the reverse sign).
 * Returns [red, green, blue, alpha] for the pixel at x, y (0 to 31).
 */
function reverseCardPixel(x, y) {
  const px = x + 0.5, py = y + 0.5;
  const inRound = (l, t, r, b, rad) => {
    if (px < l || px > r || py < t || py > b) return false;
    const cx = Math.max(l + rad, Math.min(px, r - rad)), cy = Math.max(t + rad, Math.min(py, b - rad));
    return (px - cx) * (px - cx) + (py - cy) * (py - cy) <= rad * rad;
  };
  if (!inRound(5, 1, 27, 31, 3.5)) return [0, 0, 0, 0];
  // the dark edge, then the white border
  if (!inRound(6, 2, 26, 30, 2.5)) return [58, 8, 12, 255];
  if (!inRound(8, 4, 24, 28, 1.2)) return [246, 244, 240, 255];
  const dx = px - 16, dy = py - 16;
  // the red: a touch darker toward the bottom
  const red = k => [Math.round(226 - 40 * k), Math.round(36 - 10 * k), Math.round(44 - 10 * k), 255];
  const shade = Math.min(1, Math.max(0, (py - 4) / 24));
  // the white oval, turned 30 degrees (its top leans right)
  const th = Math.PI / 6;
  const u = dx * Math.cos(th) + dy * Math.sin(th), v = dx * Math.sin(th) - dy * Math.cos(th);
  if ((u / 6.2) * (u / 6.2) + (v / 10.8) * (v / 10.8) > 1) return red(shade * 0.8);
  // the two arrows, at 45 degrees (clean steps in pixels): one up and to the right, one down and to the left
  const c = Math.SQRT1_2, ua = (dx + dy) * c, va = (dx - dy) * c;
  const tri = (ax, ay, bx, by, cx, cy) => {
    const s = (p1x, p1y, p2x, p2y) => (ua - p2x) * (p1y - p2y) - (p1x - p2x) * (va - p2y);
    const d1 = s(ax, ay, bx, by), d2 = s(bx, by, cx, cy), d3 = s(cx, cy, ax, ay);
    return !((d1 < 0 || d2 < 0 || d3 < 0) && (d1 > 0 || d2 > 0 || d3 > 0));
  };
  const up = (ua >= 0.9 && ua <= 3.4 && va >= -6.0 && va <= 1.2) || tri(0.0, 1.2, 5.6, 1.2, 2.8, 6.0);
  const down = (ua >= -3.4 && ua <= -0.9 && va >= -1.2 && va <= 6.0) || tri(-5.6, -1.2, 0.0, -1.2, -2.8, -6.0);
  if (up || down) return red(0.15);
  return [250, 250, 248, 255];
}

/** A PNG picture w by h: pixel(x, y) gives [red, green, blue, alpha], each 0 to 255. */
function pngBytes(w, h, pixel, zlib) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0;
    for (let x = 0; x < w; x++) {
      const p = pixel(x, y), i = y * (w * 4 + 1) + 1 + x * 4;
      for (let k = 0; k < 4; k++) raw[i + k] = Math.max(0, Math.min(255, p[k]));
    }
  }
  const chunk = (type, data) => {
    const len = Buffer.alloc(4), crc = Buffer.alloc(4), td = Buffer.concat([Buffer.from(type, 'ascii'), data]);
    len.writeUInt32BE(data.length, 0);
    crc.writeUInt32BE(crc32(td), 0);
    return Buffer.concat([len, td, crc]);
  };
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0);
  ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  return Buffer.concat([Buffer.from([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]), chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}

/**
 * The files that show the Reverse Card's picture: its texture and model, and paper that shows that model when it
 * carries CARD_MODEL. Java 1.21.4 and later read assets/minecraft/items/paper.json; 1.20 to 1.21.3 read the overrides
 * in the paper model instead (later versions ignore them). Paper with any other number, or none, stays plain paper,
 * and so does the card for a player without the pack.
 */
function reverseCardFiles(zlib) {
  const json = x => Buffer.from(JSON.stringify(x, null, 1) + '\n', 'utf8');
  const generated = texture => ({ parent: 'minecraft:item/generated', textures: { layer0: texture } });
  const paper = { type: 'minecraft:model', model: 'minecraft:item/paper' };
  return [
    ['assets/mythicpowers/textures/item/reverse_card.png', pngBytes(32, 32, reverseCardPixel, zlib)],
    ['assets/mythicpowers/models/item/reverse_card.json', json(generated('mythicpowers:item/reverse_card'))],
    ['assets/mythicpowers/models/item/plain_paper.json', json(generated('minecraft:item/paper'))],
    ['assets/minecraft/models/item/paper.json', json(Object.assign(generated('minecraft:item/paper'), {
      overrides: [
        { predicate: { custom_model_data: CARD_MODEL }, model: 'mythicpowers:item/reverse_card' },
        { predicate: { custom_model_data: CARD_MODEL + 1 }, model: 'mythicpowers:item/plain_paper' },
      ],
    }))],
    ['assets/minecraft/items/paper.json', json({
      model: {
        type: 'minecraft:range_dispatch', property: 'minecraft:custom_model_data', index: 0,
        entries: [
          { threshold: CARD_MODEL, model: { type: 'minecraft:model', model: 'mythicpowers:item/reverse_card' } },
          { threshold: CARD_MODEL + 1, model: paper },
        ],
        fallback: paper,
      },
    })],
  ];
}

/**
 * What is wrong with an encoded sound, or null if it is what Minecraft needs: an Ogg Vorbis file, mono (only a mono
 * sound fades with distance) and 44.1 kHz. Read from the file's Vorbis identification header.
 */
function oggProblem(bytes) {
  if (bytes.length < 64 || bytes.toString('latin1', 0, 4) !== 'OggS') return 'not an Ogg file';
  const id = bytes.indexOf(Buffer.from([0x01, 0x76, 0x6f, 0x72, 0x62, 0x69, 0x73]));
  if (id < 0 || id + 16 > bytes.length) return 'no Vorbis sound in it';
  const channels = bytes[id + 11], rate = bytes.readUInt32LE(id + 12);
  if (channels !== 1) return channels + ' channels instead of 1 (it would not fade with distance)';
  if (rate !== SR) return rate + ' Hz instead of ' + SR;
  return null;
}

function main() {
  const fs = require('fs'), path = require('path'), os = require('os'), zlib = require('zlib'), crypto = require('crypto');
  const { spawnSync } = require('child_process');
  const checkOnly = process.argv.includes('--check');
  const plugin = path.resolve(__dirname, '..');
  const out = path.join(plugin, 'src', 'main', 'resources', 'sounds');
  const stop = message => {
    console.error(PACK_NAME + ': ' + message);
    process.exit(1);
  };
  if (!checkOnly) {
    const probe = spawnSync('oggenc', ['--version'], { encoding: 'utf8' });
    if (probe.error || probe.status !== 0) stop('oggenc is missing. Install it first: sudo apt-get install -y vorbis-tools');
  }
  const work = fs.mkdtempSync(path.join(os.tmpdir(), 'mythicpowers-sounds-'));
  const keys = Object.keys(SOUNDS).sort();
  const files = [], soundsJson = {};
  let takes = 0, seconds = 0, started = Date.now();
  for (const key of keys) {
    const { opts } = SOUNDS[key];
    const variants = opts.variants || 1, list = [];
    for (let v = 0; v < variants; v++) {
      const samples = render(key, v), st = statsOf(samples);
      takes++;
      seconds += st.seconds;
      const base = key.replace(/\./g, '_') + (variants > 1 ? '_' + (v + 1) : '');
      list.push(opts.stream ? { name: 'mythicpowers:' + base, stream: true } : { name: 'mythicpowers:' + base });
      if (checkOnly) {
        console.log(base.padEnd(42) + st.seconds.toFixed(2).padStart(6) + ' s   peak ' + st.peak.toFixed(2) + '   rms ' + st.rms.toFixed(3));
        continue;
      }
      const wav = path.join(work, base + '.wav'), ogg = path.join(work, base + '.ogg');
      fs.writeFileSync(wav, wavBytes(samples));
      const run = spawnSync('oggenc', ['-Q', '-q', '4', '--serial', String(hashOf(base) & 0x7fffffff), '-o', ogg, wav], { encoding: 'utf8' });
      if (run.error || run.status !== 0) stop('oggenc failed on ' + base + ': ' + (run.stderr || run.error));
      const bytes = fs.readFileSync(ogg);
      const problem = oggProblem(bytes);
      if (problem) stop('oggenc made a bad file for ' + base + ': ' + problem);
      files.push(['assets/mythicpowers/sounds/' + base + '.ogg', bytes]);
    }
    soundsJson[key] = { sounds: list };
  }
  fs.rmSync(work, { recursive: true, force: true });
  if (checkOnly) {
    console.log(keys.length + ' sounds, ' + takes + ' takes, ' + seconds.toFixed(1) + ' s of sound, made in ' + (Date.now() - started) + ' ms');
    return;
  }
  const pom = fs.readFileSync(path.join(plugin, 'pom.xml'), 'utf8');
  const version = (/<artifactId>MythicPowers<\/artifactId>\s*<version>([^<]+)<\/version>/.exec(pom) || [])[1];
  // 2.1.0: every power's orb and every icon
  const art = require('./orbs.js').files({ zlib, crc32 });
  const oggs = files.slice().sort((a, b) => (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0));

  // ---- the Java pack, for every Java version from 1.20 on. 1.21.9 and later read min_format and max_format; older
  // versions read pack_format (1.20.2 to 1.21.8 also supported_formats). A pack that reaches back below format 65 must
  // have all four, with supported_formats matching min..max and holding pack_format. 15 is 1.20, 75 is 1.21.11.
  const mcmeta = {
    pack: { description: PACK_NAME, pack_format: 15, supported_formats: [15, 99], min_format: 15, max_format: 99 },
  };
  const java = [
    ['pack.mcmeta', Buffer.from(JSON.stringify(mcmeta, null, 2) + '\n', 'utf8')],
    ['pack.png', art.icon],
    ...oggs,
    ['assets/mythicpowers/sounds.json', Buffer.from(JSON.stringify(soundsJson, null, 1) + '\n', 'utf8')],
    // 1.45.2: the Reverse Card's picture
    ...reverseCardFiles(zlib),
    ...art.java,
  ];
  const zip = zipBytes(java, zlib);
  fs.mkdirSync(out, { recursive: true });
  fs.writeFileSync(path.join(out, PACK_FILE), zip);

  // ---- the same sounds for Bedrock players, who join through Geyser and can't use Java packs. Geyser hands a sound it
  // doesn't know to the Bedrock player by its name, so the plugin plays mythicpowers.<name> to them (no colon, the way
  // Bedrock names its own sounds) and this pack defines every one of those names.
  const definitions = {};
  for (const key of keys) {
    const variants = SOUNDS[key].opts.variants || 1, list = [];
    for (let v = 0; v < variants; v++) {
      const base = key.replace(/\./g, '_') + (variants > 1 ? '_' + (v + 1) : '');
      list.push({ name: 'sounds/mythicpowers/' + base, load_on_low_memory: true });
    }
    definitions['mythicpowers.' + key] = { category: 'player', sounds: list };
  }
  // 1.45.3: the Reverse Card's picture for Bedrock (Geyser's mapping, written below, points its icon at it), and since
  // 2.1.0 the pictures of the orbs and icons
  const pictures = [
    ['textures/item_texture.json', Buffer.from(JSON.stringify({
      resource_pack_name: PACK_NAME, texture_name: 'atlas.items',
      texture_data: { [CARD_ICON]: { textures: ['textures/items/' + CARD_ICON] }, ...art.textures },
    }, null, 1) + '\n', 'utf8')],
    ['textures/items/' + CARD_ICON + '.png', pngBytes(32, 32, reverseCardPixel, zlib)],
    ...art.bedrock,
  ];
  // Bedrock keeps a pack it has seen by its version: a new number whenever a sound or a picture changes, so players get
  // the new one
  const content = crypto.createHash('sha1');
  for (const [, data] of oggs) content.update(data);
  for (const [, data] of pictures) content.update(data);
  const [major, minor] = (version || '1.0.0').split('.').map(n => parseInt(n, 10) || 0);
  const packVersion = [major, minor, parseInt(content.digest('hex').slice(0, 5), 16)];
  const manifest = {
    format_version: 2,
    header: {
      name: PACK_NAME, description: 'Every MythicPowers orb, icon and sound, for Bedrock players',
      uuid: uuidFrom(crypto, 'mythicpowers:bedrock-pack'), version: packVersion, min_engine_version: [1, 20, 0],
    },
    modules: [{ type: 'resources', uuid: uuidFrom(crypto, 'mythicpowers:bedrock-resources'), version: packVersion }],
  };
  const bedrock = [
    ['manifest.json', Buffer.from(JSON.stringify(manifest, null, 2) + '\n', 'utf8')],
    ['pack_icon.png', art.icon],
    ['sounds/sound_definitions.json', Buffer.from(JSON.stringify({ format_version: '1.14.0', sound_definitions: definitions }, null, 1) + '\n', 'utf8')],
    ...oggs.map(([name, data]) => ['sounds/mythicpowers/' + name.slice(name.lastIndexOf('/') + 1), data]),
    ...pictures,
  ];
  const mcpack = zipBytes(bedrock, zlib);
  fs.writeFileSync(path.join(out, BEDROCK_FILE), mcpack);
  fs.writeFileSync(path.join(out, GEYSER_FILE), JSON.stringify(geyserMappings(art.geyser), null, 2) + '\n');

  fs.writeFileSync(path.join(out, 'sounds.txt'), keys.join('\n') + '\n');
  fs.writeFileSync(path.join(out, 'icons.txt'), art.list);
  const props = ['# Made by sounds/generate-sounds.js while the jar was built. Do not edit.', 'sounds=' + keys.length];
  const repo = process.env.GITHUB_REPOSITORY;
  if (repo && version) props.push('github-url=https://github.com/' + repo + '/releases/download/v' + version + '/' + PACK_FILE);
  fs.writeFileSync(path.join(out, 'pack.properties'), props.join('\n') + '\n');
  const sha1 = crypto.createHash('sha1').update(zip).digest('hex');
  console.log(PACK_NAME + ': ' + keys.length + ' sounds (' + takes + ' takes, ' + seconds.toFixed(1) + ' s) in '
    + (zip.length / 1048576).toFixed(2) + ' MB, made in ' + ((Date.now() - started) / 1000).toFixed(1) + ' s. SHA-1 ' + sha1);
  console.log('In it: ' + art.text);
  console.log('Written to ' + path.join(out, PACK_FILE) + ' (Java) and ' + path.join(out, BEDROCK_FILE)
    + ' (Bedrock, version ' + packVersion.join('.') + ')');
}

/** A UUID made from a name (MD5, version 3), so every build gives the Bedrock pack the same one. */
function uuidFrom(crypto, name) {
  const h = crypto.createHash('md5').update(name).digest();
  h[6] = (h[6] & 0x0f) | 0x30;
  h[8] = (h[8] & 0x3f) | 0x80;
  const x = h.toString('hex');
  return x.slice(0, 8) + '-' + x.slice(8, 12) + '-' + x.slice(12, 16) + '-' + x.slice(16, 20) + '-' + x.slice(20, 32);
}

if (typeof module !== 'undefined' && typeof require !== 'undefined' && require.main === module) main();
if (typeof window !== 'undefined') {
  window.MythicSounds = { SR, SOUNDS, render, statsOf, keys: () => Object.keys(SOUNDS).sort(), cardPixel: reverseCardPixel };
}
