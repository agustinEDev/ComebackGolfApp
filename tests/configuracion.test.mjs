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

// The return from Google's sign-in (web ADR-014)

/** Every <intent-filter> of the manifest, with its attributes and its body. */
const filtros = [
  ...manifiesto.matchAll(/<intent-filter([^>]*)>([\s\S]*?)<\/intent-filter>/g),
].map((m) => ({ atributos: m[1], cuerpo: m[2] }));

test('the app claims the return from Google, verified, and nothing else of the site', () => {
  const deVer = filtros.filter((f) =>
    f.cuerpo.includes('android.intent.action.VIEW'),
  );
  // One App Link: every other address of the site stays in the browser
  assert.equal(deVer.length, 1);
  const [vuelta] = deVer;
  assert.match(vuelta.atributos, /android:autoVerify="true"/);
  for (const categoria of ['DEFAULT', 'BROWSABLE']) {
    assert.match(
      vuelta.cuerpo,
      new RegExp(`android.intent.category.${categoria}"`),
    );
  }
  const datos = [...vuelta.cuerpo.matchAll(/<data\b([^>]*)\/>/g)].map((m) =>
    Object.fromEntries(
      [...m[1].matchAll(/android:(\w+)="([^"]*)"/g)].map((a) => [a[1], a[2]]),
    ),
  );
  // An exact path: `pathPrefix` or `pathPattern` would claim more than the return
  assert.deepEqual(datos, [
    {
      scheme: 'https',
      host: new URL(config.server.url).host,
      path: '/auth/google/app-callback',
    },
  ]);
});

test('the app does not claim the return address of the web', () => {
  // Android hands a claimed address to the app for everyone: also for whoever signs
  // in from the browser on a phone with the app, whose state the app does not have
  assert.doesNotMatch(manifiesto, /"\/auth\/google\/callback"/);
  assert.doesNotMatch(
    manifiesto,
    /android:(pathPrefix|pathPattern|pathAdvancedPattern|pathSuffix)=/,
  );
});

test('the claimed path is the one the activity accepts', () => {
  const vuelta = lee(`${PAQUETE}/VueltaDeGoogle.java`);
  assert.match(vuelta, /RUTA = "\/auth\/google\/app-callback";/);
  // And it reads the site from the Capacitor configuration, not from a constant
  assert.doesNotMatch(vuelta, /comebackgolf\.com/);
  assert.match(
    lee(`${PAQUETE}/MainActivity.java`),
    /VueltaDeGoogle\.de\(intent, bridge\.getServerUrl\(\)\)/,
  );
});

test('the plugin that opens Google adds no method JavaScript can call', () => {
  const plugin = lee(`${PAQUETE}/GoogleEnPestanaPlugin.java`);
  // None of its own. Every Capacitor plugin inherits a few (listeners and
  // permissions): it declares no permissions and notifies no listeners
  assert.deepEqual(metodos(plugin), []);
  assert.doesNotMatch(
    plugin,
    /PluginCall|@PluginMethod|notifyListeners|@Permission|permissions\s*=/,
  );
  // Only Google's sign-in, over https
  assert.match(plugin, /GOOGLE = "accounts\.google\.com";/);
  assert.match(plugin, /OAUTH = "\/o\/oauth2\/";/);
  // No Capacitor plugin was added for this: the web page could call those
  const dependencias = JSON.parse(lee('package.json')).dependencies;
  assert.deepEqual(Object.keys(dependencias).sort(), [
    '@capacitor/android',
    '@capacitor/core',
  ]);
});

test('Google is sent to a browser by name, and a return is only taken while one is expected', () => {
  const plugin = lee(`${PAQUETE}/GoogleEnPestanaPlugin.java`);
  // An open Intent could be answered, on old Androids, by any app claiming the address
  assert.match(plugin, /pestana\.intent\.setPackage\(navegador\);/);
  assert.match(
    plugin,
    /SalidaAGoogle\.apunta\(getContext\(\), url\.getQueryParameter\("state"\)\);/,
  );
  assert.match(
    lee(`${PAQUETE}/MainActivity.java`),
    /vuelta != null && SalidaAGoogle\.gasta\(this, Uri\.parse\(vuelta\)\.getQueryParameter\("state"\)\)/,
  );
});

