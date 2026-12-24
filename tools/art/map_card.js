// Takes the picture for the map card on Home: central Paris in Flove's own dark map style, without names and small
// paths, from OpenFreeMap (© OpenMapTiles © OpenStreetMap contributors). map_card.py then makes it lighter.
//   node tools/art/map_card.js <maplibre-gl.js 4.7.1> <out.png>
const { chromium } = require("playwright");
const fs = require("fs");
const path = require("path");

const [library, out] = process.argv.slice(2);
const style = JSON.parse(
  fs.readFileSync(path.join(__dirname, "../../core/map/src/main/res/raw/map_style_dark.json")),
);
style.layers = style.layers.filter((l) => l.type !== "symbol" && !/path|railway|pier|building|casing/.test(l.id));

(async () => {
  const browser = await chromium.launch({ args: ["--enable-unsafe-swiftshader", "--ignore-gpu-blocklist"] });
  const page = await browser.newPage({ viewport: { width: 400, height: 240 }, deviceScaleFactor: 2.5 });
  await page.setContent('<body style="margin:0"><div id="m" style="width:400px;height:240px"></div>');
  await page.addScriptTag({ path: library });
  await page.evaluate(
    (s) =>
      new Promise((done) => {
        const map = new maplibregl.Map({
          container: "m", style: s, center: [2.3468, 48.8565], zoom: 13.3, bearing: -18,
          attributionControl: false, preserveDrawingBuffer: true, fadeDuration: 0,
        });
        map.once("idle", done);
      }),
    style,
  );
  await page.screenshot({ path: out });
  await browser.close();
})();
