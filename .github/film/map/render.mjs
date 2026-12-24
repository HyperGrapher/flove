// Draws the app's dark map frame by frame: node render.mjs OUT_DIR [step]. Same camera every time, waits for the tiles.
import {createRequire} from 'module';
import fs from 'fs';
import path from 'path';
const need = createRequire(path.resolve(process.env.MAP_MODULES || '.', 'x.js'));
const {chromium} = need('playwright-core');
const dist = path.dirname(need.resolve('maplibre-gl'));
const out = process.argv[2];
const step = +(process.argv[3] || 1);
const style = JSON.parse(fs.readFileSync(process.env.MAP_STYLE, 'utf8'));
const A = [35.3, 37.035];
const B = [13.7729, 52.5524];
const R = Math.PI / 180;
const wx = (lon) => (lon + 180) / 360;
const wy = (lat) => 0.5 - Math.log(Math.tan(Math.PI / 4 + (lat * R) / 2)) / (2 * Math.PI);
const lonOf = (x) => x * 360 - 180;
const latOf = (y) => (2 * Math.atan(Math.exp((0.5 - y) * 2 * Math.PI)) - Math.PI / 2) / R;
const clamp = (v) => Math.min(1, Math.max(0, v));
const ease = (f, a, b) => {
  const p = clamp((f - a) / (b - a));
  return p * p * p * (p * (6 * p - 15) + 10);
};
const mix = (a, b, p) => a + (b - a) * p;
// the camera that puts point P at x, y of the picture at zoom z
const put = (P, x, y, z, w, h) => {
  const s = 512 * 2 ** z;
  return {zoom: z, center: [lonOf(wx(P[0]) - (x - w / 2) / s), latOf(wy(P[1]) - (y - h / 2) / s)]};
};
// on the way: the same curve the film draws
const curve = (t) => {
  const a = [wx(A[0]), wy(A[1])];
  const b = [wx(B[0]), wy(B[1])];
  const c = [(a[0] + b[0]) / 2 + 150 / 12881, (a[1] + b[1]) / 2 - 170 / 12881];
  const q = [0, 1].map((i) => (1 - t) ** 2 * a[i] + 2 * t * (1 - t) * c[i] + t * t * b[i]);
  return [lonOf(q[0]), latOf(q[1])];
};
const flights = {
  out: {
    w: 540, h: 960, dpr: 2, n: 270,
    cam(f) {
      const p = ease(f, 0, 135);
      const up = ease(f, 185, 265);
      const z = mix(15.2, 3.62, p) - 0.04 * ease(f, 100, 270);
      return put(A, mix(270, 452, p), mix(500, 712, p) + 62 * up, z, 540, 960);
    },
  },
  way: {
    w: 412, h: 915, dpr: 2, n: 240,
    cam(f) {
      const p = ease(f, 60, 240);
      const t = 0.8 * ease(f, 90, 330);
      const P = curve(t);
      return put(P, mix(338, 236, p), mix(560, 400, p), mix(3.35, 5.1, p), 412, 915);
    },
  },
  home: {
    w: 540, h: 960, dpr: 2, n: 180,
    cam(f) {
      return put(B, 270, 520, mix(5.1, 15.1, ease(f, -6, 86)) + 0.25 * ease(f, 80, 220), 540, 960);
    },
  },
};
const log = {};
const browser = await chromium.launch({
  executablePath: process.env.CHROME,
  args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist', '--no-sandbox'],
});
const run = async (name) => {
  const fl = flights[name];
  const dir = path.join(out, name);
  fs.mkdirSync(dir, {recursive: true});
  const page = await browser.newPage({viewport: {width: fl.w, height: fl.h}, deviceScaleFactor: fl.dpr});
  const bad = {};
  page.on('requestfailed', (r) => (bad[new URL(r.url()).pathname.split('/')[1]] = (bad[new URL(r.url()).pathname.split('/')[1]] || 0) + 1));
  page.on('response', (r) => r.status() >= 400 && (bad[r.status()] = (bad[r.status()] || 0) + 1));
  page.on('pageerror', (e) => (bad.error = String(e).slice(0, 200)));
  if (process.env.MAP_STUB) await (await import(process.env.MAP_STUB)).default(page);
  await page.setContent('<body style="margin:0;background:#0B0A10"><div id="m" style="width:100vw;height:100vh"></div>');
  // the page's clock moves one frame at a time, so labels fade at the film's speed
  await page.evaluate(() => {
    let t = 1000;
    window.tick = (ms) => (t += ms);
    performance.now = () => t;
  });
  await page.addStyleTag({path: path.join(dist, 'maplibre-gl.css')});
  await page.addScriptTag({path: path.join(dist, 'maplibre-gl.js')});
  await page.evaluate(
    ({style, cam}) =>
      new Promise((ok, no) => {
        const map = (window.map = new maplibregl.Map({
          container: 'm', style, ...cam, interactive: false, attributionControl: false, fadeDuration: 260,
          pixelRatio: window.devicePixelRatio, canvasContextAttributes: {preserveDrawingBuffer: true, antialias: true},
          maxTileCacheSize: 800, refreshExpiredTiles: false,
        }));
        map.once('load', ok);
        setTimeout(() => no(new Error('no map')), 90000);
      }),
    {style, cam: fl.cam(0)},
  );
  let slow = 0;
  const cams = [];
  for (let f = -24; f < fl.n; f += step) {
    const cam = fl.cam(Math.max(0, f));
    const r = await page.evaluate(
      async ({cam, first, ms}) => {
        const map = window.map;
        const frame = () => new Promise((ok) => (map.once('render', ok), map.triggerRepaint()));
        window.tick(ms);
        map.jumpTo(cam);
        await frame();
        const t = Date.now();
        while (!map.areTilesLoaded() && Date.now() - t < (first ? 40000 : 15000)) {
          await new Promise((ok) => setTimeout(ok, 15));
          await frame();
        }
        await frame();
        await frame();
        return {late: !map.areTilesLoaded(), data: map.getCanvas().toDataURL('image/jpeg', 0.96)};
      },
      {cam, first: f <= 0, ms: (1000 / 60) * step},
    );
    if (r.late) slow++;
    if (f >= 0) {
      cams.push([cam.center[0], cam.center[1], cam.zoom]);
      fs.writeFileSync(path.join(dir, `${String(cams.length).padStart(4, '0')}.jpg`), Buffer.from(r.data.split(',')[1], 'base64'));
    }
  }
  log[name] = {w: fl.w, h: fl.h, dpr: fl.dpr, slow, bad, cams};
  console.log(name, cams.length, 'late', slow, JSON.stringify(bad));
  await page.close();
};
const t0 = Date.now();
const done = await Promise.allSettled(Object.keys(flights).map(run));
done.forEach((d) => d.reason && console.log('ERR', String(d.reason).slice(0, 400)));
fs.writeFileSync(path.join(out, 'cams.json'), JSON.stringify(log));
console.log('seconds', Math.round((Date.now() - t0) / 1000));
await browser.close();
process.exit(done.some((d) => d.reason) ? 1 : 0);
