/**
 * Invariants of the app configuration: each one closes a finding of the security
 * review, and a careless edit (or a Capacitor upgrade) could reopen it silently.
 */
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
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

test('the start path exists in the local web folder (Capacitor iOS checks it)', () => {
  // With server.url Capacitor iOS still looks for webDir + appStartPath before loading the
  // remote site, and quits at launch if it is missing (exit code 1). It is never shown
  assert.ok(existsSync(`${raiz}www${config.server.appStartPath}/index.html`));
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

test('the app claims the returns from Google and Apple, verified, and nothing else of the site', () => {
  const deVer = filtros.filter((f) =>
    f.cuerpo.includes('android.intent.action.VIEW'),
  );
  // One App Link per provider: every other address of the site stays in the browser
  assert.equal(deVer.length, 2);
  const rutas = [];
  for (const vuelta of deVer) {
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
    assert.equal(datos.length, 1);
    assert.deepEqual(Object.keys(datos[0]).sort(), ['host', 'path', 'scheme']);
    assert.equal(datos[0].scheme, 'https');
    assert.equal(datos[0].host, new URL(config.server.url).host);
    rutas.push(datos[0].path);
  }
  assert.deepEqual(rutas, [
    '/auth/google/app-callback',
    '/auth/apple/app-callback',
  ]);
});

test('the app does not claim the return address of the web', () => {
  // Android hands a claimed address to the app for everyone: also for whoever signs
  // in from the browser on a phone with the app, whose state the app does not have
  assert.doesNotMatch(manifiesto, /"\/auth\/google\/callback"/);
  assert.doesNotMatch(manifiesto, /"\/auth\/apple\/callback"/);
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
  const deApple = lee(`${PAQUETE}/VueltaDeApple.java`);
  assert.match(deApple, /RUTA = "\/auth\/apple\/app-callback";/);
  assert.doesNotMatch(deApple, /comebackgolf\.com/);
  assert.match(
    lee(`${PAQUETE}/MainActivity.java`),
    /VueltaDeApple\.de\(intent, bridge\.getServerUrl\(\)\)/,
  );
  // Both go through the same check of the site, the path and the scheme
  for (const clase of ['VueltaDeGoogle', 'VueltaDeApple']) {
    assert.match(
      lee(`${PAQUETE}/${clase}.java`),
      /VueltaAlSitio\.deLaRuta\(intent, servidor, RUTA\)/,
      clase,
    );
  }
});

test("Apple's return takes only ticket, state and error, each in the API's form", () => {
  const vuelta = lee(`${PAQUETE}/VueltaDeApple.java`);
  const formas = Object.fromEntries(
    [
      ...vuelta.matchAll(/FORMAS\.put\("(\w+)", Pattern\.compile\((.+)\)\);/g),
    ].map((m) => [m[1], m[2]]),
  );
  assert.deepEqual(Object.keys(formas).sort(), ['error', 'state', 'ticket']);
  // Bounded, and of an alphabet that needs no escaping in the page
  assert.equal(formas.ticket, '"[A-Za-z0-9._-]{1," + LARGO_DEL_TICKET + "}"');
  assert.equal(formas.error, '"[a-z_]{1," + LARGO_DEL_ERROR + "}"');
  assert.equal(formas.state, '"(login|link):[0-9a-f]{32}\\\\.app"');
  // The API's own limits, written here by hand: if the API changes them, change
  // these. LARGO_DEL_TICKET is LONGITUD_MAXIMA_DEL_TICKET of
  // src/modules/user/application/dto/apple_dto.py (the longest ticket of
  // infrastructure/security/sello_de_vuelta.py, 2095, rounded up); LARGO_DEL_ERROR
  // is TOPE_DEL_ERROR of infrastructure/api/v1/apple_callback_routes.py
  assert.match(vuelta, /LARGO_DEL_TICKET = 2100;/);
  assert.match(vuelta, /LARGO_DEL_ERROR = 64;/);
  // Without a state only `error=generic` (the API's ERROR_GENERICO, what it sends
  // when it could not check the state); it gets in while Apple is awaited
  assert.match(vuelta, /ERROR_SIN_ESTADO = "generic";/);
  assert.match(
    vuelta,
    /!valores\.containsKey\("state"\) && !ERROR_SIN_ESTADO\.equals\(valores\.get\("error"\)\)/,
  );
  // Exactly one of ticket and error, and the query written again by the app
  assert.match(
    vuelta,
    /valores\.containsKey\("ticket"\) == valores\.containsKey\("error"\)/,
  );
  assert.match(
    vuelta,
    /limpia\.appendQueryParameter\(clave, valores\.get\(clave\)\)/,
  );
  // A return of Apple only spends Apple's wait
  assert.match(
    lee(`${PAQUETE}/MainActivity.java`),
    /deApple != null && SalidaAApple\.dejaPasar\(this, Uri\.parse\(deApple\)\.getQueryParameter\("state"\)\)/,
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
    '@capacitor/ios',
  ]);
});

test('Google is sent to a browser by name, and a return is only taken while one is expected', () => {
  const plugin = lee(`${PAQUETE}/GoogleEnPestanaPlugin.java`);
  // An open Intent could be answered, on old Androids, by any app claiming the address
  assert.match(
    lee(`${PAQUETE}/PestanaDelNavegador.java`),
    /pestana\.intent\.setPackage\(navegador\);/,
  );
  assert.match(plugin, /PestanaDelNavegador\.abre\(getActivity\(\), url\)/);
  // With no Custom Tabs, only the default browser, by name, never a chooser
  const pestana = lee(`${PAQUETE}/PestanaDelNavegador.java`);
  assert.match(
    pestana,
    /resolveActivity\(cualquierWeb\(\), PackageManager\.MATCH_DEFAULT_ONLY\)/,
  );
  assert.match(pestana, /!"android"\.equals\(paquete\)/);
  assert.match(
    pestana,
    /new Intent\(Intent\.ACTION_VIEW, url\)\.addCategory\(Intent\.CATEGORY_BROWSABLE\)\.setPackage\(navegador\)/,
  );
  assert.match(pestana, /if \(navegador == null\) \{\s*return false;\s*\}/);
  for (const clase of ['GoogleEnPestanaPlugin', 'AppleEnPestanaPlugin']) {
    assert.match(
      lee(`${PAQUETE}/${clase}.java`),
      /!PestanaDelNavegador\.abre\(getActivity\(\), url\) && !PestanaDelNavegador\.enElNavegador\(getActivity\(\), url\)/,
      clase,
    );
    // Nothing opened: the page is told it is back, never Capacitor's chooser
    assert.match(
      lee(`${PAQUETE}/${clase}.java`),
      /getBridge\(\)\.getWebView\(\)\.evaluateJavascript\(PestanaDelNavegador\.DE_QUE_VOLVIO, null\);/,
      clase,
    );
  }
  // The page is told the same way as on iOS
  assert.equal(
    pestana.match(/DE_QUE_VOLVIO = "([^"]+)";/)[1],
    lee(
      `ios/App/ReglasNativas/Sources/ReglasNativas/AvisoALaPagina.swift`,
    ).match(/static let deQueVolvio = "([^"]+)"/)[1],
  );
  assert.match(
    plugin,
    /SalidaAGoogle\.apunta\(getContext\(\), url\.getQueryParameter\("state"\)\);/,
  );
  assert.match(
    lee(`${PAQUETE}/MainActivity.java`),
    /vuelta != null && SalidaAGoogle\.gasta\(this, Uri\.parse\(vuelta\)\.getQueryParameter\("state"\)\)/,
  );
});

