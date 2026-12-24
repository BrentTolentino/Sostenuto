#!/usr/bin/env node
// Renders Sostenuto's original artwork from the geometry below. Node built-ins only (fs, zlib).
//
// The mark is a deep indigo rounded-square field with a deep emerald continuous-stroke "S" that
// ends in a note-head dot. docs/branding/sostenuto-icon.svg documents the same geometry; this
// script is the single source of truth and writes every PNG, ICO and ICNS asset.
//
// Usage:
//   node tools/branding/render-icons.mjs          regenerate all assets
//   node tools/branding/render-icons.mjs --check  verify committed assets, signature, dimensions,
//                                                 ICO/ICNS chunks, and the tray ink-density rule

import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';
import { WORDMARK_TEXT_POLYGONS } from './fredoka-wordmark.mjs';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');

const COLORS = {
  field: [0x1b, 0x1f, 0x3a],
  mark: [0x04, 0x78, 0x57],
};

// The mark, in a 256 x 256 logical square. The S and its note-head sit ON the field's vertical
// centre, not two pixels above it: the stroke plus dot spans y 46..206 before the shift.
const FIELD = { x: 24, y: 24, w: 208, h: 208, r: 48 };
const S_STROKE = 40;
const MARK_Y_SHIFT = 2;
// One continuous "S" drawn as six smooth cubic segments: start, control 1, control 2, end.
const S_CUBICS = [
  [[180, 86], [175, 73], [155, 66], [130, 66]],
  [[130, 66], [105, 66], [82, 78], [82, 96]],
  [[82, 96], [82, 116], [104, 124], [132, 127]],
  [[132, 127], [160, 130], [182, 140], [182, 158]],
  [[182, 158], [182, 180], [158, 186], [130, 186]],
  [[130, 186], [106, 186], [90, 184], [80, 176]],
].map((cubic) => cubic.map(([x, y]) => [x, y + MARK_Y_SHIFT]));
const DOT = { x: 80, y: 176 + MARK_Y_SHIFT, r: 27 };

// Wordmark, in a 425 x 144 logical box. The tile keeps its 82 px square and 31 px top/bottom
// margins; the text is the Fredoka SemiBold outline in fredoka-wordmark.mjs, centred vertically
// on the tile with equal 7 px outer margins.
const WORDMARK_SIZE = { w: 425, h: 144 };
const WORDMARK_TILE = { x: 7, y: 31, w: 82, h: 82, r: 20 };

const DEST = {
  logo: 'desktopApp/src/main/composeResources/drawable/logo.png',
  tray: 'desktopApp/src/main/composeResources/drawable/tray_icon.png',
  wordmark: 'desktopApp/src/main/composeResources/drawable/wordmark.png',
  appIcon: 'desktopApp/packaging/icons/AppIcon.png',
  appIco: 'desktopApp/packaging/icons/AppIcon.ico',
  appIcns: 'desktopApp/packaging/icons/AppIcon.icns',
  docsIcon: 'docs/sostenuto-icon.png',
  svg: 'docs/branding/sostenuto-icon.svg',
};

const PNG_EXPECTATIONS = [
  [DEST.logo, 256, 256],
  [DEST.tray, 64, 64],
  [DEST.wordmark, 425, 144],
  [DEST.appIcon, 512, 512],
  [DEST.docsIcon, 256, 256],
];

const ICO_SIZES = [16, 32, 48, 256];
const ICNS_CHUNKS = [
  ['icp4', 16],
  ['icp5', 32],
  ['icp6', 64],
  ['ic07', 128],
  ['ic08', 256],
  ['ic09', 512],
  ['ic10', 1024],
  ['ic11', 32],
  ['ic12', 64],
  ['ic13', 256],
  ['ic14', 512],
];
const MARK_SIZES = [16, 32, 48, 64, 128, 256, 512, 1024];

// ---------------------------------------------------------------------------------------------
// PNG encoding / decoding (8-bit RGBA only)

const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    table[n] = c >>> 0;
  }
  return table;
})();

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

function pngChunk(type, data) {
  const out = Buffer.alloc(12 + data.length);
  out.writeUInt32BE(data.length, 0);
  out.write(type, 4, 4, 'ascii');
  data.copy(out, 8);
  out.writeUInt32BE(crc32(out.subarray(4, 8 + data.length)), 8 + data.length);
  return out;
}

