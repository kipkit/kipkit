import type { Content } from '../content.ts';

export const es: Content = {
  code: 'es',
  locale: 'es_ES',
  name: 'Español',
  home: {
    path: '/es/',
    title: 'Kipkit: crea apps sencillas con IA y compártelas con un código',
    description:
      'Describe a tu IA la app que necesitas, publícala con un comando y ábrela con un código de seis caracteres. Las apps de Kipkit funcionan sin conexión, te pueden recordar cosas y no necesitan tienda de apps ni servidor.',
  },
  privacy: {
    path: '/es/privacidad/',
    title: 'Política de privacidad | Kipkit',
    description:
      'Qué hacen con tus datos la web de Kipkit y la app de Kipkit para Android: sin cuentas, sin rastreo y sin enviar nada a nuestros servidores.',
  },
  notFound: {
    title: 'Página no encontrada | Kipkit',
    text: 'Esta página no existe. Puede que la dirección esté mal escrita o que la página se haya movido.',
    back: 'Ir a la portada',
  },
  skip: 'Saltar al contenido',
  nav: {
    label: 'Principal',
    download: 'Descargar',
    build: 'Para desarrolladores',
    language: 'Idioma',
  },
  hero: {
    title: 'Describe una app a tu IA. Úsala en minutos.',
    lead: 'Kipkit es la nueva forma de hacer apps sencillas: tu IA crea la app, un comando la publica y cualquiera la abre con un código, un enlace o un QR. Sin tienda de apps, sin esperar revisiones y sin servidor que mantener. Las apps funcionan sin conexión y te pueden recordar cosas.',
    download: 'Consigue Kipkit',
    build: 'Crear una app',
    codeLabel: 'Código de instalación',
    exampleNote: 'Código de ejemplo',
    gridLabel: 'Apps instaladas en Kipkit',
    apps: ['Notas', 'Tiempo', 'Avisos'],
    newApp: 'Gastos',
    platforms: 'Kipkit funciona hoy en Android. Después llegará Windows.',
  },
  steps: {
    title: 'De la idea a la app',
    items: [
      {
        title: 'Pide la app a tu IA',
        text: 'Claude, ChatGPT o cualquier asistente la crea con la skill o el servidor MCP de Kipkit. HTML, CSS y JavaScript a pelo, o React, Vue, Svelte: cualquier cosa que genere archivos estáticos.',
      },
      {
        title: 'Publícala',
        text: 'Un comando firma el paquete con tu clave y lo deja en un registry: una carpeta en tu PC o cualquier hosting estático. Recibes un código de seis caracteres.',
        code: 'kipkit publish',
      },
      {
        title: 'Ábrela con el código',
        text: 'Escribe el código en Kipkit o mándaselo a quien quieras que tenga la app. Kipkit enseña qué puede hacer la app antes de instalarla, y las actualizaciones llegan solas, solo del mismo autor.',
      },
    ],
  },
  comparison: {
    title: 'Lo que una web no puede hacer',
    lead: 'Una app de Kipkit es una app web normal. Kipkit le añade lo que el navegador no le deja hacer.',
    caption: 'Una app web en el navegador comparada con la misma app en Kipkit',
    web: 'App web en el navegador',
    kipkit: 'La misma app en Kipkit',
    rows: [
      {
        topic: 'Instalar',
        web: 'Desde una web alojada, con el menú del navegador',
        kipkit: 'Un código, enlace o QR desde cualquier hosting estático, incluso tu PC',
      },
      {
        topic: 'Sin conexión',
        web: 'Solo lo que guardó el service worker, y el navegador puede borrarlo',
        kipkit: 'El paquete firmado entero está en el móvil y nunca se borra solo',
      },
      {
        topic: 'Recordatorios programados',
        web: 'No disponible',
        kipkit: 'Sí, incluso con la app cerrada',
      },
      {
        topic: 'Trabajo en segundo plano',
        web: 'Solo Chromium, con horas de separación',
        kipkit: 'Previsto',
      },
      {
        topic: 'Integridad del código',
        web: 'El servidor puede cambiar el código cuando quiera',
        kipkit: 'Firmado; solo se actualiza con la misma clave del autor',
      },
      {
        topic: 'Red',
        web: 'Cualquier web por defecto',
        kipkit: 'Bloqueada por defecto; solo los dominios que la app declara',
      },
      {
        topic: 'Dónde funciona',
        web: 'Cualquier navegador, iPhone incluido',
        kipkit: 'Android hoy; Windows más adelante',
      },
    ],
  },
  safety: {
    title: 'Seguro por defecto',
    facts: [
      {
        term: 'Cada app por su lado',
        text: 'Cada app va en su propio origen. No puede leer los datos de otra ni salir de sus páginas.',
      },
      {
        term: 'Sin red si no lo declara',
        text: 'Una app solo puede conectarse a los dominios que indica, y ves esa lista antes de instalarla.',
      },
      {
        term: 'Paquetes firmados',
        text: 'La primera instalación fija la clave del autor. Una actualización firmada con otra clave se rechaza.',
      },
      {
        term: 'No nos llega nada',
        text: 'Kipkit no tiene cuentas y no envía datos a nuestros servidores.',
      },
    ],
  },
  build: {
    title: 'Para desarrolladores',
    lead: 'Programa con la web que ya conoces. El mismo paquete funciona en cualquier navegador, y dentro de Kipkit gana recordatorios, notificaciones y un almacenamiento que no se borra.',
    points: [
      'Cualquier framework que genere HTML, CSS, JavaScript y WebAssembly estáticos.',
      'Un SDK pequeño: compruebas una capacidad con host.has() y la app sigue funcionando donde no la hay.',
      'Una CLI, un servidor MCP y una skill, para que una IA cree, valide y publique apps a la primera.',
    ],
    snippetLabel: 'Programar un recordatorio diario',
    copy: 'Copiar código',
    copied: 'Copiado',
    copyFailed: 'No se pudo copiar',
  },
  download: {
    title: 'Consigue Kipkit',
    requirements: 'Necesita Android 8.0 o posterior. Después llegará Windows.',
    soonText: 'La alfa está casi lista. Escríbenos y te la mandamos en cuanto salga.',
    soonAction: 'Pedir la alfa',
    soonSubject: 'Alfa de Kipkit',
    soonNote: 'Solo usaremos tu correo para enviarte la alfa.',
    button: (version, size) => `Descargar Kipkit ${version} (${size})`,
    checksum: 'SHA-256',
    copyChecksum: 'Copiar la suma SHA-256',
    sideload: 'La primera vez, el móvil te pedirá permiso para instalar apps desde el navegador.',
  },
  footer: {
    license: 'Kipkit es código abierto con licencia Apache 2.0.',
    contact: 'Contacto',
    privacy: 'Privacidad',
    source: 'Código fuente',
    issues: 'Informar de un fallo',
    languages: 'Idiomas',
  },
  privacyPage: {
    updated: 'Última actualización: 14 de diciembre de 2026',
    sections: [
      {
        title: 'Quién es el responsable',
        paragraphs: [
          'El responsable de tus datos es {controller}, en España. Para cualquier cosa sobre esta política, escribe a contact@kipkit.dev.',
          'No vendemos datos, no creamos perfiles ni tomamos decisiones automatizadas sobre ti.',
        ],
      },
      {
        title: 'Esta web',
        paragraphs: [
          'kipkit.dev no usa cookies, no tiene analítica, rastreo ni publicidad y no carga nada de otras webs: las fuentes y las imágenes se sirven desde el propio kipkit.dev.',
          'Nuestro proveedor de alojamiento, Cloudflare, trata datos técnicos de cada visita, como tu dirección IP, tu navegador y la página que pides, para entregar la web y protegerla de ataques. La base legal es nuestro interés legítimo en mantener una web segura (art. 6.1.f del RGPD). Cloudflare actúa por cuenta nuestra con un contrato de encargo del tratamiento y conserva estos datos solo el tiempo que necesita para ese fin; nosotros no los guardamos ni los usamos para identificarte.',
          'Si Cloudflare tiene que comprobar que una visita no es un ataque automatizado, puede guardar una cookie de seguridad (cf_clearance). Es estrictamente necesaria para esa comprobación, no requiere consentimiento y no sirve para seguirte.',
        ],
      },
      {
        title: 'Cuando nos escribes',
        paragraphs: [
          'Si escribes a contact@kipkit.dev, por ejemplo para pedir la alfa, recibimos tu dirección de correo y tu mensaje. Solo los usamos para responderte y, si pediste la alfa, para enviártela.',
          'La base legal es nuestro interés legítimo en responder a los mensajes que recibimos (art. 6.1.f del RGPD) y, para la alfa, tu consentimiento (art. 6.1.a del RGPD), que puedes retirar cuando quieras escribiéndonos.',
          'El correo nos llega a través de Cloudflare Email Routing y se guarda en nuestro buzón de Gmail (Google). Lo borramos cuando ya no lo necesitamos para responderte y, como tarde, 12 meses después de tu último mensaje. Las peticiones de la alfa se borran cuando te la hemos enviado, o antes si nos lo pides.',
        ],
      },
      {
        title: 'La app de Kipkit',
        paragraphs: [
          'Kipkit no tiene cuentas y no nos envía datos. Tus apps y sus datos se quedan en tu móvil y nosotros no podemos verlos.',
          'Kipkit solo se conecta a: los registries que añades, para descargar apps y buscar sus actualizaciones; GitHub (GitHub, Inc.), como mucho cada 6 horas, para buscar y descargar versiones nuevas de Kipkit; y los dominios que declara cada app, que ves antes de instalarla. Como cualquier web, estos servicios ven tu dirección IP; Kipkit no les envía ningún identificador tuyo ni de tu móvil. La comprobación de actualizaciones de Kipkit se basa en nuestro interés legítimo en mantener la app segura y al día (art. 6.1.f del RGPD).',
          'La cámara solo se usa para escanear códigos QR, y las notificaciones solo para mostrar los recordatorios que programan tus apps. Puedes quitar ambos permisos en los ajustes de Android.',
        ],
      },
      {
        title: 'Las apps que instalas',
        paragraphs: [
          'Cada app la crea y la publica su autor, no nosotros. Una app solo puede enviar datos a los dominios que declaró. Si una app trata datos personales, el responsable es su autor: consulta su propia política. Lo mismo vale para los registries de otras personas: quien los gestiona responde de lo que registran.',
        ],
      },
      {
        title: 'Transferencias fuera de la UE',
        paragraphs: [
          'Cloudflare, Google y GitHub tienen sede en Estados Unidos. Las transferencias a estas empresas se amparan en el Marco de Privacidad de Datos UE-EE. UU., en el que participan, y en las cláusulas contractuales tipo de la Comisión Europea.',
        ],
      },
      {
        title: 'Tus derechos',
        paragraphs: [
          'Puedes pedirnos acceder a tus datos, rectificarlos o suprimirlos, limitar su uso u oponerte a él y recibirlos en un formato portable. Escribe a contact@kipkit.dev; respondemos en un plazo de un mes. Como guardamos muy pocos datos, puede que te pidamos algún detalle para encontrar los tuyos, como la dirección desde la que nos escribiste.',
          'Si crees que no hemos tratado bien tus datos, puedes reclamar ante la Agencia Española de Protección de Datos (AEPD, www.aepd.es) o ante la autoridad de protección de datos de tu país.',
        ],
      },
      {
        title: 'Cambios',
        paragraphs: ['Si esta política cambia, la fecha de arriba cambia con ella.'],
      },
    ],
  },
};