test("Apple's sign-in opens in a Custom Tab and never in the WebView", () => {
  const plugin = lee(`${PAQUETE}/AppleEnPestanaPlugin.java`);
  assert.match(plugin, /@CapacitorPlugin\(name = "AppleEnPestana"\)/);
  // No method of its own, as Google's: nothing JavaScript can call
  assert.deepEqual(metodos(plugin), []);
  assert.doesNotMatch(
    plugin,
    /PluginCall|@PluginMethod|notifyListeners|@Permission|permissions\s*=/,
  );
  // Apple's authorization as the web app writes it, over https, in a named browser
  assert.match(plugin, /APPLE = "appleid\.apple\.com";/);
  assert.match(plugin, /AUTORIZACION = "\/auth\/authorize";/);
  assert.match(plugin, /ENTRADA = "\/auth";/);
  assert.match(plugin, /PestanaDelNavegador\.abre\(getActivity\(\), url\)/);
  assert.match(
    plugin,
    /SalidaAApple\.apunta\(getContext\(\), url\.getQueryParameter\("state"\)\);/,
  );
  // Every address of Apple's sign-in is taken: never handed back to Capacitor,
  // which could load it in the WebView
  const metodo = plugin.slice(
    plugin.indexOf('public Boolean shouldOverrideLoad'),
    plugin.indexOf(
      '\n    }\n',
      plugin.indexOf('public Boolean shouldOverrideLoad'),
    ) + 7,
  );
  assert.equal([...metodo.matchAll(/return null;/g)].length, 1);
  assert.match(metodo, /if \(!esLaEntradaDeApple\(url\)\) \{\s*return null;/);
  assert.match(metodo, /\}\s*return true;\s*\}\s*$/);
  assert.doesNotMatch(metodo, /return false/);
  // And nothing in the configuration lets the WebView navigate there
  assert.equal(config.server.allowNavigation, undefined);
  // Registered before the bridge starts, like Google's
  const actividad = lee(`${PAQUETE}/MainActivity.java`);
  const registro = actividad.indexOf(
    'registerPlugin(AppleEnPestanaPlugin.class)',
  );
  assert.ok(registro > -1 && registro < actividad.indexOf('super.onCreate'));
});