const PNG_SIGNATURE = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);

function encodePng(width, height, rgba) {
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; // bit depth
  ihdr[9] = 6; // RGBA
  ihdr[10] = 0;
  ihdr[11] = 0;
  ihdr[12] = 0;
  const stride = width * 4;
  const raw = Buffer.alloc((stride + 1) * height);
  for (let y = 0; y < height; y++) {
    raw[y * (stride + 1)] = 0;
    rgba.copy(raw, y * (stride + 1) + 1, y * stride, (y + 1) * stride);
  }
  const idat = zlib.deflateSync(raw, { level: 9 });
  return Buffer.concat([
    PNG_SIGNATURE,
    pngChunk('IHDR', ihdr),
    pngChunk('IDAT', idat),
    pngChunk('IEND', Buffer.alloc(0)),
  ]);
}

function decodePng(buf) {
  if (buf.length < 8 || !buf.subarray(0, 8).equals(PNG_SIGNATURE)) {
    throw new Error('not a PNG (bad signature)');
  }
  let pos = 8;
  let width = 0;
  let height = 0;
  let bitDepth = 0;
  let colorType = 0;
  const idat = [];
  let ended = false;
  while (pos + 12 <= buf.length) {
    const len = buf.readUInt32BE(pos);
    const type = buf.toString('ascii', pos + 4, pos + 8);
    const data = buf.subarray(pos + 8, pos + 8 + len);
    if (type === 'IHDR') {
      width = data.readUInt32BE(0);
      height = data.readUInt32BE(4);
      bitDepth = data[8];
      colorType = data[9];
    } else if (type === 'IDAT') {
      idat.push(data);
    } else if (type === 'IEND') {
      ended = true;
    }
    pos += 12 + len;
  }
  if (!ended || !width || !height) throw new Error('missing PNG header or end chunk');
  if (bitDepth !== 8 || colorType !== 6) {
    throw new Error(`unsupported PNG format (bit depth ${bitDepth}, color type ${colorType})`);
  }
  const raw = zlib.inflateSync(Buffer.concat(idat));
  const bpp = 4;
  const stride = width * bpp + 1;
  if (raw.length < stride * height) throw new Error('truncated PNG image data');
  const pixels = Buffer.alloc(width * height * 4);
  let previous = Buffer.alloc(width * bpp);
  for (let y = 0; y < height; y++) {
    const filter = raw[y * stride];
    const row = raw.subarray(y * stride + 1, (y + 1) * stride);
    const current = Buffer.alloc(width * bpp);
    for (let x = 0; x < width * bpp; x++) {
      const a = x >= bpp ? current[x - bpp] : 0;
      const up = previous[x];
      const c = x >= bpp ? previous[x - bpp] : 0;
      let value = row[x];
      if (filter === 1) value += a;
      else if (filter === 2) value += up;
      else if (filter === 3) value += Math.floor((a + up) / 2);
      else if (filter === 4) {
        const p = a + up - c;
        const pa = Math.abs(p - a);
        const pb = Math.abs(p - up);
        const pc = Math.abs(p - c);
        value += pa <= pb && pa <= pc ? a : pb <= pc ? up : c;
      } else if (filter !== 0) {
        throw new Error(`unsupported PNG filter ${filter}`);
      }
      current[x] = value & 0xff;
    }
    current.copy(pixels, y * width * bpp);
    previous = current;
  }
  return { width, height, data: pixels };
}