test('the app only looks for the browsers that show Custom Tabs', () => {
  const consultas = [...manifiesto.matchAll(/<queries>([\s\S]*?)<\/queries>/g)];
  assert.equal(consultas.length, 1);
  const acciones = [
    ...consultas[0][1].matchAll(/<action android:name="([^"]+)"/g),
  ].map((m) => m[1]);
  assert.deepEqual(acciones, [
    'android.support.customtabs.action.CustomTabsService',
  ]);
  // Nothing wider: no <package>, no VIEW of every site, no QUERY_ALL_PACKAGES
  assert.doesNotMatch(consultas[0][1], /<package|<data|<provider/);
  assert.doesNotMatch(manifiesto, /QUERY_ALL_PACKAGES/);
});

test('the extras of the Intent that starts the app are dropped before Capacitor reads them', () => {
  const actividad = lee(`${PAQUETE}/MainActivity.java`);
  const quita = actividad.indexOf('getIntent().replaceExtras((Bundle) null);');
  const arranca = actividad.indexOf('super.onCreate(savedInstanceState);');
  assert.ok(quita > 0 && quita < arranca);
});

test('Custom Tabs come from a pinned version of the AndroidX library', () => {
  assert.match(
    lee('android/variables.gradle'),
    /androidxBrowserVersion = '\d+\.\d+\.\d+'/,
  );
  assert.match(
    lee('android/app/build.gradle'),
    /implementation "androidx\.browser:browser:\$androidxBrowserVersion"/,
  );
});

// The system bars follow the web app's theme (1 Dec 2026): until the web app says
// which one it shows, the strips around the WebView take the brand background of
// the system theme, not Android's generic one
test('the window background is the brand one of each system theme', () => {
  const estilos = lee('android/app/src/main/res/values/styles.xml');
  const tema = estilos.slice(
    estilos.indexOf('name="AppTheme.NoActionBar"'),
    estilos.indexOf('</style>', estilos.indexOf('name="AppTheme.NoActionBar"')),
  );
  assert.match(
    tema,
    /name="android:windowBackground">@color\/fondo_de_la_ventana</,
  );
  for (const [carpeta, color] of [
    ['values', '#F8F7F2'],
    ['values-night', '#222D24'],
  ]) {
    assert.match(
      lee(`android/app/src/main/res/${carpeta}/colores_de_la_ventana.xml`),
      new RegExp(`name="fondo_de_la_ventana">${color}<`),
      carpeta,
    );
  }
});

test('the system bars plugin is the only one of ours with methods, and takes one', () => {
  const plugin = lee(`${PAQUETE}/BarrasDelSistemaPlugin.java`);
  assert.match(plugin, /@CapacitorPlugin\(name = "BarrasDelSistema"\)/);
  assert.deepEqual(metodos(plugin), ['ponTema']);
  const actividad = lee(`${PAQUETE}/MainActivity.java`);
  const registro = actividad.indexOf(
    'registerPlugin(BarrasDelSistemaPlugin.class)',
  );
  assert.ok(registro > -1 && registro < actividad.indexOf('super.onCreate'));
  assert.deepEqual(metodos(lee(`${PAQUETE}/GoogleEnPestanaPlugin.java`)), []);
});

// The release bundle is signed with the upload key, and nothing of it lives in
// the repository: the path, the alias and both passwords come from the
// environment of the one process that builds it (scripts/firmar-aab.sh)
const VARIABLES_DE_FIRMA = [
  'CG_UPLOAD_KEYSTORE',
  'CG_UPLOAD_STORE_PASSWORD',
  'CG_UPLOAD_KEY_ALIAS',
  'CG_UPLOAD_KEY_PASSWORD',
];