test('the app only looks for browsers: those with Custom Tabs, and the default one', () => {
  const consultas = [...manifiesto.matchAll(/<queries>([\s\S]*?)<\/queries>/g)];
  assert.equal(consultas.length, 1);
  const intenciones = [
    ...consultas[0][1].matchAll(/<intent>([\s\S]*?)<\/intent>/g),
  ].map((m) =>
    [...m[1].matchAll(/<(\w+) ([^>]*?)\s*\/>/g)]
      .map((e) => `${e[1]} ${e[2].replace(/\s+/g, ' ')}`)
      .sort(),
  );
  assert.deepEqual(intenciones, [
    [
      'action android:name="android.support.customtabs.action.CustomTabsService"',
    ],
    // A page of any https site: what only browsers answer (PestanaDelNavegador)
    [
      'action android:name="android.intent.action.VIEW"',
      'category android:name="android.intent.category.BROWSABLE"',
      'data android:scheme="https"',
    ],
  ]);
  // Nothing wider: no <package>, no <provider>, no QUERY_ALL_PACKAGES
  assert.doesNotMatch(consultas[0][1], /<package|<provider/);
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
  // Every other plugin of ours: none with a method
  const conMetodos = readdirSync(`${raiz}${PAQUETE}`)
    .filter((f) => f.endsWith('.java'))
    .filter((f) => metodos(lee(`${PAQUETE}/${f}`)).length > 0)
    .filter((f) => !f.startsWith('Blocked'));
  assert.deepEqual(conMetodos, ['BarrasDelSistemaPlugin.java']);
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

// The iOS app (2 Dec 2026): the same hardening, in Swift. Each invariant mirrors an
// Android one above; the Swift rules themselves are tested with `swift test` in
// ios/App/ReglasNativas

const IOS = 'ios/App/App';
const plist = lee(`${IOS}/Info.plist`);
const proyecto = lee('ios/App/App.xcodeproj/project.pbxproj');
const CORE_IOS = 'node_modules/@capacitor/ios/Capacitor/Capacitor';
const REGLAS = 'ios/App/ReglasNativas/Sources/ReglasNativas';

/** The value of a key of the Info.plist, as written. */
const dePlist = (clave) =>
  plist.match(
    new RegExp(`<key>${clave}</key>\\s*<string>([^<]*)</string>`),
  )?.[1];

/** Every value of an array of the Info.plist or the entitlements. */
const listaDe = (texto, clave) => {
  const cuerpo = texto.match(
    new RegExp(`<key>${clave}</key>\\s*<array>([\\s\\S]*?)</array>`),
  )?.[1];
  return cuerpo
    ? [...cuerpo.matchAll(/<string>([^<]*)<\/string>/g)].map((m) => m[1])
    : undefined;
};

/** Every value of a build setting in the Xcode project. */
const ajustes = (nombre) =>
  [...proyecto.matchAll(new RegExp(`\\b${nombre} = ([^;]+);`, 'g'))].map((m) =>
    m[1].replace(/^"|"$/g, ''),
  );

/** jsName and the method names of a Swift plugin. */
const pluginSwift = (codigo) => ({
  nombre: codigo.match(/public let jsName = "([^"]+)"/)?.[1],
  metodos: [...codigo.matchAll(/CAPPluginMethod\(name: "(\w+)"/g)]
    .map((m) => m[1])
    .sort(),
});

/** The name of a Java plugin. */
const nombreJava = (codigo) =>
  codigo.match(/@CapacitorPlugin\(name = "([^"]+)"\)/)?.[1];

test('iOS: the bundle and the signing team are the app ones, signed automatically', () => {
  assert.deepEqual(ajustes('PRODUCT_BUNDLE_IDENTIFIER'), [
    config.appId,
    config.appId,
  ]);
  assert.deepEqual(ajustes('DEVELOPMENT_TEAM'), ['K3ZB78KK3A', 'K3ZB78KK3A']);
  assert.deepEqual(ajustes('CODE_SIGN_STYLE'), ['Automatic', 'Automatic']);
  assert.deepEqual(ajustes('CODE_SIGN_ENTITLEMENTS'), [
    'App/App.entitlements',
    'App/App.entitlements',
  ]);
  // No certificate, profile or key in the project: Xcode picks them
  assert.doesNotMatch(proyecto, /PROVISIONING_PROFILE|CODE_SIGN_IDENTITY\[/);
});

test('iOS: the deployment target is 17.4, the first with https returns for Google', () => {
  // ASWebAuthenticationSession.Callback.https needs iOS 17.4: with it as the floor,
  // Google's sign-in never falls back to Safari
  const objetivos = ajustes('IPHONEOS_DEPLOYMENT_TARGET');
  assert.ok(objetivos.length > 0);
  for (const objetivo of objetivos) {
    assert.equal(objetivo, '17.4');
  }
  // Not below what Capacitor itself requires
  const minimo = Number(
    lee('ios/App/CapApp-SPM/Package.swift').match(
      /platforms: \[\.iOS\(\.v(\d+)\)\]/,
    )[1],
  );
  assert.ok(17.4 >= minimo);
  // The Swift rules are built for the same floor
  assert.match(
    lee('ios/App/ReglasNativas/Package.swift'),
    /platforms: \[\.iOS\("17\.4"\)/,
  );
  // And no code path for older systems is left in the Google plugin
  assert.doesNotMatch(
    lee(`${IOS}/GoogleEnPestanaPlugin.swift`),
    /#available|@available/,
  );
});

test('iOS: an iPhone app, in portrait', () => {
  // Owner decision: iPhone only. No iPad, so no iPad orientations
  const familias = ajustes('TARGETED_DEVICE_FAMILY');
  assert.ok(familias.length > 0);
  for (const familia of familias) assert.equal(familia, '1');
  assert.deepEqual(listaDe(plist, 'UISupportedInterfaceOrientations'), [
    'UIInterfaceOrientationPortrait',
  ]);
  assert.doesNotMatch(plist, /UISupportedInterfaceOrientations~ipad/);
  // Every iPhone that runs iOS 17.4 is arm64
  assert.deepEqual(listaDe(plist, 'UIRequiredDeviceCapabilities'), ['arm64']);
});

test('iOS: Capacitor is the same version as on Android, by Swift Package Manager', () => {
  const paquete = JSON.parse(lee('package.json'));
  const version = paquete.dependencies['@capacitor/ios'];
  assert.equal(version, paquete.dependencies['@capacitor/android']);
  assert.equal(version, paquete.dependencies['@capacitor/core']);
  assert.equal(version, paquete.devDependencies['@capacitor/cli']);
  assert.match(
    lee('ios/App/CapApp-SPM/Package.swift'),
    new RegExp(`capacitor-swift-pm\\.git", exact: "${version}"`),
  );
  assert.ok(!existsSync(`${raiz}ios/App/Podfile`), 'no CocoaPods');
});

test('iOS: the home screen shows «Comeback» and the system «Comeback Golf»', () => {
  assert.equal(dePlist('CFBundleDisplayName'), 'Comeback');
  assert.equal(dePlist('CFBundleName'), 'Comeback Golf');
});

test('iOS: HTTPS only, with no exception of App Transport Security', () => {
  // No key at all: the defaults allow no arbitrary loads and no exception domain
  assert.doesNotMatch(
    plist,
    /NSAppTransportSecurity|NSAllowsArbitraryLoads|NSExceptionDomains/,
  );
});

test('iOS: the WebView only navigates within the site, which keeps its service worker', () => {
  assert.equal(config.ios.limitsNavigationsToAppBoundDomains, true);
  // The site and its API (its cookies live on the API host); nothing else
  assert.deepEqual(listaDe(plist, 'WKAppBoundDomains'), [
    new URL(config.server.url).host,
    'api.comebackgolf.com',
  ]);
});

test('iOS: the app claims no address of the site, and only shares its sign-in credentials', () => {
  // Google's return is handed back by the authentication session, which needs the
  // site as a web credentials domain. No `applinks`: no address of the site opens
  // the app, so the returns of the web's own sign-in stay in Safari
  assert.deepEqual(
    listaDe(
      lee(`${IOS}/App.entitlements`),
      'com.apple.developer.associated-domains',
    ),
    [`webcredentials:${new URL(config.server.url).host}`],
  );
  assert.doesNotMatch(plist, /CFBundleURLTypes|CFBundleURLSchemes/);
});

test('iOS: the app may sign in with Apple, and has no other capability', () => {
  const derechos = lee(`${IOS}/App.entitlements`);
  assert.deepEqual(listaDe(derechos, 'com.apple.developer.applesignin'), [
    'Default',
  ]);
  assert.deepEqual(
    [...derechos.matchAll(/<key>([^<]+)<\/key>/g)].map((m) => m[1]).sort(),
    [
      'com.apple.developer.applesignin',
      'com.apple.developer.associated-domains',
    ],
  );
});

test('iOS: the Apple sheet takes the web contract, and nothing of the person is logged', () => {
  const plugin = lee(`${IOS}/EntrarConApplePlugin.swift`);
  // The name and the one method the web app calls (web `appleSignIn.js`)
  assert.deepEqual(pluginSwift(plugin), {
    nombre: 'EntrarConApple',
    metodos: ['entra'],
  });
  assert.match(plugin, /@objc func entra\(_ call: CAPPluginCall\)/);
  assert.match(plugin, /call\.getString\("nonce"\)/);
  // A call is never left unanswered when the plugin is gone
  assert.match(
    plugin,
    /\[weak self\] in\s*guard let self else \{\s*EntrarConApplePlugin\.rechaza\(call, \.fallo\)\s*return\s*\}/,
  );
  // The nonce and the window are checked before any sheet: no window, no sheet
  assert.match(
    plugin,
    /guard EntradaConApple\.esUnNonceValido\(nonce\), let nonce else \{\s*EntrarConApplePlugin\.rechaza\(call, \.nonceInvalido\)\s*return\s*\}\s*guard let ventana = ventanaDeLaApp\(\) else \{\s*EntrarConApplePlugin\.rechaza\(call, \.fallo\)\s*return\s*\}/,
  );
  assert.doesNotMatch(plugin, /UIWindow\(\)/);
  assert.ok(
    plugin.indexOf('esUnNonceValido') < plugin.indexOf('performRequests()'),
  );
  // One sheet at a time: a new call replaces the open one, whose call fails. A shown
  // sheet is cancelled, and the new one is only shown once nothing is closing
  assert.match(
    plugin,
    /let comienzo = turno\.empieza\(nuevo, Pendiente\(call: call, ancla: ancla\)\)\s*if let sustituida = comienzo\.sustituida \{\s*if sustituida\.mostrada \{\s*cierra\(sustituida\.hoja\)\s*\}\s*EntrarConApplePlugin\.rechaza\(sustituida\.llamada\.call, \.fallo\)\s*\}\s*if comienzo\.arrancaYa \{\s*nuevo\.performRequests\(\)\s*\}/,
  );
  // The waiting sheet is shown when the cancelled one answers, or after a short wait
  assert.match(
    plugin,
    /vieja\.cancel\(\)\s*DispatchQueue\.main\.asyncAfter\(deadline: \.now\(\) \+ EntradaConApple\.esperaAlSustituir\) \{ \[weak self\] in\s*self\?\.turno\.cerro\(vieja\)\?\.performRequests\(\)\s*\}/,
  );
  assert.match(
    plugin,
    /if let pendiente = turno\.termina\(controller\) \{\s*con\(pendiente\.call\)\s*\} else \{\s*turno\.cerro\(controller\)\?\.performRequests\(\)\s*\}/,
  );
  // Every answer goes through the turn, on the main thread
  assert.equal((plugin.match(/turno\.termina\(/g) ?? []).length, 1);
  assert.equal((plugin.match(/turno\.cerro\(/g) ?? []).length, 2);
  assert.equal((plugin.match(/performRequests\(\)/g) ?? []).length, 3);
  assert.equal(
    (
      plugin.match(
        /DispatchQueue\.main\.async \{ \[weak self\] in\s*self\?\.responde\(controller\)/g,
      ) ?? []
    ).length,
    2,
  );
  // A sheet the person is still using is never closed behind their back
  assert.doesNotMatch(
    plugin,
    /NotificationCenter|EnterBackground|EnterForeground|BecomeActive|esperaAlVolver/,
  );
  // Name and email, with the hash as the request's nonce
  assert.match(plugin, /requestedScopes = \[\.fullName, \.email\]/);
  assert.match(plugin, /peticion\.nonce = nonce/);
  assert.match(
    plugin,
    /EntradaConApple\.respuesta\(\s*codigo: credencial\.authorizationCode,\s*token: credencial\.identityToken,\s*nombre: credencial\.fullName\s*\)/,
  );
  assert.match(
    plugin,
    /EntradaConApple\.falloDe\(dominio: nsError\.domain, codigo: nsError\.code\)/,
  );
  // The code the web app checks first for a closed sheet
  const reglas = lee(`${REGLAS}/EntradaConApple.swift`);
  assert.match(reglas, /case cancelado\n/);
  // One rejection, with a fixed message per code (an exhaustive switch) and the code,
  // never Apple's error
  const rechazos = [...plugin.matchAll(/call\.reject\(([^\n]*)\)/g)];
  assert.equal(rechazos.length, 1);
  assert.equal(rechazos[0][1], 'mensaje(fallo), fallo.rawValue, nil, datos');
  // Apple's numeric error code goes with a `fallo`, for Sentry; nothing of the person
  assert.match(
    plugin,
    /let datos = EntradaConApple\.datosDelFallo\(dominio: nsError\.domain, codigo: nsError\.code\)/,
  );
  assert.match(
    plugin,
    /EntrarConApplePlugin\.rechaza\(call, fallo, datos: datos\)/,
  );
  const casos = [...reglas.matchAll(/^\s*case (\w+)/gm)].map((m) => m[1]);
  const mensajes = plugin.slice(plugin.indexOf('static func mensaje('));
  assert.match(mensajes, /switch fallo \{/);
  for (const caso of casos) {
    assert.match(mensajes, new RegExp(`case \\.${caso}: return "[^"]+"`), caso);
  }
  assert.doesNotMatch(
    mensajes.slice(0, mensajes.indexOf('\n    }\n')),
    /default:/,
  );
  assert.doesNotMatch(
    plugin,
    /print\(|NSLog|os_log|Logger\(|CAPLog|localizedDescription/,
  );
  // The sheet hangs from the app's own window
  assert.match(plugin, /presentationContextProvider = ancla/);
  // Apple's sign-in never loads in the WebView, nor goes to Safari, and the page that
  // went there is told it is back. Only its authorization paths
  assert.match(reglas, /static let autorizacion = "\/auth"/);
  assert.match(
    plugin,
    /guard EntradaConApple\.esLaAutorizacionDeApple\(navigationAction\.request\.url\) else \{\s*return nil\s*\}(?:\s*\/\/[^\n]*\n)*\s*if EntradaConApple\.avisaALaPagina\(destinoPrincipal: navigationAction\.targetFrame\?\.isMainFrame\) \{\s*DispatchQueue\.main\.async \{ \[weak self\] in\s*self\?\.avisaALaPaginaDeQueVolvio\(\)\s*\}\s*\}\s*return true/,
  );
  assert.match(reglas, /static let apple = "appleid\.apple\.com"/);
  assert.doesNotMatch(plugin, /UIApplication\.shared\.open/);
  // In the Sources build phase, not only declared
  assert.match(proyecto, /\/\* EntrarConApplePlugin\.swift in Sources \*\/,/);
});

test('iOS: the plugins find the app window and tell the page the same way', () => {
  const comun = lee(`${IOS}/VentanaDeLaApp.swift`);
  assert.match(comun, /extension CAPPlugin \{/);
  assert.match(comun, /bridge\?\.webView\?\.window/);
  assert.match(comun, /UIWindowScene/);
  assert.match(
    comun,
    /bridge\?\.webView\?\.evaluateJavaScript\(AvisoALaPagina\.deQueVolvio\)/,
  );
  // The event the web listens to, written once, in the Swift rules
  assert.match(
    lee(`${REGLAS}/AvisoALaPagina.swift`),
    /static let deQueVolvio = "window\.dispatchEvent\(new Event\('focus'\)\)"/,
  );
  for (const fichero of readdirSync(`${raiz}${IOS}`).filter((f) =>
    f.endsWith('.swift'),
  )) {
    assert.doesNotMatch(lee(`${IOS}/${fichero}`), /dispatchEvent/, fichero);
  }
  assert.match(proyecto, /\/\* VentanaDeLaApp\.swift in Sources \*\/,/);
  for (const plugin of ['GoogleEnPestanaPlugin', 'EntrarConApplePlugin']) {
    const codigo = lee(`${IOS}/${plugin}.swift`);
    assert.match(codigo, /ventanaDeLaApp\(\)/, plugin);
    assert.match(codigo, /avisaALaPaginaDeQueVolvio\(\)/, plugin);
    assert.doesNotMatch(
      codigo,
      /func ventanaDeLaApp|UIWindowScene|func avisaDeQueVolvio/,
      plugin,
    );
  }
});

test("iOS: a new window to Apple's sign-in is refused, not sent to Safari, and the page told", () => {
  // `window.open` reaches the UI delegate, not the navigation policy: Capacitor's
  // would open the address in Safari. Its own front, before the cookie prompts one
  const delante = lee(`${IOS}/SinVentanasDeApple.swift`);
  assert.match(
    delante,
    /createWebViewWith configuration: WKWebViewConfiguration,[\s\S]*?if EntradaConApple\.esLaAutorizacionDeApple\(navigationAction\.request\.url\) \{(?:\s*\/\/[^\n]*\n)*\s*DispatchQueue\.main\.async \{ \[weak webView\] in\s*webView\?\.evaluateJavaScript\(AvisoALaPagina\.deQueVolvio\)\s*\}\s*return nil\s*\}\s*return destino\?\.webView\?\(/,
  );
  // Everything else reaches the cookie prompts front, and through it Capacitor's
  assert.match(
    delante,
    /override func forwardingTarget\(for selector: Selector!\) -> Any\? \{\s*if let destino, destino\.responds\(to: selector\) \{\s*return destino\s*\}/,
  );
  assert.match(
    delante,
    /override func responds\(to selector: Selector!\) -> Bool \{\s*return super\.responds\(to: selector\) \|\| \(destino\?\.responds\(to: selector\) \?\? false\)/,
  );
  assert.match(proyecto, /\/\* SinVentanasDeApple\.swift in Sources \*\/,/);
  assert.doesNotMatch(
    lee(`${IOS}/SinPreguntasDeCapacitor.swift`),
    /Apple|createWebViewWith/,
  );
  // In front of the cookie prompts one, which stays in front of Capacitor's
  const vista = lee(`${IOS}/MainViewController.swift`);
  assert.match(
    vista,
    /let sinVentanas = SinVentanasDeApple\(destino: sinPreguntas\)\s*sinVentanasDeApple = sinVentanas\s*webView\?\.uiDelegate = sinVentanas/,
  );
  assert.match(vista, /private var sinVentanasDeApple: SinVentanasDeApple\?/);
});

test('iOS: Capacitor logs nothing, so no plugin result reaches the console', () => {
  // CAPLog prints every result going "TO JS" and the bridge script logs the calls:
  // the Apple sheet's code, token and name with them. Only on iOS: no Android plugin
  // returns anything of the person
  assert.equal(config.ios.loggingBehavior, 'none');
  assert.equal(config.loggingBehavior, undefined);
  assert.equal(config.android.loggingBehavior, undefined);
  const descriptor = lee(`${CORE_IOS}/CAPInstanceDescriptor.swift`);
  assert.match(descriptor, /config\[keyPath: "ios\.loggingBehavior"\]/);
  assert.match(
    lee(`${CORE_IOS}/CAPBridgeViewController.swift`),
    /CAPLog\.enableLogging = configuration\.loggingEnabled/,
  );
});

test('iOS: no native HTTP or cookies patching the web app', () => {
  assert.equal(config.plugins.CapacitorHttp.enabled, false);
  assert.equal(config.plugins.CapacitorCookies.enabled, false);
});

for (const [nuestro, suyo, java] of [
  ['BlockedHttpPlugin', 'CapacitorHttp', 'BlockedHttpPlugin'],
  ['BlockedCookiesPlugin', 'CapacitorCookies', 'BlockedCookiesPlugin'],
  ['BlockedWebViewPlugin', 'WebView', 'BlockedWebViewPlugin'],
]) {
  test(`iOS: ${nuestro} replaces every method of the core ${suyo}`, () => {
    const codigo = lee(`${IOS}/${nuestro}.swift`);
    const nuestroPlugin = pluginSwift(codigo);
    // The same name as the core plugin and as the Android one
    assert.deepEqual(
      nuestroPlugin,
      pluginSwift(lee(`${CORE_IOS}/Plugins/${suyo}.swift`)),
    );
    assert.equal(
      nuestroPlugin.nombre,
      nombreJava(lee(`${PAQUETE}/${java}.java`)),
    );
    // Each method rejects, and nothing else
    for (const metodo of nuestroPlugin.metodos) {
      assert.match(
        codigo,
        new RegExp(
          `@objc func ${metodo}\\(_ call: CAPPluginCall\\) \\{ bloquea\\(call\\) \\}`,
        ),
        metodo,
      );
    }
    assert.match(codigo, /call\.unavailable\(/);
    assert.doesNotMatch(codigo, /call\.resolve|URLSession|HTTPCookie/);
  });
}

test('iOS: our plugins are registered on the bridge before the first page loads', () => {
  const vista = lee(`${IOS}/MainViewController.swift`);
  const alCargar = vista.slice(
    vista.indexOf('override open func capacitorDidLoad()'),
  );
  for (const clase of [
    'BlockedHttpPlugin',
    'BlockedCookiesPlugin',
    'BlockedWebViewPlugin',
    'GoogleEnPestanaPlugin',
    'EntrarConApplePlugin',
    'BarrasDelSistemaPlugin',
  ]) {
    assert.match(
      alCargar,
      new RegExp(`registerPluginInstance\\(${clase}\\(\\)\\)`),
      clase,
    );
  }
  // capacitorDidLoad runs in loadView, before viewDidLoad loads the page
  const capacitor = lee(`${CORE_IOS}/CAPBridgeViewController.swift`);
  assert.ok(
    capacitor.indexOf(
      'capacitorDidLoad()',
      capacitor.indexOf('func loadView()'),
    ) <
      capacitor.indexOf(
        'loadWebView()',
        capacitor.indexOf('func viewDidLoad()'),
      ),
  );
  // The screen is ours wherever iOS creates it
  assert.match(
    lee(`${IOS}/SceneDelegate.swift`),
    /rootViewController = MainViewController\(\)/,
  );
  assert.doesNotMatch(
    lee(`${IOS}/SceneDelegate.swift`),
    /CAPBridgeViewController\(\)/,
  );
  assert.match(
    lee(`${IOS}/Base.lproj/Main.storyboard`),
    /customClass="MainViewController" customModule="App"/,
  );
});

test('iOS: the bridge only listens to the main frame of the site', () => {
  const vista = lee(`${IOS}/MainViewController.swift`);
  assert.match(
    vista,
    /removeScriptMessageHandler\(forName: SoloElSitio\.nombre\)/,
  );
  assert.match(
    vista,
    /controlador\.add\(\s*SoloElSitio\(destino: manejador, servidor: bridge\.config\.serverURL\)/,
  );
  // The name Capacitor listens on, or the check would guard nothing
  const capacitor = lee(`${CORE_IOS}/WebViewDelegationHandler.swift`);
  const nombre = capacitor.match(/private let handlerName = "(\w+)"/)[1];
  assert.match(
    lee(`${IOS}/SoloElSitio.swift`),
    new RegExp(`static let nombre = "${nombre}"`),
  );
  const guarda = lee(`${IOS}/SoloElSitio.swift`);
  assert.match(guarda, /marco\.isMainFrame/);
  assert.match(
    guarda,
    /origen\.es\(protocolo: delMarco\.protocol, host: delMarco\.host, puerto: delMarco\.port\)/,
  );
});

test('iOS: the bridge only reaches the plugins the web app uses, by name', () => {
  // Capacitor builds a plugin from any Objective-C class name it is sent
  // (`NSClassFromString(call.pluginId)`): `CAPHttpPlugin` would put the core HTTP
  // plugin back over the blocking one. While that fallback exists, every message
  // must go through the allowlist of SoloElSitio
  const capacitor = lee(`${CORE_IOS}/CapacitorBridge.swift`);
  const despacho = capacitor.slice(capacitor.indexOf('func handleJSCall('));
  if (/NSClassFromString\(call\.pluginId\)/.test(despacho)) {
    const guarda = lee(`${IOS}/SoloElSitio.swift`);
    assert.match(
      guarda,
      /PuertaDelPuente\.deja\(tipo: cuerpo\?\["type"\] as\? String, plugin: cuerpo\?\["pluginId"\] as\? String\)/,
    );
    // Forwarded only after that check, once
    assert.equal(
      (guarda.match(/destino\?\.userContentController/g) ?? []).length,
      1,
    );
    assert.ok(
      guarda.indexOf('PuertaDelPuente.deja') <
        guarda.indexOf('destino?.userContentController'),
    );
  }
  const puerta = lee(`${REGLAS}/PuertaDelPuente.swift`);
  // Our system bars and Apple's sign-in sheet, and Capacitor's console log (its own
  // bridge script calls it). Not the core plugins (HTTP, cookies, WebView, SystemBars),
  // not class names, not Cordova
  assert.match(
    puerta,
    /static let permitidos: Set<String> = \["BarrasDelSistema", "Console", "EntrarConApple"\]/,
  );
  assert.equal(
    pluginSwift(lee(`${IOS}/EntrarConApplePlugin.swift`)).nombre,
    'EntrarConApple',
  );
  assert.equal(
    pluginSwift(lee(`${IOS}/BarrasDelSistemaPlugin.swift`)).nombre,
    'BarrasDelSistema',
  );
  assert.match(
    lee(`${CORE_IOS}/Plugins/Console.swift`),
    /public let jsName = "Console"/,
  );
  assert.match(puerta, /case "message":/);
  assert.match(puerta, /case "js\.error":/);
  assert.doesNotMatch(puerta, /case "cordova"/);
});

test('iOS: the plugin that opens Google has the Android name and adds no method', () => {
  const plugin = lee(`${IOS}/GoogleEnPestanaPlugin.swift`);
  const { nombre, metodos: suyos } = pluginSwift(plugin);
  assert.equal(
    nombre,
    nombreJava(lee(`${PAQUETE}/GoogleEnPestanaPlugin.java`)),
  );
  assert.deepEqual(suyos, []);
  assert.match(plugin, /public let pluginMethods: \[CAPPluginMethod\] = \[\]/);
  assert.doesNotMatch(plugin, /CAPPluginCall|notifyListeners|@objc func/);
  // In an authentication session that stops at the site's return, never in Safari
  assert.match(
    plugin,
    /ASWebAuthenticationSession\(url: url, callback: \.https\(host: ida\.host, path: ida\.ruta\)\)/,
  );
  assert.match(plugin, /VueltaDeGoogle\.direccion\(de: vuelta, para: ida\)/);
  assert.match(
    plugin,
    /SalidaAGoogle\.sigueViva\(desde: salida, ahora: Date\(\)\)/,
  );
  assert.doesNotMatch(plugin, /UIApplication\.shared\.open/);
  // Once it is Google's sign-in, the WebView never loads it and Capacitor never sends
  // it to Safari (a dead end there): if the session cannot start, the page is told
  assert.match(plugin, /abre\(url, ida\)\s*return true/);
  assert.match(
    plugin,
    /guard nueva\.start\(\) else \{\s*avisaALaPaginaDeQueVolvio\(\)\s*return\s*\}/,
  );
  // Only a main-frame navigation that the main frame of the site started
  assert.match(plugin, /IdaAGoogle\.laPideElSitio\(/);
  assert.match(plugin, /navigationAction\.targetFrame\?\.isMainFrame/);
  // The sheet hangs from the app's own window (VentanaDeLaApp), never from a window
  // of no scene
  assert.match(plugin, /guard let ventana = ventanaDeLaApp\(\) else/);
  assert.doesNotMatch(plugin, /ASPresentationAnchor\(\)/);
});

test('iOS: the session stops only at the returns of the site that Android knows', () => {
  const ida = lee(`${REGLAS}/IdaAGoogle.swift`);
  const android = lee(`${PAQUETE}/GoogleEnPestanaPlugin.java`);
  // Google's sign-in, as Android recognises it
  assert.match(ida, /static let google = "accounts\.google\.com"/);
  assert.match(android, /GOOGLE = "accounts\.google\.com";/);
  // Its two authorization paths, compared as written: no prefix, no dot segments
  assert.match(
    ida,
    /static let autorizaciones = \["\/o\/oauth2\/v2\/auth", "\/o\/oauth2\/auth"\]/,
  );
  assert.match(ida, /autorizaciones\.contains\(partes\.percentEncodedPath\)/);
  assert.doesNotMatch(ida, /hasPrefix/);
  // The web's return, which it asks for on iOS today, and the app's one (Android)
  const rutaDeLaApp = lee(`${PAQUETE}/VueltaDeGoogle.java`).match(
    /RUTA = "([^"]+)";/,
  )[1];
  assert.match(
    ida,
    new RegExp(
      `static let vueltas = \\["/auth/google/callback", "${rutaDeLaApp}"\\]`,
    ),
  );
  // The life of a trip is the Android one
  assert.match(
    lee(`${REGLAS}/SalidaAGoogle.swift`),
    /static let vida: TimeInterval = 10 \* 60/,
  );
  assert.match(
    lee(`${PAQUETE}/NotaDeSalida.java`),
    /VIDA_MS = 10 \* 60 \* 1000L;/,
  );
});

test('iOS: the system bars plugin has the Android name and its one method', () => {
  const plugin = lee(`${IOS}/BarrasDelSistemaPlugin.swift`);
  const android = lee(`${PAQUETE}/BarrasDelSistemaPlugin.java`);
  assert.deepEqual(pluginSwift(plugin), {
    nombre: nombreJava(android),
    metodos: metodos(android),
  });
  assert.match(
    plugin,
    /guard let tema = Tema\(call\.getString\("tema"\)\) else \{\s*call\.reject\(/,
  );
  assert.match(lee(`${REGLAS}/Tema.swift`), /case claro\s+case oscuro/);
});

/** The values of a .strings file. */
const textos = (ruta) =>
  Object.fromEntries(
    [...lee(ruta).matchAll(/^"(\w+)" = "([^"]*)";$/gm)].map((m) => [
      m[1],
      m[2],
    ]),
  );

test('iOS: only the permissions the web app uses, explained in English and Spanish', () => {
  const usos = [...plist.matchAll(/<key>(NS\w+UsageDescription)<\/key>/g)]
    .map((m) => m[1])
    .sort();
  // Location while the app is in use (the hole map), and the camera of the photo
  // picker (the profile picture). No background location, no microphone
  assert.deepEqual(usos, [
    'NSCameraUsageDescription',
    'NSLocationWhenInUseUsageDescription',
  ]);
  // The development region is English: the Info.plist holds the English texts, and
  // each language its own InfoPlist.strings, so a phone in Spanish shows Spanish
  assert.equal(dePlist('CFBundleDevelopmentRegion'), 'en');
  const ingles = textos(`${IOS}/en.lproj/InfoPlist.strings`);
  const espanol = textos(`${IOS}/es.lproj/InfoPlist.strings`);
  for (const clave of usos) {
    assert.equal(ingles[clave], dePlist(clave), clave);
    assert.match(ingles[clave], /^Comeback Golf uses /, clave);
    assert.match(espanol[clave], /^Comeback Golf usa /, clave);
    assert.match(espanol[clave], /[áéíóúñ]/, `${clave}: in Spanish`);
  }
  assert.match(espanol.NSLocationWhenInUseUsageDescription, /mapa del hoyo/);
  assert.match(espanol.NSCameraUsageDescription, /foto para tu perfil/);
  assert.match(ingles.NSLocationWhenInUseUsageDescription, /hole map/);
  // Both files reach the app, and Spanish is a language of the project
  assert.match(proyecto, /InfoPlist\.strings in Resources/);
  assert.match(proyecto, /path = en\.lproj\/InfoPlist\.strings;/);
  assert.match(proyecto, /path = es\.lproj\/InfoPlist\.strings;/);
  assert.match(proyecto, /knownRegions = \([^)]*\bes,/);
});

test('iOS: no backup of the app data', () => {
  const copia = lee(`${IOS}/SinCopiaDeSeguridad.swift`);
  assert.match(copia, /isExcludedFromBackup = true/);
  assert.match(copia, /\.documentDirectory/);
  assert.match(copia, /\.libraryDirectory/);
  // At launch, and when the app leaves the foreground (the WebView folders exist by then)
  assert.match(
    lee(`${IOS}/AppDelegate.swift`),
    /didFinishLaunchingWithOptions[\s\S]*?SinCopiaDeSeguridad\.marca\(\)[\s\S]*?return true/,
  );
  assert.match(
    lee(`${IOS}/SceneDelegate.swift`),
    /func sceneDidEnterBackground[\s\S]*?SinCopiaDeSeguridad\.marca\(\)/,
  );
  // The WebView folders are created and marked before the WebView writes to them,
  // and marked again once a page has loaded
  assert.match(
    copia,
    /CarpetasSinCopia\.aMarcar\(biblioteca: biblioteca, documentos: documentos, dentro: dentro\)/,
  );
  assert.match(
    copia,
    /createDirectory\(at: carpeta, withIntermediateDirectories: true\)/,
  );
  assert.match(
    lee(`${REGLAS}/CarpetasSinCopia.swift`),
    /static let delWebView = \["WebKit", "Cookies"\]/,
  );
  assert.match(
    lee(`${IOS}/MainViewController.swift`),
    /observe\(\\\.isLoading[\s\S]*?SinCopiaDeSeguridad\.marca\(\)/,
  );
});

test('iOS: the cookie prompts of Capacitor never reach its cookie manager', () => {
  // Capacitor answers some `window.prompt` calls itself, outside the bridge and its
  // checks: `CapacitorCookies.set` writes any cookie (HttpOnly included) for any
  // domain, and crashes the app on a malformed one. While that path exists, our
  // proxy must stand in front of Capacitor's UI delegate
  const capacitor = lee(`${CORE_IOS}/WebViewDelegationHandler.swift`);
  if (
    /runJavaScriptTextInputPanelWithPrompt[\s\S]*?CapacitorCookieManager/.test(
      capacitor,
    )
  ) {
    const vista = lee(`${IOS}/MainViewController.swift`);
    assert.match(
      vista,
      /private var sinPreguntasDeCapacitor: SinPreguntasDeCapacitor\?/,
    );
    assert.match(
      vista,
      /SinPreguntasDeCapacitor\(destino: manejador\)[\s\S]*?SinVentanasDeApple\(destino: sinPreguntas\)[\s\S]*?webView\?\.uiDelegate = sinVentanas/,
    );
    const proxy = lee(`${IOS}/SinPreguntasDeCapacitor.swift`);
    // Capacitor's own prompts are answered with nothing; the rest goes to Capacitor
    assert.match(
      proxy,
      /if PreguntaDeCapacitor\.esSuya\(prompt\) \{\s*completionHandler\(nil\)\s*return\s*\}/,
    );
    assert.doesNotMatch(proxy, /CapacitorCookieManager/);
    // In the Sources build phase, not only declared
    assert.match(
      proyecto,
      /\/\* SinPreguntasDeCapacitor\.swift in Sources \*\/,/,
    );
    // Installed before the first page loads
    const alCargar = vista.slice(
      vista.indexOf('override open func capacitorDidLoad()'),
    );
    assert.match(
      alCargar.slice(0, alCargar.indexOf('\n    }\n')),
      /cierraLasPreguntasDeCapacitor\(bridge\)/,
    );
    assert.match(proxy, /override func forwardingTarget\(for/);
    assert.match(proxy, /override func responds\(to/);
  }
  // The payloads the rule recognises are the ones Capacitor's bridge script sends
  const guion = lee(`${CORE_IOS}/assets/native-bridge.js`);
  for (const tipo of [...guion.matchAll(/type: '(Capacitor\w*\.\w+)'/g)].map(
    (m) => m[1],
  )) {
    assert.ok(tipo.startsWith('Capacitor'), tipo);
  }
  assert.match(
    lee(`${REGLAS}/PreguntaDeCapacitor.swift`),
    /tipo\.hasPrefix\("Capacitor"\)/,
  );
});

test('iOS: no bridge, no app: the hardening fails closed', () => {
  const vista = lee(`${IOS}/MainViewController.swift`);
  assert.match(
    vista,
    /override open func capacitorDidLoad\(\) \{(?:\s*\/\/[^\n]*\n)*\s*guard let bridge else \{\s*fatalError\(/,
  );
});

test('iOS: the app icon has no transparency', () => {
  const carpeta = `${IOS}/Assets.xcassets/AppIcon.appiconset`;
  const { images } = JSON.parse(lee(`${carpeta}/Contents.json`));
  assert.ok(images.length > 0);
  for (const { filename, size } of images) {
    assert.equal(size, '1024x1024');
    const png = readFileSync(`${raiz}${carpeta}/${filename}`);
    // PNG header: width and height at 16 and 20, the colour type at 25
    assert.equal(png.readUInt32BE(16), 1024, filename);
    assert.equal(png.readUInt32BE(20), 1024, filename);
    // 2 is RGB; 4 and 6 carry alpha, and the App Store refuses them
    assert.equal(png[25], 2, `${filename}: colour type`);
    assert.equal(png.includes(Buffer.from('tRNS')), false, `${filename}: tRNS`);
  }
});

test('iOS: the launch screen has a light and a dark version', () => {
  const { images } = JSON.parse(
    lee(`${IOS}/Assets.xcassets/Splash.imageset/Contents.json`),
  );
  const oscuras = images.filter((i) =>
    i.appearances?.some(
      (a) => a.appearance === 'luminosity' && a.value === 'dark',
    ),
  );
  assert.ok(oscuras.length > 0);
  assert.ok(images.length > oscuras.length);
  for (const { filename } of images) {
    assert.ok(
      existsSync(`${raiz}${IOS}/Assets.xcassets/Splash.imageset/${filename}`),
      filename,
    );
  }
});

test('iOS: the Swift rules and their tests are built into the app', () => {
  assert.match(proyecto, /relativePath = ReglasNativas;/);
  assert.match(proyecto, /productName = ReglasNativas;/);
  assert.ok(
    existsSync(
      `${raiz}ios/App/ReglasNativas/Tests/ReglasNativasTests/ReglasNativasTests.swift`,
    ),
  );
});
