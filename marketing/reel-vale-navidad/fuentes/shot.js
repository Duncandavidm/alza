const { chromium } = require('playwright');
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 700, height: 1360 } });
  const go = async (q, out) => { await p.goto('file://' + process.cwd() + '/screens.html?' + q); await p.evaluate(() => document.fonts.ready); await p.screenshot({ path: out, omitBackground: true }); };
  for (const k of ['meta', 'hoy', 'frame']) await go('k=' + k, `scr_${k}.png`);
  require('fs').mkdirSync('cel', { recursive: true });
  for (let i = 0; i < 60; i++) await go(`k=celebra&t=${(i / 30).toFixed(4)}`, `cel/${String(i).padStart(3, '0')}.png`);
  await b.close();
})();
