/**
 * Invariants of the app configuration: each one closes a finding of the security
 * review, and a careless edit (or a Capacitor upgrade) could reopen it silently.
 */
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const raiz = fileURLToPath(new URL('..', import.meta.url));
const lee = (ruta) => readFileSync(`${raiz}${ruta}`, 'utf8');
const config = JSON.parse(lee('capacitor.config.json'));
const manifiesto = lee('android/app/src/main/AndroidManifest.xml');
const PAQUETE = 'android/app/src/main/java/com/comebackgolf/app';
const CORE =
  'node_modules/@capacitor/android/capacitor/src/main/java/com/getcapacitor/plugin';

test('server.url is an https origin with no path', () => {
  // With a path the bridge origin rule is invalid and Capacitor falls back to a
  // JavaScript interface open to every frame
  const url = new URL(config.server.url);
  assert.equal(url.protocol, 'https:');
  assert.equal(url.pathname, '/');
  assert.equal(config.server.url, url.origin);
});

test('the app starts where the installed web app starts', () => {
  assert.equal(config.server.appStartPath, '/start');
});

test('the error page exists and retries without stacking history', () => {
  assert.ok(existsSync(`${raiz}www/${config.server.errorPath}`));
  const pagina = lee(`www/${config.server.errorPath}`);
  // Back retries the failed load; with no history, the start path replaces the page
  assert.match(pagina, /window\.history\.back\(\)/);
  assert.match(
    pagina,
    /location\.replace\('https:\/\/www\.comebackgolf\.com\/start'\)/,
  );
  assert.doesNotMatch(pagina, /location\.href\s*=/);
});

test('no cleartext, mixed content or extra navigation', () => {
  assert.notEqual(config.server.cleartext, true);
  assert.equal(config.server.allowNavigation, undefined);
  assert.equal(config.android.allowMixedContent, false);
  assert.doesNotMatch(manifiesto, /usesCleartextTraffic="true"/);
});

test('the web app can tell it runs inside the app', () => {
  assert.equal(config.appendUserAgent, 'ComebackGolfApp');
});

test('no backup and no device transfer of the app data', () => {
  assert.match(manifiesto, /android:allowBackup="false"/);
  assert.match(manifiesto, /android:fullBackupContent="false"/);
  assert.match(
    manifiesto,
    /android:dataExtractionRules="@xml\/data_extraction_rules"/,
  );
  const reglas = lee('android/app/src/main/res/xml/data_extraction_rules.xml');
  for (const seccion of ['cloud-backup', 'device-transfer']) {
    const cuerpo = reglas.match(
      new RegExp(`<${seccion}>([\\s\\S]*?)</${seccion}>`),
    )[1];
    for (const dominio of [
      'root',
      'file',
      'database',
      'sharedpref',
      'external',
    ]) {
      assert.match(
        cuerpo,
        new RegExp(`<exclude domain="${dominio}" path="\\." />`),
        `${seccion}: ${dominio}`,
      );
    }
    assert.doesNotMatch(cuerpo, /<include/);
  }
});

test('only the expected permissions, foreground location included', () => {
  const permisos = [
    ...manifiesto.matchAll(/<uses-permission android:name="([^"]+)"/g),
  ].map((m) => m[1]);
  assert.deepEqual(permisos.sort(), [
    'android.permission.ACCESS_COARSE_LOCATION',
    'android.permission.ACCESS_FINE_LOCATION',
    'android.permission.INTERNET',
  ]);
});

test('only the launcher activity is exported', () => {
  const exportados = [
    ...manifiesto.matchAll(
      /<(activity|activity-alias|service|receiver|provider)\b[^>]*android:exported="true"[^>]*>/g,
    ),
  ];
  assert.equal(exportados.length, 1);
  assert.match(exportados[0][0], /android:name="\.MainActivity"/);
  assert.match(manifiesto, /android:name="android.intent.category.LAUNCHER"/);
});

test('the FileProvider only shares the cache and the camera photos', () => {
  const rutas = lee('android/app/src/main/res/xml/file_paths.xml');
  const elementos = [
    ...rutas.matchAll(/<([a-z-]+-path)\b[^>]*\bpath="([^"]*)"/g),
  ].map((m) => `${m[1]} ${m[2]}`);
  // The camera of the WebView's file picker writes to getExternalFilesDir(Pictures)
  assert.deepEqual(elementos, [
    'cache-path .',
    'external-files-path Pictures/',
  ]);
  assert.match(manifiesto, /<provider[\s\S]*?android:exported="false"/);
});

