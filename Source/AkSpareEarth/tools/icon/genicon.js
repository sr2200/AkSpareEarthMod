// Draws the mod icon (assets/ak_spare_earth/icon.png): the entry portal (netherite top and bottom, diamond sides,
// green light) with a small spare Earth in it, as 32x32 pixel art scaled up to 128x128 without smoothing.
// No libraries needed (writes the PNG itself).
// Usage (in Source/AkSpareEarth): node tools/icon/genicon.js src/main/resources/assets/ak_spare_earth/icon.png
const fs = require('fs');
const zlib = require('zlib');

const N = 32;
const SCALE = 4;
const px = Array.from({ length: N }, () => Array(N).fill(null));
const hex = h => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16), 255];
const C = {
  outline: hex('#1B1620'),
  neth: hex('#4A444B'), nethLight: hex('#6E6670'), nethDark: hex('#322D34'),
  dia: hex('#4FD8D0'), diaLight: hex('#B4FBF3'), diaDark: hex('#2A9C9C'),
  portal: hex('#1F9A45'), portalLight: hex('#4FE070'), portalDark: hex('#126B33'),
  sea: hex('#3478E0'), seaLight: hex('#7CB8FF'), seaDark: hex('#2150A8'),
  land: hex('#8BD94A'), landDark: hex('#4F9A2E'), ice: hex('#F2FAFF'),
};
const set = (x, y, c) => { if (x >= 0 && y >= 0 && x < N && y < N) px[y][x] = c; };
const rect = (x0, y0, x1, y1, c) => { for (let y = y0; y <= y1; y++) for (let x = x0; x <= x1; x++) set(x, y, c); };

// A 6x6 block: lit top and left edges, shaded bottom and right edges, with a small mark in the middle
const block = (x, y, base, light, dark) => {
  rect(x, y, x + 5, y + 5, base);
  rect(x, y, x + 4, y, light); rect(x, y, x, y + 4, light);
  rect(x + 1, y + 5, x + 5, y + 5, dark); rect(x + 5, y + 1, x + 5, y + 5, dark);
  set(x + 2, y + 2, light); set(x + 3, y + 3, dark);
};

// outline behind the frame: a plus-like shape, because the corners of the frame are left open (as in the README)
rect(6, 0, 25, 31, C.outline);
rect(0, 6, 31, 25, C.outline);
// frame: 3 blocks on each side around an 18x18 opening
for (let i = 0; i < 3; i++) {
  block(7 + i * 6, 1, C.neth, C.nethLight, C.nethDark);
  block(7 + i * 6, 25, C.neth, C.nethLight, C.nethDark);
  block(1, 7 + i * 6, C.dia, C.diaLight, C.diaDark);
  block(25, 7 + i * 6, C.dia, C.diaLight, C.diaDark);
}
// portal light: a swirl around the centre
for (let y = 7; y <= 24; y++) {
  for (let x = 7; x <= 24; x++) {
    const dx = x + 0.5 - 16, dy = y + 0.5 - 16;
    const v = Math.sin(Math.atan2(dy, dx) * 3 + Math.hypot(dx, dy) * 0.75);
    set(x, y, v > 0.55 ? C.portalLight : v < -0.45 ? C.portalDark : C.portal);
  }
}
// the Earth, 14 px across. o: outline, s/S/l: sea (normal, dark, light), g/G: land (normal, dark), w: ice
const earth = [
  '....oooooo....',
  '..oosswwssoo..',
  '.olllsswsggSo.',
  '.ollggsssgggo.',
  'ollggggssggGSo',
  'olgggggsssgGSo',
  'osggggsssssSSo',
  'ossgggssggsSSo',
  'osssggsggggGSo',
  'ossssssgggGGSo',
  '.ossgsssgGGSo.',
  '.osssssSgGSSo.',
  '..ooSSwwSSoo..',
  '....oooooo....',
];
const key = { o: C.outline, s: C.sea, S: C.seaDark, l: C.seaLight, g: C.land, G: C.landDark, w: C.ice };
earth.forEach((row, j) => [...row].forEach((k, i) => { if (key[k]) set(9 + i, 9 + j, key[k]); }));

// ---- PNG ----
const W = N * SCALE;
const raw = Buffer.alloc((W * 4 + 1) * W);
for (let y = 0; y < W; y++) {
  for (let x = 0; x < W; x++) {
    raw.set(px[Math.floor(y / SCALE)][Math.floor(x / SCALE)] || [0, 0, 0, 0], y * (W * 4 + 1) + 1 + x * 4);
  }
}
const crcTable = Array.from({ length: 256 }, (_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xEDB88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = buf => { let c = 0xFFFFFFFF; for (const b of buf) c = crcTable[(c ^ b) & 0xFF] ^ (c >>> 8); return (c ^ 0xFFFFFFFF) >>> 0; };
const chunk = (type, data) => {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type), data]);
  const c = Buffer.alloc(4); c.writeUInt32BE(crc(td));
  return Buffer.concat([len, td, c]);
};
const ihdr = Buffer.alloc(13);
ihdr.writeUInt32BE(W, 0); ihdr.writeUInt32BE(W, 4); ihdr[8] = 8; ihdr[9] = 6;
const png = Buffer.concat([Buffer.from([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]), chunk('IHDR', ihdr),
  chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
fs.writeFileSync(process.argv[2], png);
console.log('wrote', process.argv[2], W + 'x' + W);