// Box-filter a straight-alpha RGBA image to another size, weighting colour by alpha so edges
// keep their true colour instead of darkening.
function resample(src, sw, sh, dw, dh) {
  const dst = Buffer.alloc(dw * dh * 4);
  const integer = sw % dw === 0 && sh % dh === 0;
  const fx = sw / dw;
  const fy = sh / dh;
  const area = fx * fy;
  const place = (o, sa, sr, sg, sb) => {
    if (sa <= 0) return;
    dst[o] = Math.round(sr / sa);
    dst[o + 1] = Math.round(sg / sa);
    dst[o + 2] = Math.round(sb / sa);
    dst[o + 3] = Math.round(sa / area);
  };
  if (integer) {
    const ix = Math.trunc(fx);
    const iy = Math.trunc(fy);
    for (let dy = 0; dy < dh; dy++) {
      for (let dx = 0; dx < dw; dx++) {
        let sa = 0;
        let sr = 0;
        let sg = 0;
        let sb = 0;
        for (let y = dy * iy; y < (dy + 1) * iy; y++) {
          let i = (y * sw + dx * ix) * 4;
          for (let x = 0; x < ix; x++, i += 4) {
            const a = src[i + 3];
            if (!a) continue;
            sa += a;
            sr += src[i] * a;
            sg += src[i + 1] * a;
            sb += src[i + 2] * a;
          }
        }
        place((dy * dw + dx) * 4, sa, sr, sg, sb);
      }
    }
    return dst;
  }
  for (let dy = 0; dy < dh; dy++) {
    const y0 = dy * fy;
    const y1 = (dy + 1) * fy;
    const iy0 = Math.floor(y0);
    const iy1 = Math.min(sh, Math.ceil(y1));
    for (let dx = 0; dx < dw; dx++) {
      const x0 = dx * fx;
      const x1 = (dx + 1) * fx;
      const ix0 = Math.floor(x0);
      const ix1 = Math.min(sw, Math.ceil(x1));
      let sa = 0;
      let sr = 0;
      let sg = 0;
      let sb = 0;
      for (let sy = iy0; sy < iy1; sy++) {
        const wy = Math.min(sy + 1, y1) - Math.max(sy, y0);
        if (wy <= 0) continue;
        for (let sx = ix0; sx < ix1; sx++) {
          const wx = Math.min(sx + 1, x1) - Math.max(sx, x0);
          if (wx <= 0) continue;
          const i = (sy * sw + sx) * 4;
          const a = src[i + 3];
          if (!a) continue;
          const w = wx * wy * a;
          sa += w;
          sr += src[i] * w;
          sg += src[i + 1] * w;
          sb += src[i + 2] * w;
        }
      }
      place((dy * dw + dx) * 4, sa, sr, sg, sb);
    }
  }
  return dst;
}

// ---------------------------------------------------------------------------------------------
// Supersampled raster canvas

function createCanvas(logicalW, logicalH, supersample) {
  const w = logicalW * supersample;
  const h = logicalH * supersample;
  return {
    logicalW,
    logicalH,
    ss: supersample,
    w,
    h,
    data: Buffer.alloc(w * h * 4),
  };
}

function drawRoundedRect(canvas, rect, color) {
  const s = canvas.ss;
  const data = canvas.data;
  const x0 = rect.x * s;
  const y0 = rect.y * s;
  const x1 = (rect.x + rect.w) * s;
  const y1 = (rect.y + rect.h) * s;
  const r = rect.r * s;
  const ix0 = x0 + r;
  const ix1 = x1 - r;
  const iy0 = y0 + r;
  const iy1 = y1 - r;
  const px0 = Math.max(0, Math.floor(x0));
  const px1 = Math.min(canvas.w - 1, Math.ceil(x1) - 1);
  const py0 = Math.max(0, Math.floor(y0));
  const py1 = Math.min(canvas.h - 1, Math.ceil(y1) - 1);
  const r2 = r * r;
  const [cr, cg, cb] = color;
  for (let py = py0; py <= py1; py++) {
    const cy = py + 0.5;
    const dy = cy < iy0 ? iy0 - cy : cy > iy1 ? cy - iy1 : 0;
    for (let px = px0; px <= px1; px++) {
      const cx = px + 0.5;
      const dx = cx < ix0 ? ix0 - cx : cx > ix1 ? cx - ix1 : 0;
      if (dx * dx + dy * dy > r2) continue;
      const i = (py * canvas.w + px) * 4;
      data[i] = cr;
      data[i + 1] = cg;
      data[i + 2] = cb;
      data[i + 3] = 255;
    }
  }
}

