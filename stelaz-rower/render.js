// node render.js [katalog_na_podglad_png]
const { chromium } = require('playwright'); const path = require('path');
(async () => {
  const b = await chromium.launch(); const pg = await b.newPage({ viewport: { width: 1123, height: 794 }, deviceScaleFactor: 1.6 });
  await pg.goto('file://' + path.join(__dirname, 'stelaz.html'));
  await pg.pdf({ path: path.join(__dirname, 'stelaz.pdf'), preferCSSPageSize: true, printBackground: true });
  if (process.argv[2]) { const s = await pg.$$('section'); for (let i = 0; i < s.length; i++) await s[i].screenshot({ path: `${process.argv[2]}/p${i + 1}.png` }); }
  await b.close();
})();
