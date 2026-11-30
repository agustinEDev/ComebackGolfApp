/**
 * Builds the source images that `@capacitor/assets` turns into every icon and
 * splash screen size, from the brand stamps in `assets/brand/`.
 *
 * The two tools are not dependencies of the project: sharp ships libvips under
 * LGPL-3.0, outside the licence allow-list, and the icons only change when the brand
 * does. Install them without saving, generate, and commit the images:
 *
 *   npm install --no-save @capacitor/assets@4.0.0 sharp@0.35.6
 *   node scripts/build-asset-sources.mjs
 *   npx capacitor-assets generate --android --iconBackgroundColor '#ddf478' \
 *     --iconBackgroundColorDark '#ddf478' --splashBackgroundColor '#f8f7f2' \
 *     --splashBackgroundColorDark '#222d24'
 *
 * capacitor-assets also rewrites AndroidManifest.xml and the adaptive icon XML: keep
 * only the image changes (the icon background is a full-bleed colour on purpose).
 *
 * The icon is the web app's one (Deep Forest stamp on Acid Lime), so people who
 * installed the web app recognise it. Proportions are relative to the canvas.
 */
import { readFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import sharp from 'sharp';

const raiz = fileURLToPath(new URL('..', import.meta.url));
const OFF_WHITE = '#f8f7f2';
const DEEP_FOREST = '#222d24';
const ACID_LIME = '#ddf478';

const sello = (color) => readFile(`${raiz}assets/brand/stamp-${color}.svg`);

/** The stamp, `alto` pixels high, centred on a `lado` square of `fondo`. */
async function compone({ lado, alto, color, fondo, salida }) {
  const dibujo = await sharp(await sello(color), { density: 1200 })
    .resize({ height: Math.round(alto) })
    .png()
    .toBuffer();
  await sharp({
    create: { width: lado, height: lado, channels: 4, background: fondo },
  })
    .composite([{ input: dibujo, gravity: 'center' }])
    .png()
    .toFile(`${raiz}assets/${salida}`);
}

const TRANSPARENTE = { r: 0, g: 0, b: 0, alpha: 0 };

// Legacy icon, shown whole: the same 57 % as the web app's maskable icon
await compone({
  lado: 1024,
  alto: 1024 * 0.57,
  color: 'deep',
  fondo: ACID_LIME,
  salida: 'icon-only.png',
});
// Adaptive icon: @capacitor/assets insets each layer by 16.7 %, the size of the
// safe zone the launchers keep, so this fraction is of the visible icon
await compone({
  lado: 1024,
  alto: 1024 * 0.64,
  color: 'deep',
  fondo: TRANSPARENTE,
  salida: 'icon-foreground.png',
});
await sharp({
  create: { width: 1024, height: 1024, channels: 4, background: ACID_LIME },
})
  .png()
  .toFile(`${raiz}assets/icon-background.png`);
// Splash screens, light and dark, as the web app's own launch screen
await compone({
  lado: 2732,
  alto: 2732 * 0.2,
  color: 'deep',
  fondo: OFF_WHITE,
  salida: 'splash.png',
});
await compone({
  lado: 2732,
  alto: 2732 * 0.2,
  color: 'acid',
  fondo: DEEP_FOREST,
  salida: 'splash-dark.png',
});

console.log('Asset sources written to assets/');