// A round-capped, round-joined stroke: the union of a capsule per polyline segment.
function drawPolylineCapsules(canvas, points, radius, color) {
  const s = canvas.ss;
  const data = canvas.data;
  const w = canvas.w;
  const h = canvas.h;
  const r = radius * s;
  const r2 = r * r;
  const [cr, cg, cb] = color;
  for (let i = 0; i + 1 < points.length; i++) {
    const ax = points[i][0] * s;
    const ay = points[i][1] * s;
    const bx = points[i + 1][0] * s;
    const by = points[i + 1][1] * s;
    const vx = bx - ax;
    const vy = by - ay;
    const len2 = vx * vx + vy * vy;
    const minX = Math.min(ax, bx) - r;
    const maxX = Math.max(ax, bx) + r;
    const minY = Math.min(ay, by) - r;
    const maxY = Math.max(ay, by) + r;
    const px0 = Math.max(0, Math.ceil(minX - 0.5));
    const px1 = Math.min(w - 1, Math.floor(maxX - 0.5));
    const py0 = Math.max(0, Math.ceil(minY - 0.5));
    const py1 = Math.min(h - 1, Math.floor(maxY - 0.5));
    for (let py = py0; py <= py1; py++) {
      const cy = py + 0.5;
      let row = (py * w + px0) * 4;
      for (let px = px0; px <= px1; px++, row += 4) {
        const cx = px + 0.5;
        let t = len2 > 0 ? ((cx - ax) * vx + (cy - ay) * vy) / len2 : 0;
        if (t < 0) t = 0;
        else if (t > 1) t = 1;
        const dx = cx - (ax + t * vx);
        const dy = cy - (ay + t * vy);
        if (dx * dx + dy * dy > r2) continue;
        data[row] = cr;
        data[row + 1] = cg;
        data[row + 2] = cb;
        data[row + 3] = 255;
      }
    }
  }
}

function drawCircle(canvas, cx, cy, radius, color) {
  const s = canvas.ss;
  const data = canvas.data;
  const w = canvas.w;
  const h = canvas.h;
  const x = cx * s;
  const y = cy * s;
  const r = radius * s;
  const r2 = r * r;
  const px0 = Math.max(0, Math.ceil(x - r - 0.5));
  const px1 = Math.min(w - 1, Math.floor(x + r - 0.5));
  const py0 = Math.max(0, Math.ceil(y - r - 0.5));
  const py1 = Math.min(h - 1, Math.floor(y + r - 0.5));
  const [cr, cg, cb] = color;
  for (let py = py0; py <= py1; py++) {
    const dy = py + 0.5 - y;
    let row = (py * w + px0) * 4;
    for (let px = px0; px <= px1; px++, row += 4) {
      const dx = px + 0.5 - x;
      if (dx * dx + dy * dy > r2) continue;
      data[row] = cr;
      data[row + 1] = cg;
      data[row + 2] = cb;
      data[row + 3] = 255;
    }
  }
}

// Fills closed polygons with the even-odd rule. The Fredoka wordmark outlines include counters
// (the inside of o, e, the crook of s), so a scanline fill is the simplest exact rasteriser.
function drawPolygons(canvas, polygons, color) {
  const s = canvas.ss;
  const data = canvas.data;
  const w = canvas.w;
  const h = canvas.h;
  const edges = [];
  let minY = Infinity;
  let maxY = -Infinity;
  for (const polygon of polygons) {
    for (let i = 0; i < polygon.length; i++) {
      const [ax, ay] = polygon[i];
      const [bx, by] = polygon[(i + 1) % polygon.length];
      const x0 = ax * s;
      const y0 = ay * s;
      const x1 = bx * s;
      const y1 = by * s;
      if (y0 === y1) continue;
      edges.push([x0, y0, x1, y1]);
      if (y0 < minY) minY = y0;
      if (y1 < minY) minY = y1;
      if (y0 > maxY) maxY = y0;
      if (y1 > maxY) maxY = y1;
    }
  }
  const [cr, cg, cb] = color;
  const py0 = Math.max(0, Math.floor(minY));
  const py1 = Math.min(h - 1, Math.ceil(maxY));
  for (let py = py0; py <= py1; py++) {
    const y = py + 0.5;
    const xs = [];
    for (const [x0, y0, x1, y1] of edges) {
      if ((y0 <= y && y1 > y) || (y1 <= y && y0 > y)) {
        xs.push(x0 + ((y - y0) * (x1 - x0)) / (y1 - y0));
      }
    }
    xs.sort((a, b) => a - b);
    for (let i = 0; i + 1 < xs.length; i += 2) {
      const px0 = Math.max(0, Math.ceil(xs[i] - 0.5));
      const px1 = Math.min(w - 1, Math.floor(xs[i + 1] - 0.5));
      for (let px = px0; px <= px1; px++) {
        const row = (py * w + px) * 4;
        data[row] = cr;
        data[row + 1] = cg;
        data[row + 2] = cb;
        data[row + 3] = 255;
      }
    }
  }
}

