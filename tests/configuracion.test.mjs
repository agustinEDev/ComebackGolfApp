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

test('only the expected permissions, foreground location and notifications included', () => {
  const permisos = [
    ...manifiesto.matchAll(/<uses-permission android:name="([^"]+)"/g),
  ].map((m) => m[1]);
  assert.deepEqual(permisos.sort(), [
    'android.permission.ACCESS_COARSE_LOCATION',
    'android.permission.ACCESS_FINE_LOCATION',
    'android.permission.INTERNET',
    'android.permission.POST_NOTIFICATIONS',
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
  // The camera of the WebView's file picker writes to getExternalFilesDir(Pictures);
  // the image of a share goes to a folder of the cache, named for its address
  // (CompartirDelMovil)
  assert.deepEqual(elementos, [
    'cache-path .',
    'cache-path compartir/',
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

test('the build tooling keeps its fixed versions and Gradle 8.14.8', () => {
  // Every project resolves the tooling through this rule (Dependabot advisories)
  assert.match(
    lee('android/settings.gradle'),
    /^apply from: 'versiones-corregidas\.gradle'$/m,
  );
  const regla = lee('android/versiones-corregidas.gradle');
  assert.match(regla, /gradle\.beforeProject/);
  assert.match(regla, /buildscript\.configurations\.configureEach/);
  const wrapper = lee('android/gradle/wrapper/gradle-wrapper.properties');
  assert.match(wrapper, /gradle-8\.14\.8-all\.zip/);
  // The official checksum of gradle-8.14.8-all.zip (services.gradle.org)
  assert.match(
    wrapper,
    /^distributionSha256Sum=34b008b7b744e4d12468e97ba03c572d0cd786fd0334e61e0171ea3d1a566b73$/m,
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
  assert.match(
    textos,
    /<string name="title_activity_main" translatable="false">Comeback<\/string>/,
  );
  assert.match(
    textos,
    /<string name="app_name" translatable="false">Comeback Golf<\/string>/,
  );
  // The same in every language: no other folder renames the app
  assert.doesNotMatch(
    lee('android/app/src/main/res/values-en/strings.xml'),
    /app_name|title_activity_main/,
  );
});

// The return from Google's sign-in (web ADR-014)

/** Every <intent-filter> of the manifest, with its attributes and its body. */
const filtros = [
  ...manifiesto.matchAll(/<intent-filter([^>]*)>([\s\S]*?)<\/intent-filter>/g),
].map((m) => ({ atributos: m[1], cuerpo: m[2] }));

/** The <data> elements of a filter, as attribute maps. */
const datosDe = (filtro) =>
  [...filtro.cuerpo.matchAll(/<data\b([^>]*)\/>/g)].map((m) =>
    Object.fromEntries(
      [...m[1].matchAll(/android:(\w+)="([^"]*)"/g)].map((a) => [a[1], a[2]]),
    ),
  );

test('the app claims the returns from Google and Apple, shares and invite links, verified, and nothing else of the site', () => {
  const deVer = filtros.filter((f) =>
    f.cuerpo.includes('android.intent.action.VIEW'),
  );
  // One App Link per provider, and one for the shares and invite links (app 1.3, web
  // ADR-021): every other address of the site stays in the browser
  assert.equal(deVer.length, 3);
  for (const filtro of deVer) {
    assert.match(filtro.atributos, /android:autoVerify="true"/);
    for (const categoria of ['DEFAULT', 'BROWSABLE']) {
      assert.match(
        filtro.cuerpo,
        new RegExp(`android.intent.category.${categoria}"`),
      );
    }
  }
  // Each filter found by what it claims, not by its place in the manifest
  const deEnlaces = deVer.filter((f) => /android:pathPrefix=/.test(f.cuerpo));
  const deVueltas = deVer.filter((f) => !deEnlaces.includes(f));
  const rutas = [];
  for (const vuelta of deVueltas) {
    const datos = datosDe(vuelta);
    // An exact path: `pathPrefix` or `pathPattern` would claim more than the return
    assert.equal(datos.length, 1);
    assert.deepEqual(Object.keys(datos[0]).sort(), ['host', 'path', 'scheme']);
    assert.equal(datos[0].scheme, 'https');
    assert.equal(datos[0].host, new URL(config.server.url).host);
    rutas.push(datos[0].path);
  }
  assert.deepEqual(rutas.sort(), [
    '/auth/apple/app-callback',
    '/auth/google/app-callback',
  ]);
  // Shares (/c/) and invite links (/i/) of www only: app.comebackgolf.com is for the
  // iPhone. Claiming a host with no assetlinks.json would, on Android 11 and older,
  // leave every App Link of the app unverified, the sign-in returns included
  assert.equal(deEnlaces.length, 1);
  assert.deepEqual(datosDe(deEnlaces[0]), [
    { scheme: 'https' },
    { host: new URL(config.server.url).host },
    { pathPrefix: '/c/' },
    { pathPrefix: '/i/' },
  ]);
  assert.doesNotMatch(manifiesto, /android:host="app\.comebackgolf\.com"/);
});

test('the app does not claim the return address of the web', () => {
  // Android hands a claimed address to the app for everyone: also for whoever signs
  // in from the browser on a phone with the app, whose state the app does not have
  assert.doesNotMatch(manifiesto, /"\/auth\/google\/callback"/);
  assert.doesNotMatch(manifiesto, /"\/auth\/apple\/callback"/);
  assert.doesNotMatch(
    manifiesto,
    /android:(pathPattern|pathAdvancedPattern|pathSuffix)=/,
  );
  // Prefixes only for the shares and invite links, whose every address is a page the
  // app opens
  assert.deepEqual(
    [...manifiesto.matchAll(/android:pathPrefix="([^"]*)"/g)].map((m) => m[1]),
    ['/c/', '/i/'],
  );
});

test('a link of a share or an invite link goes to the web app as a tapped route', () => {
  const actividad = lee(`${PAQUETE}/MainActivity.java`);
  const enlace = lee(`${PAQUETE}/EnlaceDeLaWeb.java`);
  // The site's own check, shared with the sign-in returns, and the web's token shapes;
  // the route rebuilt from what was checked
  assert.match(enlace, /VueltaAlSitio\.hostSolo\(servidor\)/);
  assert.ok(enlace.includes('FORMA_DEL_COMPARTIDO = "[A-Za-z0-9_-]{32}";'));
  assert.ok(
    enlace.includes(
      'FORMA_DE_LA_INVITACION = "[A-Za-z0-9_-]{22}\\\\.[A-Za-z0-9_-]{22}";',
    ),
  );
  assert.doesNotMatch(enlace, /comebackgolf\.com/);
  assert.match(
    actividad,
    /EnlaceDeLaWeb\.de\(intent, bridge\.getServerUrl\(\)\)/,
  );
  // After a tapped notification and before the sign-in returns; never a page load
  const orden = [
    'AvisoTocado.de(intent)',
    'EnlaceDeLaWeb.de(intent',
    'VueltaDeGoogle.de(intent',
  ].map((t) => actividad.indexOf(t));
  assert.ok(orden.every((i) => i > -1));
  assert.deepEqual(
    [...orden].sort((a, b) => a - b),
    orden,
  );
  // A link is never a tap: its `route` extra is not even read
  assert.match(
    lee(`${PAQUETE}/AvisoTocado.java`),
    /if \(Intent\.ACTION_VIEW\.equals\(intent\.getAction\(\)\) && intent\.getData\(\) != null\) \{\s*return null;/,
  );
  // Not again when the activity is recreated: its Intent is the link already followed
  assert.match(
    actividad,
    /if \(!\(creando && recreada\)\) \{\s*avisaDelToque\(enlace\);/,
  );
});

// The web's token shapes, when the web repository sits next to this one (locally; the
// CI has only this repository). The same shapes are asserted above and in Swift
const WEB = `${raiz}../ComebackGolfWeb/src/domain/value_objects`;
test(
  'the token shapes are the web ones',
  { skip: !existsSync(WEB) && 'the web repository is not next to this one' },
  () => {
    const forma = (fichero, nombre) =>
      readFileSync(`${WEB}/${fichero}`, 'utf8').match(
        new RegExp(`export const ${nombre} = /\\^(.+)\\$/;`),
      )[1];
    const java = lee(`${PAQUETE}/EnlaceDeLaWeb.java`);
    const swift = lee(`${REGLAS}/EnlaceDeLaWeb.swift`);
    const delCompartido = forma(
      'CompartidoToken.js',
      'FORMA_DEL_TOKEN_DE_COMPARTIDO',
    );
    const deLaInvitacion = forma('InviteLinkToken.js', 'FORMA_DEL_TOKEN');
    // In Java and Swift sources a backslash is written twice
    const escrita = (f) => f.replaceAll('\\', '\\\\');
    assert.ok(
      java.includes(`FORMA_DEL_COMPARTIDO = "${escrita(delCompartido)}";`),
    );
    assert.ok(
      java.includes(`FORMA_DE_LA_INVITACION = "${escrita(deLaInvitacion)}";`),
    );
    assert.ok(
      swift.includes(`formaDelCompartido = "${escrita(delCompartido)}"`),
    );
    assert.ok(
      swift.includes(`formaDeLaInvitacion = "${escrita(deLaInvitacion)}"`),
    );
  },
);

test('Chrome may tell the web the app is installed (getInstalledRelatedApps)', () => {
  // The web lists the app in its manifest (related_applications); the app names the
  // site back, with the relation the web asks for
  assert.match(
    manifiesto,
    /<meta-data\s+android:name="asset_statements"\s+android:resource="@string\/asset_statements"\s*\/>/,
  );
  const textos = lee('android/app/src/main/res/values/strings.xml');
  const declaracion = textos.match(
    /<string name="asset_statements" translatable="false">([\s\S]*?)<\/string>/,
  );
  assert.ok(declaracion);
  assert.deepEqual(JSON.parse(declaracion[1].replaceAll('\\"', '"')), [
    {
      relation: ['delegate_permission/common.handle_all_urls'],
      target: { namespace: 'web', site: config.server.url },
    },
  ]);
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

test('the system bars, notifications and share plugins are the only ones of ours with methods', () => {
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
  assert.deepEqual(conMetodos, [
    'AvisosDelMovilPlugin.java',
    'BarrasDelSistemaPlugin.java',
    'CompartirDelMovilPlugin.java',
  ]);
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
  // IFS= keeps a password's leading and trailing spaces (9 Dec 2026: plain `read`
  // stripped them and the right password was refused)
  assert.equal((script.match(/IFS= read -r -s/g) ?? []).length, 2);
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
  codigo.match(/@CapacitorPlugin\(\s*name = "([^"]+)"/)?.[1];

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

test('iOS: the app opens the links of www and app.comebackgolf.com, and shares its sign-in credentials', () => {
  // Google's return is handed back by the authentication session, which needs the
  // site as a web credentials domain. `applinks` (app 1.3, web ADR-021): the paths
  // the app opens are in each host's apple-app-site-association (only /c/* and
  // /i/*), so the returns of the web's own sign-in stay in Safari.
  // app.comebackgolf.com is another domain, the one «Abrir en la app» points at
  assert.deepEqual(
    listaDe(
      lee(`${IOS}/App.entitlements`),
      'com.apple.developer.associated-domains',
    ),
    [
      `applinks:${new URL(config.server.url).host}`,
      'applinks:app.comebackgolf.com',
      `webcredentials:${new URL(config.server.url).host}`,
    ],
  );
  // No scheme of its own: any app could open it
  assert.doesNotMatch(plist, /CFBundleURLTypes|CFBundleURLSchemes/);
});

test('iOS: a Universal Link reaches the web app as a tapped route, checked first', () => {
  const avisos = lee(`${IOS}/AvisosDelMovilPlugin.swift`);
  // Capacitor's scene proxy posts each link once per name; the app listens to the
  // scene names only (the Capacitor 8 ones are the same links again). A cold start
  // link is posted once the plugins are loaded
  assert.match(avisos, /name: \.capacitorSceneOpenUniversalLink/);
  assert.match(avisos, /name: \.capacitorSceneOpenURL/);
  assert.doesNotMatch(
    avisos,
    /\.capacitorOpenUniversalLink|\.capacitorOpenURL\b/,
  );
  assert.match(
    avisos,
    /EnlaceDeLaWeb\.ruta\(de: aviso\.userInfo\?\["url"\] as\? URL, sitio: Sitio\(bridge\?\.config\.serverURL\)\)/,
  );
  const reglas = lee(`${REGLAS}/EnlaceDeLaWeb.swift`);
  assert.match(
    reglas,
    /\n {4}static let hostParaAbrir = "app\.comebackgolf\.com"/,
  );
  // The site's own check (https, no user, no port), also for app.comebackgolf.com
  assert.match(reglas, /guard sitio\.esSuya\(partes\) else/);
  // A cold start link: the proxy waits for the first viewDidAppear, so it is told of
  // the scene before the window shows
  const escena = lee(`${IOS}/SceneDelegate.swift`);
  const proxy = escena.indexOf(
    'SceneDelegateProxy.shared.scene(scene, willConnectTo: session, options: connectionOptions)',
  );
  assert.ok(proxy > -1);
  assert.ok(proxy < escena.indexOf('window?.makeKeyAndVisible()'));
});

test('iOS: the app may sign in with Apple and receive push notifications, and nothing else', () => {
  const derechos = lee(`${IOS}/App.entitlements`);
  assert.deepEqual(listaDe(derechos, 'com.apple.developer.applesignin'), [
    'Default',
  ]);
  assert.deepEqual(
    [...derechos.matchAll(/<key>([^<]+)<\/key>/g)].map((m) => m[1]).sort(),
    [
      'aps-environment',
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
  // the Apple sheet's code, token and name with them. Android too since the push token
  // (its bridge logs every call with its data)
  assert.equal(config.ios.loggingBehavior, 'none');
  assert.equal(config.loggingBehavior, undefined);
  assert.equal(config.android.loggingBehavior, 'none');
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
    'AvisosDelMovilPlugin',
    'CompartirDelMovilPlugin',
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
    /static let permitidos: Set<String> = \["AvisosDelMovil", "BarrasDelSistema", "CompartirDelMovil", "Console", "EntrarConApple"\]/,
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

// Push notifications and the icon number (web ADR-018, API ADR-063): the plugin
// `AvisosDelMovil`, with the same names on both platforms

const AVISOS_JAVA = lee(`${PAQUETE}/AvisosDelMovilPlugin.java`);
const AVISOS_SWIFT = lee(`${IOS}/AvisosDelMovilPlugin.swift`);
const REGLAS_AVISOS = lee(`${REGLAS}/Avisos.swift`);
const GRADLE_APP = lee('android/app/build.gradle');
const METODOS_DE_AVISOS = ['abreAjustes', 'estado', 'pide', 'ponNumero'];

test('push: the plugin exposes exactly what the web contract lists, on both platforms', () => {
  assert.equal(nombreJava(AVISOS_JAVA), 'AvisosDelMovil');
  assert.deepEqual(metodos(AVISOS_JAVA), METODOS_DE_AVISOS);
  assert.deepEqual(pluginSwift(AVISOS_SWIFT), {
    nombre: 'AvisosDelMovil',
    metodos: METODOS_DE_AVISOS,
  });
  // The event of a tap, kept until the web app listens
  assert.match(AVISOS_JAVA, /EVENTO = "avisoTocado";/);
  assert.match(AVISOS_JAVA, /notifyListeners\(EVENTO, datos, true\)/);
  assert.match(REGLAS_AVISOS, /static let eventoDelToque = "avisoTocado"/);
  assert.match(
    AVISOS_SWIFT,
    /notifyListeners\(Avisos\.eventoDelToque, data: \["ruta": ruta\], retainUntilConsumed: true\)/,
  );
  // The answers the web app checks (web tokenDeAvisos)
  for (const [permiso, valor] of [
    ['CONCEDIDO', 'concedido'],
    ['DENEGADO', 'denegado'],
    ['SIN_PREGUNTAR', 'sin_preguntar'],
  ]) {
    assert.match(AVISOS_JAVA, new RegExp(`${permiso} = "${valor}";`));
  }
  assert.match(REGLAS_AVISOS, /case sinPreguntar = "sin_preguntar"/);
  assert.match(AVISOS_JAVA, /PLATAFORMA = "ANDROID";/);
  assert.match(REGLAS_AVISOS, /static let plataforma = "IOS"/);
  // `entorno` only on iOS, from the profile the build was signed with
  assert.doesNotMatch(AVISOS_JAVA, /entorno/);
  assert.match(AVISOS_SWIFT, /datos\["entorno"\] = Self\.entorno\.rawValue/);
  assert.match(REGLAS_AVISOS, /case produccion = "production"/);
  assert.match(REGLAS_AVISOS, /case pruebas = "sandbox"/);
  // The icon number of the API: 0 to 99
  assert.match(AVISOS_JAVA, /MAXIMO_DEL_NUMERO = 99;/);
  assert.match(REGLAS_AVISOS, /static let maximoDelNumero = 99/);
  // iOS reads the raw value, so a Boolean (an NSNumber too) is not taken as 1 or 0
  assert.ok(AVISOS_SWIFT.includes('Avisos.numero(call.options["numero"])'));
  assert.ok(!AVISOS_SWIFT.includes('call.getInt('));
  assert.ok(
    REGLAS_AVISOS.includes('CFGetTypeID(numero) == CFBooleanGetTypeID()'),
  );
  // A tap reaches the page on the plugin thread, after any addListener queued there
  assert.ok(
    AVISOS_JAVA.includes(
      'getBridge().execute(() -> notifyListeners(EVENTO, datos, true));',
    ),
  );
});

test('push: registered before the bridge starts, and reachable through the iOS gate', () => {
  const actividad = lee(`${PAQUETE}/MainActivity.java`);
  const registro = actividad.indexOf(
    'registerPlugin(AvisosDelMovilPlugin.class)',
  );
  assert.ok(registro > -1 && registro < actividad.indexOf('super.onCreate'));
  assert.match(
    lee(`${IOS}/MainViewController.swift`),
    /registerPluginInstance\(AvisosDelMovilPlugin\(\)\)/,
  );
  assert.match(proyecto, /\/\* AvisosDelMovilPlugin\.swift in Sources \*\/,/);
});

test('push: the route of a tap is read before the extras are dropped, and never from a replay', () => {
  const actividad = lee(`${PAQUETE}/MainActivity.java`);
  const lee_ = actividad.indexOf(
    'String tocado = savedInstanceState == null ? AvisoTocado.de(getIntent()) : null;',
  );
  const quita = actividad.indexOf('getIntent().replaceExtras((Bundle) null);');
  assert.ok(lee_ > -1 && lee_ < quita);
  const tocado = lee(`${PAQUETE}/AvisoTocado.java`);
  assert.match(tocado, /RUTA = "route";/);
  assert.match(tocado, /FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY/);
  // One leading slash, no `//` (another host), no backslash, no control characters,
  // at most 512 characters; the same rule on iOS
  assert.match(
    tocado,
    /ruta\.length\(\) > LARGO_MAXIMO \|\| !ruta\.startsWith\("\/"\) \|\| ruta\.startsWith\("\/\/"\)/,
  );
  assert.match(tocado, /letra == '\\\\' \|\| letra < 0x20 \|\| letra == 0x7f/);
  assert.match(tocado, /LARGO_MAXIMO = 512;/);
  assert.match(REGLAS_AVISOS, /largoMaximoDeLaRuta = 512/);
  assert.match(
    REGLAS_AVISOS,
    /ruta\.unicodeScalars\.contains\(where: \{ \$0\.value < 0x20 \|\| \$0\.value == 0x7F \}\)/,
  );
  // An extra of another app that cannot be unparcelled is not a tap, never a crash
  assert.match(
    tocado,
    /try \{\s*ruta = intent\.getStringExtra\(RUTA\);\s*\} catch \(RuntimeException \w+\) \{\s*(?:\/\/[^\n]*\n\s*)*return null;\s*\}/,
  );
  assert.doesNotMatch(tocado, /getExtras\(\)|SuppressWarnings/);
  // The activity hands it over only if the plugin is there
  assert.match(
    actividad,
    /PluginHandle avisos = bridge\.getPlugin\("AvisosDelMovil"\);\s*if \(avisos == null\) \{\s*return;\s*\}/,
  );
  // The same field on iOS: `route` at the root of the payload
  assert.match(
    AVISOS_SWIFT,
    /Avisos\.ruta\(response\.notification\.request\.content\.userInfo\["route"\]\)/,
  );
  assert.match(
    REGLAS_AVISOS,
    /ruta\.hasPrefix\("\/"\), !ruta\.hasPrefix\("\/\/"\), !ruta\.contains\("\\\\"\)/,
  );
});

test('push: Firebase Messaging only, from a pinned BoM, on Android only', () => {
  assert.match(
    lee('android/variables.gradle'),
    /firebaseBomVersion = '\d+\.\d+\.\d+'/,
  );
  const firebase = [
    ...GRADLE_APP.matchAll(/implementation[^\n]*com\.google\.firebase[^\n]*/g),
  ].map((m) => m[0]);
  assert.deepEqual(firebase, [
    'implementation platform("com.google.firebase:firebase-bom:$firebaseBomVersion")',
    'implementation "com.google.firebase:firebase-messaging"',
  ]);
  assert.doesNotMatch(GRADLE_APP, /firebase-analytics|crashlytics/);
  // No token until the web app asks for one
  assert.match(
    manifiesto,
    /android:name="firebase_messaging_auto_init_enabled"\s*android:value="false"/,
  );
  // No Google or Firebase SDK on iOS: APNs directly
  for (const texto of [
    proyecto,
    lee('ios/App/CapApp-SPM/Package.swift'),
    lee(
      'ios/App/App.xcodeproj/project.xcworkspace/xcshareddata/swiftpm/Package.resolved',
    ),
    AVISOS_SWIFT,
    lee(`${IOS}/AppDelegate.swift`),
  ]) {
    assert.doesNotMatch(
      texto,
      /import Firebase|firebase-ios-sdk|GoogleService-Info|GoogleUtilities|FirebaseMessaging/i,
    );
  }
  assert.ok(!existsSync(`${raiz}${IOS}/GoogleService-Info.plist`));
});

test('push: a release for the stores never builds without Firebase, unless the CI says so', () => {
  // Only the exact value `true` opts out: -PsinFirebase=false, or a bare
  // -PsinFirebase, still stops the release
  assert.doesNotMatch(GRADLE_APP, /hasProperty\('sinFirebase'\)/);
  // The bundle and the release APK stop without google-services.json: a release with no
  // push would reach the store silently. Only the CI, which never has the file, builds
  // its unsigned release with -PsinFirebase=true
  assert.match(
    GRADLE_APP,
    /gradle\.taskGraph\.whenReady \{ grafo ->\s*def deLaTienda = grafo\.allTasks\.any \{ it\.name ==~ \/\(assemble\|bundle\|package\)Release\(Bundle\)\?\/ \}\s*if \(deLaTienda && !file\('google-services\.json'\)\.exists\(\) && project\.findProperty\('sinFirebase'\) != 'true'\) \{\s*throw new GradleException\(/,
  );
  const ci = lee('.github/workflows/ci.yml');
  assert.equal((ci.match(/-PsinFirebase=true/g) ?? []).length, 1);
  assert.match(
    ci,
    /\.\/gradlew assembleDebug assembleRelease -PsinFirebase=true --no-daemon/,
  );
  // The script that signs the bundle for Play never skips it
  assert.doesNotMatch(lee('scripts/firmar-aab.sh'), /sinFirebase/);
  assert.match(lee('scripts/firmar-aab.sh'), /bundleRelease/);
});

test("push: the build works without Firebase's configuration, which is never committed", () => {
  // Its plugin only with the file: the CI has none and must still build
  assert.match(
    GRADLE_APP,
    /if \(file\('google-services\.json'\)\.exists\(\)\) \{\s*apply plugin: 'com\.google\.gms\.google-services'\s*\}/,
  );
  assert.equal(
    (
      GRADLE_APP.match(/apply plugin: 'com\.google\.gms\.google-services'/g) ??
      []
    ).length,
    1,
  );
  const ignorados = lee('.gitignore').split('\n');
  assert.ok(ignorados.includes('google-services.json'));
  assert.ok(ignorados.includes('GoogleService-Info.plist'));
  // Without it there is no FirebaseApp: the plugin answers «denegado», no token
  assert.match(
    lee(`${PAQUETE}/TokenDeFirebase.java`),
    /return !FirebaseApp\.getApps\(contexto\)\.isEmpty\(\);/,
  );
  assert.match(
    AVISOS_JAVA,
    /if \(!fuente\.configurada\(contexto\)\) \{\s*return DENEGADO;\s*\}/,
  );
});

test('push: the Firebase service is not exported and only takes messaging events', () => {
  const servicios = [
    ...manifiesto.matchAll(/<service\b([^>]*)>([\s\S]*?)<\/service>/g),
  ];
  assert.equal(servicios.length, 1);
  const [, atributos, cuerpo] = servicios[0];
  assert.match(atributos, /android:name="\.ServicioDeAvisos"/);
  assert.match(atributos, /android:exported="false"/);
  assert.deepEqual(
    [...cuerpo.matchAll(/<action android:name="([^"]+)"/g)].map((m) => m[1]),
    ['com.google.firebase.MESSAGING_EVENT'],
  );
  assert.doesNotMatch(cuerpo, /<data|<category/);
  assert.match(
    lee(`${PAQUETE}/ServicioDeAvisos.java`),
    /class ServicioDeAvisos extends FirebaseMessagingService/,
  );
});

test("push: Firebase's notifications use the app's channel, monogram and colour", () => {
  const meta = Object.fromEntries(
    [
      ...manifiesto.matchAll(
        /<meta-data\s+android:name="(com\.google\.firebase\.messaging\.[^"]+)"\s+android:(?:value|resource)="([^"]+)"/g,
      ),
    ].map((m) => [m[1].split('.').pop(), m[2]]),
  );
  assert.deepEqual(meta, {
    default_notification_channel_id: '@string/id_del_canal_de_avisos',
    default_notification_icon: '@drawable/ic_aviso',
    default_notification_color: '@color/color_de_los_avisos',
  });
  const textos = lee('android/app/src/main/res/values/strings.xml');
  const id = textos.match(/name="id_del_canal_de_avisos"[^>]*>([^<]+)</)[1];
  // The id the channel is created with, which never changes
  assert.equal(id, 'avisos');
  assert.match(
    lee(`${PAQUETE}/CanalDeAvisos.java`),
    new RegExp(`ID = "${id}";`),
  );
  // In the language of the phone. Spain first: Spanish by default (Catalan, Galician
  // or Basque fall back to it), English in values-en, and no other folder of names
  assert.match(textos, /name="canal_de_avisos">Avisos de Comeback Golf</);
  assert.match(
    textos,
    /name="canal_de_avisos_con_la_app_abierta">Avisos con la app abierta</,
  );
  const ingles = lee('android/app/src/main/res/values-en/strings.xml');
  assert.match(ingles, /name="canal_de_avisos">Comeback Golf notifications</);
  assert.match(
    ingles,
    /name="canal_de_avisos_con_la_app_abierta">Comeback Golf notifications with the app open</,
  );
  assert.ok(!existsSync(`${raiz}android/app/src/main/res/values-es`));
  // A monochrome vector: one colour, as Android requires of a small icon
  const icono = lee('android/app/src/main/res/drawable/ic_aviso.xml');
  assert.match(icono, /<vector /);
  const colores = new Set(
    [...icono.matchAll(/android:fillColor="([^"]+)"/g)].map((m) => m[1]),
  );
  assert.deepEqual([...colores], ['#FFFFFFFF']);
  assert.match(
    lee('android/app/src/main/res/values/colores_de_los_avisos.xml'),
    /name="color_de_los_avisos">#222D24</,
  );
});

test('push: a high importance channel, and the silent zero badge clears the tray', () => {
  // A heads-up banner with sound, as on iOS. Android keeps the importance a channel
  // was created with: changing it after a release needs a new id
  const canal = lee(`${PAQUETE}/CanalDeAvisos.java`);
  assert.match(
    canal,
    /new NotificationChannelCompat\.Builder\(ID, NotificationManagerCompat\.IMPORTANCE_HIGH\)\s*\.setName\(contexto\.getString\(R\.string\.canal_de_avisos\)\)\s*\.build\(\)/,
  );
  // Both channels are created high
  assert.doesNotMatch(
    canal,
    /Builder\(ID\w*, NotificationManagerCompat\.IMPORTANCE_(?!HIGH)/,
  );
  // Android has no icon number but the notifications waiting: "0" (a string in the
  // API's data) removes them, only for the silent message
  const servicio = lee(`${PAQUETE}/ServicioDeAvisos.java`);
  assert.match(servicio, /NUMERO = "badge";/);
  assert.match(servicio, /NUMERO_CERO = "0";/);
  assert.match(
    servicio,
    /if \(aviso == null\) \{\s*if \(NUMERO_CERO\.equals\(mensaje\.getData\(\)\.get\(NUMERO\)\)\) \{\s*CanalDeAvisos\.vacia\(this\);\s*\}\s*return;\s*\}/,
  );
  // One way to clear the tray, for the service and for ponNumero(0)
  assert.match(
    canal,
    /static void vacia\(Context contexto\) \{\s*NotificationManagerCompat\.from\(contexto\)\.cancelAll\(\);\s*\}/,
  );
  assert.match(
    AVISOS_JAVA,
    /if \(numero == 0\) \{\s*CanalDeAvisos\.vacia\(getContext\(\)\);/,
  );
  for (const fichero of ['AvisosDelMovilPlugin', 'ServicioDeAvisos']) {
    assert.doesNotMatch(
      lee(`${PAQUETE}/${fichero}.java`),
      /cancelAll|areNotificationsEnabled/,
      fichero,
    );
  }
});

test('push: with the app open, the notification shows without sound', () => {
  // Android: the app shows it itself, as a banner, on a channel with no sound and no
  // vibration. Not setSilent, which drops the banner
  const canal = lee(`${PAQUETE}/CanalDeAvisos.java`);
  assert.match(canal, /ID_APP_ABIERTA = "avisos_app_abierta";/);
  assert.match(
    canal,
    /new NotificationChannelCompat\.Builder\(ID_APP_ABIERTA, NotificationManagerCompat\.IMPORTANCE_HIGH\)\s*\.setName\([^)]*\)\)\s*\.setSound\(null, null\)\s*\.setVibrationEnabled\(false\)/,
  );
  assert.match(
    canal,
    /new NotificationCompat\.Builder\(contexto, ID_APP_ABIERTA\)/,
  );
  assert.doesNotMatch(canal, /setSilent/);
  assert.match(
    lee(`${PAQUETE}/ServicioDeAvisos.java`),
    /CanalDeAvisos\.muestraConLaAppAbierta\(/,
  );
  assert.match(canal, /PendingIntent\.FLAG_IMMUTABLE/);
  // iOS: banner, number and list, never sound
  assert.match(
    REGLAS_AVISOS,
    /static let enPrimerPlano: UNNotificationPresentationOptions = \[\.banner, \.badge, \.list\]/,
  );
  assert.match(AVISOS_SWIFT, /completionHandler\(Avisos\.enPrimerPlano\)/);
  // and no other presentation answered anywhere in the plugin
  assert.equal((AVISOS_SWIFT.match(/completionHandler\(/g) ?? []).length, 2);
  assert.doesNotMatch(AVISOS_SWIFT, /completionHandler\(\[/);
});

test("push: iOS takes the notification center before the launch ends, not Capacitor's router", () => {
  const delegado = lee(`${IOS}/AppDelegate.swift`);
  assert.match(
    delegado,
    /didFinishLaunchingWithOptions[\s\S]*?UNUserNotificationCenter\.current\(\)\.delegate = CentroDeAvisos\.compartido[\s\S]*?return true/,
  );
  assert.equal(config.ios.handleApplicationNotifications, false);
  assert.match(
    lee(`${CORE_IOS}/CAPInstanceDescriptor.swift`),
    /config\[keyPath: "ios\.handleApplicationNotifications"\]/,
  );
  // The token and its failure reach the plugin as Capacitor's plugins expect them
  assert.match(
    delegado,
    /didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data\) \{\s*NotificationCenter\.default\.post\(name: \.capacitorDidRegisterForRemoteNotifications, object: deviceToken\)/,
  );
  assert.match(
    delegado,
    /didFailToRegisterForRemoteNotificationsWithError error: Error\) \{\s*NotificationCenter\.default\.post\(name: \.capacitorDidFailToRegisterForRemoteNotifications, object: error\)/,
  );
  assert.match(
    AVISOS_SWIFT,
    /name: \.capacitorDidRegisterForRemoteNotifications/,
  );
  assert.match(
    AVISOS_SWIFT,
    /name: \.capacitorDidFailToRegisterForRemoteNotifications/,
  );
  // The token as the API stores it, and a wait that ends
  assert.match(AVISOS_SWIFT, /datos\["token"\] = Avisos\.hex\(token\)/);
  assert.match(REGLAS_AVISOS, /String\(format: "%02x", \$0\)/);
  assert.match(REGLAS_AVISOS, /static let esperaDelToken: TimeInterval = 20/);
  assert.match(AVISOS_JAVA, /ESPERA_DEL_TOKEN_MS = 20_000L;/);
});

test('push: the app-open notification is quiet, and the app is allowed per channel', () => {
  const canal = lee(`${PAQUETE}/CanalDeAvisos.java`);
  // A channel switched off by the person (importance none) is not allowed: the plugin
  // answers «denegado» for the main one, and the app-open path checks its own
  assert.match(
    canal,
    /suyo == null \|\| suyo\.getImportance\(\) != NotificationManagerCompat\.IMPORTANCE_NONE/,
  );
  assert.match(canal, /!puedeAvisar\(contexto, ID_APP_ABIERTA\)/);
  assert.match(
    AVISOS_JAVA,
    /CanalDeAvisos\.puedeAvisar\(contexto, CanalDeAvisos\.ID\)/,
  );
  // Android 7 has no channels: no sound and no vibration, so no peek (documented)
  assert.doesNotMatch(canal, /setVibrate\(new|DEFAULT_VIBRATE|DEFAULT_SOUND/);
  assert.match(lee('docs/push-notifications.md'), /Android 7/);
});

test('push: the settings open on the UI thread, and the lock screen hides the body', () => {
  assert.match(
    AVISOS_JAVA,
    /public void abreAjustes\(PluginCall call\) \{[\s\S]*?actividad\.runOnUiThread\(\(\) -> \{\s*try \{\s*actividad\.startActivity\(ajustes\(paquete\)\);/,
  );
  const canal = lee(`${PAQUETE}/CanalDeAvisos.java`);
  assert.match(
    canal,
    /\.setVisibility\(NotificationCompat\.VISIBILITY_PRIVATE\)\s*\.setPublicVersion\(versionPublica\(contexto\)\)/,
  );
  assert.match(
    lee('android/app/src/main/res/values/strings.xml'),
    /name="aviso_en_la_pantalla_bloqueada">Tienes un aviso nuevo</,
  );
  assert.match(
    lee('android/app/src/main/res/values-en/strings.xml'),
    /name="aviso_en_la_pantalla_bloqueada">You have a new notification</,
  );
  // The channels are created when the plugin and the service start, not per notification
  const muestra = canal.slice(
    canal.indexOf('static void muestraConLaAppAbierta'),
  );
  assert.doesNotMatch(muestra, /crea\(contexto\)/);
});

test('push: the exported activity says what it takes, the tapped route included', () => {
  const nota = manifiesto.slice(0, manifiesto.indexOf('<activity'));
  assert.match(nota, /`route` extra of a tapped notification/);
  assert.match(nota, /ADR-018/);
});

test('push: the iOS capability, and the encryption answer for App Store Connect', () => {
  // Xcode signs `development`, and the export for TestFlight and the App Store turns it
  // into `production` (docs/push-notifications.md)
  assert.match(
    lee(`${IOS}/App.entitlements`),
    /<key>aps-environment<\/key>\s*<string>development<\/string>/,
  );
  assert.match(plist, /<key>ITSAppUsesNonExemptEncryption<\/key>\s*<false\/>/);
  // Remote notifications need no background mode: the silent badge is an alert push
  assert.doesNotMatch(plist, /UIBackgroundModes/);
});

test('push: nothing of a token or a notification is logged', () => {
  // Capacitor's own logging is off on both platforms: its bridge logs every call with
  // its data, and the results going to the page (the token among them)
  assert.equal(config.ios.loggingBehavior, 'none');
  assert.equal(config.android.loggingBehavior, 'none');
  const capConfig = lee(
    'node_modules/@capacitor/android/capacitor/src/main/java/com/getcapacitor/CapConfig.java',
  );
  assert.ok(capConfig.includes('"android.loggingBehavior"'));
  assert.ok(capConfig.includes('loggingEnabled = false;'));
  for (const fichero of [
    'AvisosDelMovilPlugin',
    'AvisoTocado',
    'CanalDeAvisos',
    'ServicioDeAvisos',
    'TokenDeFirebase',
    'FuenteDelToken',
  ]) {
    assert.doesNotMatch(
      lee(`${PAQUETE}/${fichero}.java`),
      /\bLog\.|Logger\.|System\.(out|err)|printStackTrace/,
      fichero,
    );
  }
  for (const texto of [
    AVISOS_SWIFT,
    REGLAS_AVISOS,
    lee(`${IOS}/AppDelegate.swift`),
  ]) {
    assert.doesNotMatch(texto, /print\(|NSLog|os_log|Logger\(|CAPLog/);
  }
});

test('the version: iOS 1.3 (4) and Android 1.3 (4), links and the share sheet (push came in 1.2)', () => {
  assert.deepEqual(ajustes('MARKETING_VERSION'), ['1.3', '1.3']);
  assert.deepEqual(ajustes('CURRENT_PROJECT_VERSION'), ['4', '4']);
  assert.match(GRADLE_APP, /versionCode 4\n/);
  assert.match(GRADLE_APP, /versionName "1\.3"\n/);
});

// The native share sheet (app 1.3, web ADR-021): the plugin `CompartirDelMovil`, with the
// web app's contract (web `compartirDelMovil.js`) on both platforms

test('share: the plugin exposes only comparte, on both platforms, registered before the bridge starts', () => {
  const java = lee(`${PAQUETE}/CompartirDelMovilPlugin.java`);
  const swift = lee(`${IOS}/CompartirDelMovilPlugin.swift`);
  assert.equal(nombreJava(java), 'CompartirDelMovil');
  assert.deepEqual(metodos(java), ['comparte']);
  assert.deepEqual(pluginSwift(swift), {
    nombre: 'CompartirDelMovil',
    metodos: ['comparte'],
  });
  const actividad = lee(`${PAQUETE}/MainActivity.java`);
  const registro = actividad.indexOf(
    'registerPlugin(CompartirDelMovilPlugin.class)',
  );
  assert.ok(registro > -1 && registro < actividad.indexOf('super.onCreate'));
  assert.match(
    lee(`${IOS}/MainViewController.swift`),
    /registerPluginInstance\(CompartirDelMovilPlugin\(\)\)/,
  );
  assert.match(
    proyecto,
    /\/\* CompartirDelMovilPlugin\.swift in Sources \*\/,/,
  );
});

test('share: iOS checks the request first, one sheet at a time, anchored on an iPad, the file removed on closing', () => {
  const swift = lee(`${IOS}/CompartirDelMovilPlugin.swift`);
  assert.match(
    swift,
    /Compartir\.peticion\(\s*imagen: call\.options\["imagen"\],\s*mensaje: call\.options\["mensaje"\],\s*url: call\.options\["url"\],\s*sitio: Sitio\(bridge\?\.config\.serverURL\)\s*\)/,
  );
  assert.match(
    swift,
    /UIActivityViewController\(activityItems: elementos, applicationActivities: nil\)/,
  );
  assert.match(
    swift,
    /guard !self\.abierta, vista\.presentedViewController == nil, vista\.viewIfLoaded\?\.window != nil else/,
  );
  // Still open at the limit: closed by the app (also an extension on top), cancelado,
  // once; the limit cancelled when the person closes it first
  assert.match(
    swift,
    /DispatchQueue\.main\.asyncAfter\(deadline: \.now\(\) \+ Compartir\.plazoDeLaHoja, execute: alPlazo\)/,
  );
  assert.match(
    swift,
    /termina\(Compartir\.resultado\(completado: false\)\)\s*hoja\?\.presentingViewController\?\.dismiss\(animated: true\)/,
  );
  assert.match(
    swift,
    /guard unaVez\.primera\(\) else \{\s*return\s*\}\s*plazo\?\.cancel\(\)\s*hoja\?\.completionWithItemsHandler = nil\s*cierra\(\)/,
  );
  // Closed only when the sheet is gone, and answered once
  assert.match(
    swift,
    /guard Compartir\.seCerro\(actividad: actividad\?\.rawValue, completado: completado\) else \{\s*return\s*\}\s*termina\(error == nil \? Compartir\.resultado\(completado: completado\) : nil\)/,
  );
  // Written off the main thread, and what an earlier share left removed at start
  assert.match(swift, /DispatchQueue\.global\(qos: \.userInitiated\)\.async/);
  assert.match(
    swift,
    /override public func load\(\) \{\s*if let raiz = Self\.raiz\(\) \{\s*try\? FileManager\.default\.removeItem\(at: raiz\)/,
  );
  assert.match(swift, /popoverPresentationController/);
  assert.match(swift, /ancla\.sourceView = vista\.view/);
  // The temporary folder, in the caches (never backed up), gone once the sheet closes
  assert.match(swift, /\.cachesDirectory/);
  assert.match(
    swift,
    /let cierra = \{ \[weak self\] in\s*if let carpeta \{\s*try\? FileManager\.default\.removeItem\(at: carpeta\)/,
  );
  // Nothing of what is shared is logged
  assert.doesNotMatch(swift, /\bprint\(|NSLog|os_log|Logger/);
});

test('share: Android sends the image through the FileProvider, readable only by the app chosen', () => {
  const java = lee(`${PAQUETE}/CompartirDelMovilPlugin.java`);
  assert.match(java, /PeticionDeCompartir\.de\(/);
  // The site's host alone, the same check as the links
  for (const clase of ['PeticionDeCompartir', 'EnlaceDeLaWeb']) {
    assert.match(
      lee(`${PAQUETE}/${clase}.java`),
      /VueltaAlSitio\.hostSolo\(servidor\)/,
      clase,
    );
  }
  // Each share its own file; written on the plugin's thread, the chooser on the main one
  assert.match(java, /"comebackgolf-" \+ UUID\.randomUUID\(\) \+ "\.png"/);
  assert.match(
    java,
    /getActivity\(\)\.runOnUiThread\(\(\) -> abre\(call, peticion, laImagen\)\)/,
  );
  assert.match(java, /catch \(RuntimeException sinSelector\)/);
  assert.match(java, /Intent\.ACTION_SEND/);
  assert.match(java, /FileProvider\.getUriForFile\(/);
  assert.match(java, /Intent\.FLAG_GRANT_READ_URI_PERMISSION/);
  assert.match(java, /Intent\.createChooser\(/);
  assert.doesNotMatch(java, /Log\.|System\.out/);
  // The provider is not exported and only grants what is shared
  assert.match(
    manifiesto,
    /android:name="androidx\.core\.content\.FileProvider"[\s\S]*?android:exported="false"[\s\S]*?android:grantUriPermissions="true"/,
  );
  assert.match(
    lee('android/app/src/main/res/xml/file_paths.xml'),
    /<cache-path name="compartir" path="compartir\/" \/>/,
  );
});

// The app's own limits, the same on both platforms (the web no longer sends the image:
// web ADR-021; the plugin still takes it as optional)
test('share: the same limits on both platforms', () => {
  for (const [ruta, tope, mensaje] of [
    [
      `${PAQUETE}/PeticionDeCompartir.java`,
      /TOPE_DE_LA_IMAGEN = 3 \* 1024 \* 1024;/,
      /LARGO_MAXIMO_DEL_MENSAJE = 1000;/,
    ],
    [
      `${REGLAS}/Compartir.swift`,
      /topeDeLaImagen = 3 \* 1024 \* 1024/,
      /largoMaximoDelMensaje = 1000/,
    ],
  ]) {
    const codigo = lee(ruta);
    assert.match(codigo, tope, ruta);
    assert.match(codigo, mensaje, ruta);
  }
});

const WEB_COMPARTIR = `${raiz}../ComebackGolfWeb/src/utils/compartirDelMovil.js`;
test(
  'share: the iOS sheet closes itself before the web gives up',
  {
    skip:
      !existsSync(WEB_COMPARTIR) &&
      'the web repository is not next to this one',
  },
  () => {
    // The web waits ESPERA_MAXIMA_MS (60 s) for the plugin; the iPhone closes its sheet
    // at Compartir.plazoDeLaHoja (55 s), answering «cancelado» before the web says
    // «fallo» (the owner's decision, 17 Dec 2026)
    const espera = Number(
      readFileSync(WEB_COMPARTIR, 'utf8')
        .match(/export const ESPERA_MAXIMA_MS = ([\d_]+);/)[1]
        .replaceAll('_', ''),
    );
    const plazo = Number(
      lee(`${REGLAS}/Compartir.swift`).match(
        /plazoDeLaHoja: TimeInterval = (\d+)/,
      )[1],
    );
    assert.equal(espera, 60_000);
    assert.equal(plazo, 55);
    assert.ok(plazo * 1000 < espera);
  },
);

// R8 in the release build (app 1.3): the release DEX was 10.1 MB

test('release: R8 shrinks the code and the resources, with the optimizing defaults', () => {
  // The build types, not the signing configs (which also have a `release`)
  const tipos = lee('android/app/build.gradle').split('buildTypes {')[1];
  assert.ok(tipos, 'build.gradle has no buildTypes');
  const release = tipos.match(/\n {8}release \{([\s\S]*?)\n {8}\}/);
  assert.ok(release, 'no release build type');
  assert.match(release[1], /\n\s*minifyEnabled true\n/);
  assert.match(release[1], /\n\s*shrinkResources true\n/);
  assert.match(
    release[1],
    /proguardFiles getDefaultProguardFile\('proguard-android-optimize\.txt'\), 'proguard-rules\.pro'/,
  );
  // Debug stays as it is: the tests and the debugger see the real names
  const debug = tipos.match(/\n {8}debug \{([\s\S]*?)\n {8}\}/);
  assert.ok(debug, 'no debug build type');
  assert.doesNotMatch(debug[1], /minifyEnabled true|shrinkResources true/);
});

test('release: the keep rules for what is reached by reflection or from JavaScript', () => {
  const reglas = lee('android/app/proguard-rules.pro')
    .split('\n')
    .filter((l) => !l.trim().startsWith('#'))
    .join('\n');
  // Readable crash reports in Play Console
  assert.match(reglas, /-keepattributes SourceFile,LineNumberTable/);
  assert.match(reglas, /-renamesourcefileattribute SourceFile/);
  // Capacitor reads @CapacitorPlugin and @PluginMethod at run time
  assert.match(
    reglas,
    /-keepattributes \*Annotation\*,Signature,InnerClasses,EnclosingMethod/,
  );
  // Our plugins, by package: their names and every method the bridge may call
  assert.match(
    reglas,
    /-keep @com\.getcapacitor\.annotation\.CapacitorPlugin class com\.comebackgolf\.app\.\*\* \{ \*; \}/,
  );
  // The bridge's JavaScript interface
  assert.match(
    reglas,
    /-keepclassmembers class \* \{\s*@android\.webkit\.JavascriptInterface <methods>;\s*\}/,
  );
  // No mapping file ever in the repository, whatever its name
  assert.match(lee('.gitignore'), /^\*mapping\*\.txt$/m);
});

test('release: the CI checks what R8 kept, after building it', () => {
  const ci = lee('.github/workflows/ci.yml');
  const compila = ci.indexOf('assembleRelease -PsinFirebase=true');
  const comprueba = ci.indexOf(
    'python3 .github/scripts/comprobar_r8.py android/app/build/outputs/mapping/release android/app/src/main/java/com/comebackgolf/app',
  );
  assert.ok(compila > -1, 'the CI does not build the release');
  assert.ok(
    comprueba > compila,
    'the CI does not check R8 after the release build',
  );
});

test('release: the signing script keeps the mapping next to the bundle, or stops', () => {
  const script = lee('scripts/firmar-aab.sh');
  assert.match(
    script,
    /mapping="\$raiz\/android\/app\/build\/outputs\/mapping\/release\/mapping\.txt"/,
  );
  assert.match(
    script,
    /if \[\[ ! -f "\$mapping" \]\]; then\s*echo "No R8 mapping at \$mapping" >&2\s*exit 1/,
  );
  assert.match(
    script,
    /copia_del_mapping="\$\(dirname "\$aab"\)\/ComebackGolf-android-\$\{version_name\}-\$\{version_code\}-mapping\.txt"/,
  );
  assert.match(script, /cp "\$mapping" "\$copia_del_mapping"/);
  // After the bundle is checked against the upload key
  assert.ok(
    script.indexOf('cp "$mapping"') >
      script.indexOf('if [[ "$huella_del_aab" != "$huella_de_la_clave" ]]'),
  );
});

test('no dead strings: nothing reads custom_url_scheme', () => {
  assert.doesNotMatch(
    lee('android/app/src/main/res/values/strings.xml'),
    /custom_url_scheme/,
  );
});