test('the release build is signed from the environment only', () => {
  const gradle = lee('android/app/build.gradle');
  assert.match(gradle, /signingConfigs\s*\{[\s\S]*release\s*\{/);
  for (const variable of VARIABLES_DE_FIRMA) {
    assert.match(
      gradle,
      new RegExp(`System\\.getenv\\('${variable}'\\)`),
      variable,
    );
  }
  // Applied to the release build type, and only when every value is there
  assert.match(gradle, /signingConfig\s*=?\s*signingConfigs\.release/);
  // Every value, not any
  assert.match(gradle, /firmaCompleta\s*=\s*valoresDeFirma\.values\(\)\.every/);
  // Store and key passwords are not swapped
  assert.match(
    gradle,
    /storePassword System\.getenv\('CG_UPLOAD_STORE_PASSWORD'\)/,
  );
  assert.match(
    gradle,
    /keyPassword System\.getenv\('CG_UPLOAD_KEY_PASSWORD'\)/,
  );
});

test('no signing secret is written in the build files', () => {
  for (const ruta of [
    'android/app/build.gradle',
    'android/gradle.properties',
  ]) {
    const texto = lee(ruta);
    assert.doesNotMatch(texto, /(store|key)Password\s*=?\s*['"]/i, ruta);
    assert.doesNotMatch(texto, /storeFile\s*=?\s*file\(\s*['"]/, ruta);
  }
});

test('half the signing values is an error, none is an unsigned build', () => {
  const gradle = lee('android/app/build.gradle');
  // None: the CI builds the release unsigned, as before
  assert.match(
    gradle,
    /if\s*\(\s*firmaCompleta\s*\)\s*\{\s*signingConfig\s*=\s*signingConfigs\.release\s*\}/,
  );
  // Some but not all: a clear failure, never a half-signed bundle, and only when a
  // release task runs (a stray variable in a shell must not break debug builds)
  assert.match(gradle, /throw new GradleException\(/);
  assert.match(gradle, /gradle\.taskGraph\.whenReady/);
  assert.match(gradle, /Release/);
});

test('the signing script reads the password without echo and keeps it in memory', () => {
  const ruta = 'scripts/firmar-aab.sh';
  assert.ok(existsSync(`${raiz}${ruta}`), ruta);
  const script = lee(ruta);
  assert.match(script, /^#!\/usr\/bin\/env bash/);
  assert.match(script, /set -euo pipefail/);
  assert.match(script, /read -r -s/);
  // Passed only to the Gradle process, never written to a file
  assert.doesNotMatch(script, /(PASSWORD|clave)[^\n]*>\s*[^&\s]/);
  assert.doesNotMatch(script, /^\s*export\s+CG_UPLOAD_(STORE|KEY)_PASSWORD/m);
  assert.match(script, /bundleRelease/);
  assert.doesNotMatch(script, /set -[a-z]*x|xtrace/);
  // Never downloads a package just before signing
  assert.match(script, /npx --no-install cap sync android/);
  assert.doesNotMatch(script, /npx (?!--no-install)/);
  // The key password is asked too (blank: the store one), and keytool takes the
  // store one from the environment, not from its arguments
  assert.equal((script.match(/read -r -s/g) ?? []).length, 2);
  assert.match(script, /-storepass:env/);
  // A relative keystore path is made absolute: Gradle resolves it elsewhere
  assert.match(script, /almacen="\$\(cd "\$\(dirname "\$almacen"\)" && pwd\)/);
  // The real check: the bundle certificate is the upload key's
  assert.match(script, /"\$huella_del_aab" != "\$huella_de_la_clave"/);
  // The bundle is checked: signed, and with the upload certificate
  assert.match(script, /jarsigner"?\s+-verify/);
  assert.match(script, /keytool"?\s+-list/);
});