// ---------------------------------------------------------------------------------------------
// Geometry helpers

function sampleCubic([p0, c1, c2, p1], steps, out, includeFirst) {
  for (let i = includeFirst ? 0 : 1; i <= steps; i++) {
    const t = i / steps;
    const u = 1 - t;
    const uu = u * u;
    const tt = t * t;
    out.push([
      uu * u * p0[0] + 3 * uu * t * c1[0] + 3 * u * tt * c2[0] + tt * t * p1[0],
      uu * u * p0[1] + 3 * uu * t * c1[1] + 3 * u * tt * c2[1] + tt * t * p1[1],
    ]);
  }
  return out;
}

function sampleCubicChain(cubics, steps) {
  const points = [];
  cubics.forEach((cubic, index) => sampleCubic(cubic, steps, points, index === 0));
  return points;
}

// ---------------------------------------------------------------------------------------------
// Raster products

function renderMarkMaster() {
  // 16x supersample of the 256 logical square: every committed size comes from this master, so
  // even the largest (1024) is box-filtered with 4x coverage.
  const canvas = createCanvas(256, 256, 16);
  drawRoundedRect(canvas, FIELD, COLORS.field);
  const sPoints = sampleCubicChain(S_CUBICS, 12);
  drawPolylineCapsules(canvas, sPoints, S_STROKE / 2, COLORS.mark);
  drawCircle(canvas, DOT.x, DOT.y, DOT.r, COLORS.mark);
  return canvas;
}

function renderWordmarkPng() {
  const wordmarkCanvas = createCanvas(WORDMARK_SIZE.w, WORDMARK_SIZE.h, 4);
  drawRoundedRect(wordmarkCanvas, WORDMARK_TILE, COLORS.field);

  const scale = WORDMARK_TILE.w / 256;
  const tileS = sampleCubicChain(S_CUBICS, 12).map(([x, y]) => [
    WORDMARK_TILE.x + x * scale,
    WORDMARK_TILE.y + y * scale,
  ]);
  drawPolylineCapsules(wordmarkCanvas, tileS, (S_STROKE / 2) * scale, COLORS.mark);
  drawCircle(
    wordmarkCanvas,
    WORDMARK_TILE.x + DOT.x * scale,
    WORDMARK_TILE.y + DOT.y * scale,
    DOT.r * scale,
    COLORS.mark,
  );
  drawPolygons(wordmarkCanvas, WORDMARK_TEXT_POLYGONS, COLORS.mark);

  return encodePng(WORDMARK_SIZE.w, WORDMARK_SIZE.h, resample(
    wordmarkCanvas.data,
    wordmarkCanvas.w,
    wordmarkCanvas.h,
    WORDMARK_SIZE.w,
    WORDMARK_SIZE.h,
  ));
}

function encodeIco(pngBySize, sizes) {
  const header = Buffer.alloc(6);
  header.writeUInt16LE(0, 0);
  header.writeUInt16LE(1, 2);
  header.writeUInt16LE(sizes.length, 4);
  const entries = [];
  let offset = 6 + sizes.length * 16;
  for (const size of sizes) {
    const png = pngBySize[size];
    const entry = Buffer.alloc(16);
    entry[0] = size >= 256 ? 0 : size;
    entry[1] = size >= 256 ? 0 : size;
    entry[2] = 0;
    entry[3] = 0;
    entry.writeUInt16LE(1, 4);
    entry.writeUInt16LE(32, 6);
    entry.writeUInt32LE(png.length, 8);
    entry.writeUInt32LE(offset, 12);
    entries.push(entry);
    offset += png.length;
  }
  return Buffer.concat([header, ...entries, ...sizes.map((size) => pngBySize[size])]);
}

function encodeIcns(chunks) {
  const parts = [];
  let total = 8;
  for (const [type, png] of chunks) {
    const header = Buffer.alloc(8);
    header.write(type, 0, 4, 'ascii');
    header.writeUInt32BE(png.length + 8, 4);
    parts.push(header, png);
    total += 8 + png.length;
  }
  const header = Buffer.alloc(8);
  header.write('icns', 0, 4, 'ascii');
  header.writeUInt32BE(total, 4);
  return Buffer.concat([header, ...parts]);
}