/** The @PluginMethod names of a Java plugin. */
const metodos = (codigo) =>
  [...codigo.matchAll(/@PluginMethod[^\n]*\n\s*public void (\w+)/g)]
    .map((m) => m[1])
    .sort();

for (const [nuestro, suyo, nombre] of [
  ['BlockedHttpPlugin', 'CapacitorHttp', 'CapacitorHttp'],
  ['BlockedCookiesPlugin', 'CapacitorCookies', 'CapacitorCookies'],
  ['BlockedWebViewPlugin', 'WebView', 'WebView'],
]) {
  test(`${nuestro} replaces every method of the core ${suyo}`, () => {
    const codigo = lee(`${PAQUETE}/${nuestro}.java`);
    assert.match(
      codigo,
      new RegExp(`@CapacitorPlugin\\(name = "${nombre}"\\)`),
    );
    // A Capacitor upgrade that adds a method would leave it reachable from JavaScript
    assert.deepEqual(metodos(codigo), metodos(lee(`${CORE}/${suyo}.java`)));
  });
}

test('the blocking plugins are registered before the bridge starts', () => {
  const actividad = lee(`${PAQUETE}/MainActivity.java`);
  const inicio = actividad.indexOf('super.onCreate');
  for (const clase of [
    'BlockedHttpPlugin',
    'BlockedCookiesPlugin',
    'BlockedWebViewPlugin',
  ]) {
    const registro = actividad.indexOf(`registerPlugin(${clase}.class)`);
    assert.ok(registro > -1 && registro < inicio, clase);
  }
  for (const interfaz of [
    'CapacitorCookiesAndroidInterface',
    'CapacitorHttpAndroidInterface',
  ]) {
    assert.match(
      actividad,
      new RegExp(`removeJavascriptInterface\\("${interfaz}"\\)`),
      interfaz,
    );
  }
});

test('signing material is never tracked', () => {
  const ignorados = lee('.gitignore');
  for (const patron of [
    '*.jks',
    '*.keystore',
    'keystore.properties',
    '*.p8',
    '*.p12',
    '*.pepk',
    '*.pem',
  ]) {
    assert.ok(ignorados.includes(patron), patron);
  }
});

test('the adaptive icon has a full-bleed Acid Lime background', () => {
  // capacitor-assets rewrites these files with an inset bitmap background, which
  // leaves a transparent ring on launchers that move or enlarge the layers
  for (const icono of ['ic_launcher', 'ic_launcher_round']) {
    const xml = lee(`android/app/src/main/res/mipmap-anydpi-v26/${icono}.xml`);
    assert.match(
      xml,
      /<background android:drawable="@color\/ic_launcher_background" \/>/,
      icono,
    );
  }
  assert.match(
    lee('android/app/src/main/res/values/ic_launcher_background.xml'),
    /<color name="ic_launcher_background">#DDF478<\/color>/i,
  );
});

test('the build tooling keeps its fixed versions and Gradle 8.14.4', () => {
  // Every project resolves the tooling through this rule (Dependabot advisories)
  assert.match(
    lee('android/settings.gradle'),
    /^apply from: 'versiones-corregidas\.gradle'$/m,
  );
  const regla = lee('android/versiones-corregidas.gradle');
  assert.match(regla, /gradle\.beforeProject/);
  assert.match(regla, /buildscript\.configurations\.configureEach/);
  const wrapper = lee('android/gradle/wrapper/gradle-wrapper.properties');
  assert.match(wrapper, /gradle-8\.14\.4-all\.zip/);
  // The official checksum of gradle-8.14.4-all.zip (services.gradle.org)
  assert.match(
    wrapper,
    /^distributionSha256Sum=e571f9dc2cafeabaf6319756838042bb27c3c1aad307d41c1400cb12dec7b9e0$/m,
  );
  assert.match(regla, /tasks\.register\('comprobarVersionesCorregidas'/);
  assert.match(
    lee('.github/workflows/ci.yml'),
    /jacocoTestCoverageVerification comprobarVersionesCorregidas/,
  );
});

test('the launcher shows «Comeback» and the system «Comeback Golf»', () => {
  // About ten characters fit under the icon on launchers such as the Pixel one
  const textos = lee('android/app/src/main/res/values/strings.xml');
  assert.match(textos, /<string name="title_activity_main">Comeback<\/string>/);
  assert.match(textos, /<string name="app_name">Comeback Golf<\/string>/);
});