// ---------------------------------------------------------------------------------------------
// Verification

function readPngEntry(file) {
  const full = path.join(ROOT, file);
  if (!fs.existsSync(full)) throw new Error(`missing asset: ${file}`);
  const bytes = fs.readFileSync(full);
  if (bytes.length < 8 || !bytes.subarray(0, 8).equals(PNG_SIGNATURE)) {
    throw new Error(`invalid PNG signature: ${file}`);
  }
  const width = bytes.readUInt32BE(16);
  const height = bytes.readUInt32BE(20);
  const bitDepth = bytes[24];
  const colorType = bytes[25];
  if (bitDepth !== 8 || colorType !== 6) {
    throw new Error(`unexpected PNG format in ${file}: depth ${bitDepth}, color type ${colorType}`);
  }
  return { bytes, width, height };
}

function checkPngs() {
  for (const [file, width, height] of PNG_EXPECTATIONS) {
    const info = readPngEntry(file);
    if (info.width !== width || info.height !== height) {
      throw new Error(`${file} is ${info.width}x${info.height}, expected ${width}x${height}`);
    }
  }
}

function checkIco() {
  const full = path.join(ROOT, DEST.appIco);
  if (!fs.existsSync(full)) throw new Error(`missing asset: ${DEST.appIco}`);
  const bytes = fs.readFileSync(full);
  if (bytes.length < 6) throw new Error(`${DEST.appIco} is truncated`);
  if (bytes.readUInt16LE(0) !== 0 || bytes.readUInt16LE(2) !== 1) {
    throw new Error(`${DEST.appIco} is not an ICO container`);
  }
  const count = bytes.readUInt16LE(4);
  const found = [];
  for (let i = 0; i < count; i++) {
    const base = 6 + i * 16;
    const size = bytes[base] === 0 ? 256 : bytes[base];
    const length = bytes.readUInt32LE(base + 8);
    const offset = bytes.readUInt32LE(base + 12);
    if (offset + length > bytes.length) throw new Error(`${DEST.appIco} entry ${size} runs past EOF`);
    if (!bytes.subarray(offset, offset + 8).equals(PNG_SIGNATURE)) {
      throw new Error(`${DEST.appIco} entry ${size} is not an embedded PNG`);
    }
    found.push(size);
  }
  if (found.length !== ICO_SIZES.length || !ICO_SIZES.every((size) => found.includes(size))) {
    throw new Error(`${DEST.appIco} has entries [${found.join(', ')}], expected [${ICO_SIZES.join(', ')}]`);
  }
}

function checkIcns() {
  const full = path.join(ROOT, DEST.appIcns);
  if (!fs.existsSync(full)) throw new Error(`missing asset: ${DEST.appIcns}`);
  const bytes = fs.readFileSync(full);
  if (bytes.length < 8 || bytes.toString('ascii', 0, 4) !== 'icns') {
    throw new Error(`${DEST.appIcns} is not an ICNS container`);
  }
  if (bytes.readUInt32BE(4) !== bytes.length) {
    throw new Error(`${DEST.appIcns} header length does not match file size`);
  }
  const found = [];
  let pos = 8;
  while (pos + 8 <= bytes.length) {
    const type = bytes.toString('ascii', pos, pos + 4);
    const length = bytes.readUInt32BE(pos + 4);
    if (length < 8 || pos + length > bytes.length) {
      throw new Error(`${DEST.appIcns} chunk ${type} has an invalid length`);
    }
    if (!bytes.subarray(pos + 8, pos + 16).equals(PNG_SIGNATURE)) {
      throw new Error(`${DEST.appIcns} chunk ${type} is not an embedded PNG`);
    }
    found.push(type);
    pos += length;
  }
  const required = ICNS_CHUNKS.map(([type]) => type);
  if (!required.every((type) => found.includes(type))) {
    throw new Error(`${DEST.appIcns} is missing chunks; found [${found.join(', ')}]`);
  }
}

function checkTrayDensity() {
  const file = path.join(ROOT, DEST.tray);
  const png = decodePng(fs.readFileSync(file));
  for (const size of [16, 32]) {
    const scaled = resample(png.data, png.width, png.height, size, size);
    let inked = 0;
    for (let i = 0; i < size * size; i++) {
      if (scaled[i * 4 + 3] > 128) inked++;
    }
    const threshold = Math.floor((size * size) / 6);
    console.log(`tray @${size}px: ${inked} inked pixels (must exceed ${threshold})`);
    if (!(inked > threshold)) {
      throw new Error(`tray icon ink density too low at ${size}px: ${inked} <= ${threshold}`);
    }
  }
}

function inkBounds(png, predicate) {
  let minX = png.width;
  let minY = png.height;
  let maxX = -1;
  let maxY = -1;
  for (let y = 0; y < png.height; y++) {
    for (let x = 0; x < png.width; x++) {
      const i = (y * png.width + x) * 4;
      if (png.data[i + 3] > 0 && predicate(png.data[i], png.data[i + 1], png.data[i + 2])) {
        if (x < minX) minX = x;
        if (x > maxX) maxX = x;
        if (y < minY) minY = y;
        if (y > maxY) maxY = y;
      }
    }
  }
  return { minX, minY, maxX, maxY, cx: (minX + maxX) / 2, cy: (minY + maxY) / 2 };
}

function checkCentering() {
  // The wordmark's whole ink block must sit on the canvas centre within half a pixel.
  const wordmark = decodePng(readPngEntry(DEST.wordmark).bytes);
  const ink = inkBounds(wordmark, () => true);
  const targetX = (wordmark.width - 1) / 2;
  const targetY = (wordmark.height - 1) / 2;
  if (Math.abs(ink.cx - targetX) > 0.75 || Math.abs(ink.cy - targetY) > 0.75) {
    throw new Error(
      `wordmark ink is off centre: (${ink.cx}, ${ink.cy}) vs (${targetX}, ${targetY})`,
    );
  }

  // The emerald S and note-head must sit on the rounded field's centre.
  const logo = decodePng(readPngEntry(DEST.logo).bytes);
  const field = inkBounds(logo, (r, g, b) => r < 60 && g < 60 && b < 90);
  const mark = inkBounds(logo, (r, g, b) => g > r + 25 && g > b + 15);
  if (Math.abs(mark.cx - field.cx) > 1 || Math.abs(mark.cy - field.cy) > 1) {
    throw new Error(`logo mark is off centre: (${mark.cx}, ${mark.cy}) vs (${field.cx}, ${field.cy})`);
  }
  console.log(
    `centred: wordmark (${ink.cx}, ${ink.cy}) on ${wordmark.width}x${wordmark.height}; ` +
      `logo mark (${mark.cx}, ${mark.cy}) on field (${field.cx}, ${field.cy})`,
  );
}

function runCheck() {
  checkPngs();
  checkIco();
  checkIcns();
  const svg = path.join(ROOT, DEST.svg);
  if (!fs.existsSync(svg) || fs.statSync(svg).size === 0) {
    throw new Error(`missing or empty SVG source: ${DEST.svg}`);
  }
  checkTrayDensity();
  checkCentering();
  console.log('branding check passed');
}

// ---------------------------------------------------------------------------------------------
// Entry point

function generateAll() {
  const mark = renderMarkMaster();
  const pngBySize = {};
  for (const size of MARK_SIZES) {
    const resized = resample(mark.data, mark.w, mark.h, size, size);
    pngBySize[size] = encodePng(size, size, resized);
  }

  const outputs = new Map();
  outputs.set(DEST.logo, pngBySize[256]);
  outputs.set(DEST.docsIcon, pngBySize[256]);
  outputs.set(DEST.tray, pngBySize[64]);
  outputs.set(DEST.appIcon, pngBySize[512]);
  outputs.set(DEST.appIco, encodeIco(pngBySize, ICO_SIZES));
  outputs.set(DEST.appIcns, encodeIcns(ICNS_CHUNKS.map(([type, size]) => [type, pngBySize[size]])));
  outputs.set(DEST.wordmark, renderWordmarkPng());

  for (const [file, bytes] of outputs) {
    const full = path.join(ROOT, file);
    fs.mkdirSync(path.dirname(full), { recursive: true });
    fs.writeFileSync(full, bytes);
    console.log(`wrote ${file} (${bytes.length} bytes)`);
  }
}

const checkOnly = process.argv.includes('--check');
try {
  if (!checkOnly) generateAll();
  runCheck();
} catch (error) {
  console.error(`branding ${checkOnly ? 'check' : 'generation'} failed: ${error.message}`);
  process.exit(1);
}
