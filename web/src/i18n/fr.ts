import type { Content } from '../content.ts';

export const fr: Content = {
  code: 'fr',
  locale: 'fr_FR',
  name: 'Français',
  home: {
    path: '/fr/',
    title: 'Kipkit : créez des applis simples avec l’IA et partagez-les avec un code',
    description:
      'Décrivez à votre IA l’appli dont vous avez besoin, publiez-la en une commande et ouvrez-la avec un code de six caractères. Les applis Kipkit fonctionnent hors ligne, peuvent vous rappeler des choses et n’ont besoin ni de store ni de serveur.',
  },
  privacy: {
    path: '/fr/confidentialite/',
    title: 'Politique de confidentialité | Kipkit',
    description:
      'Ce que le site Kipkit et l’appli Kipkit pour Android font de vos données : pas de compte, pas de pistage, rien n’est envoyé à nos serveurs.',
  },
  notFound: {
    title: 'Page introuvable | Kipkit',
    text: 'Cette page n’existe pas. L’adresse est peut-être mal saisie, ou la page a été déplacée.',
    back: 'Aller à l’accueil',
  },
  skip: 'Aller au contenu',
  nav: {
    label: 'Principale',
    download: 'Télécharger',
    build: 'Pour les développeurs',
    language: 'Langue',
  },
  hero: {
    title: 'Décrivez une appli à votre IA. Utilisez-la en quelques minutes.',
    lead: 'Kipkit est la nouvelle façon de créer des applis simples : votre IA fabrique l’appli, une commande la publie et n’importe qui l’ouvre avec un code, un lien ou un QR. Pas de store, pas de file de validation, pas de serveur à faire tourner. Les applis fonctionnent hors ligne et peuvent vous rappeler des choses.',
    download: 'Obtenir Kipkit',
    build: 'Créer une appli',
    codeLabel: 'Code d’installation',
    exampleNote: 'Code d’exemple',
    gridLabel: 'Applis installées dans Kipkit',
    apps: ['Notes', 'Météo', 'Habitudes'],
    newApp: 'Dépenses',
    platforms: 'Kipkit fonctionne aujourd’hui sur Android. Windows suivra.',
  },
  steps: {
    title: 'De l’idée à l’appli',
    items: [
      {
        title: 'Demandez une appli à votre IA',
        text: 'Claude, ChatGPT ou n’importe quel assistant la crée avec la skill ou le serveur MCP de Kipkit. Du HTML, CSS et JavaScript simples, ou React, Vue, Svelte : tout ce qui produit des fichiers statiques.',
      },
      {
        title: 'Publiez-la',
        text: 'Une commande signe le paquet avec votre clé et le place dans un registry : un dossier sur votre PC ou n’importe quel hébergement statique. Vous obtenez un code de six caractères.',
        code: 'kipkit publish',
      },
      {
        title: 'Ouvrez-la avec le code',
        text: 'Tapez le code dans Kipkit, ou envoyez-le à qui vous voulez. Kipkit montre ce que l’appli peut faire avant de l’installer, et les mises à jour arrivent seules, uniquement du même auteur.',
      },
    ],
  },
  comparison: {
    title: 'Ce qu’une page web ne peut pas faire',
    lead: 'Une appli Kipkit est une appli web normale. Kipkit ajoute ce que le navigateur garde hors de portée.',
    caption: 'Une appli web dans le navigateur comparée à la même appli dans Kipkit',
    web: 'Appli web dans le navigateur',
    kipkit: 'La même appli dans Kipkit',
    rows: [
      {
        topic: 'Installer',
        web: 'Depuis un site hébergé, via le menu du navigateur',
        kipkit:
          'Un code, un lien ou un QR depuis n’importe quel hébergement statique, même votre PC',
      },
      {
        topic: 'Hors ligne',
        web: 'Seulement ce que le service worker a mis en cache, et le navigateur peut l’effacer',
        kipkit: 'Tout le paquet signé est sur le téléphone et n’est jamais effacé',
      },
      { topic: 'Rappels programmés', web: 'Non disponible', kipkit: 'Oui, même appli fermée' },
      {
        topic: 'Tâches en arrière-plan',
        web: 'Chromium uniquement, à des heures d’écart',
        kipkit: 'Prévu',
      },
      {
        topic: 'Intégrité du code',
        web: 'Le serveur peut changer le code à tout moment',
        kipkit: 'Signé ; mises à jour uniquement avec la même clé d’auteur',
      },
      {
        topic: 'Réseau',
        web: 'N’importe quel site par défaut',
        kipkit: 'Bloqué par défaut ; seulement les domaines que l’appli déclare',
      },
      {
        topic: 'Où ça marche',
        web: 'Tous les navigateurs, iPhone compris',
        kipkit: 'Android aujourd’hui ; Windows plus tard',
      },
    ],
  },
  safety: {
    title: 'Sûr par défaut',
    facts: [
      {
        term: 'Chaque appli chez elle',
        text: 'Chaque appli tourne dans sa propre origine. Elle ne peut ni lire les données d’une autre appli ni quitter ses propres pages.',
      },
      {
        term: 'Pas de réseau sans déclaration',
        text: 'Une appli ne peut joindre que les domaines qu’elle liste, et vous voyez cette liste avant l’installation.',
      },
      {
        term: 'Paquets signés',
        text: 'La première installation fixe la clé de l’auteur. Une mise à jour signée avec une autre clé est refusée.',
      },
      {
        term: 'Rien ne nous parvient',
        text: 'Kipkit n’a pas de comptes et n’envoie aucune donnée à nos serveurs.',
      },
    ],
  },
  build: {
    title: 'Pour les développeurs',
    lead: 'Développez avec le web que vous connaissez déjà. Le même paquet tourne dans n’importe quel navigateur, et dans Kipkit il gagne des rappels, des notifications et un stockage qui reste.',
    points: [
      'N’importe quel framework qui produit du HTML, CSS, JavaScript et WebAssembly statiques.',
      'Un petit SDK : vous testez une capacité avec host.has() et l’appli continue de marcher là où elle manque.',
      'Une CLI, un serveur MCP et une skill, pour qu’une IA crée, valide et publie des applis du premier coup.',
    ],
    snippetLabel: 'Programmer un rappel quotidien',
    copy: 'Copier le code',
    copied: 'Copié',
    copyFailed: 'Échec de la copie',
  },
  download: {
    title: 'Obtenir Kipkit',
    requirements: 'Nécessite Android 8.0 ou plus récent. Windows suivra.',
    soonText: 'L’alpha est presque prête. Écrivez-nous et nous vous l’enverrons dès sa sortie.',
    soonAction: 'Demander l’alpha',
    soonSubject: 'Alpha de Kipkit',
    soonNote: 'Nous utiliserons votre adresse e-mail uniquement pour vous envoyer l’alpha.',
    button: (version, size) => `Télécharger Kipkit ${version} (${size})`,
    checksum: 'SHA-256',
    copyChecksum: 'Copier l’empreinte SHA-256',
    sideload:
      'La première fois, votre téléphone vous demandera d’autoriser l’installation d’applis depuis le navigateur.',
  },
  footer: {
    license: 'Kipkit est open source sous licence Apache 2.0.',
    contact: 'Contact',
    privacy: 'Confidentialité',
    source: 'Code source',
    issues: 'Signaler un bug',
    languages: 'Langues',
  },
  privacyPage: {
    updated: 'Dernière mise à jour : 14 décembre 2026',
    sections: [
      {
        title: 'Qui est responsable',
        paragraphs: [
          'Le responsable du traitement de vos données est {controller}, en Espagne. Pour toute question sur cette politique, écrivez à contact@kipkit.dev.',
          'Nous ne vendons pas de données, ne créons pas de profils et ne prenons aucune décision automatisée vous concernant.',
        ],
      },
      {
        title: 'Ce site',
        paragraphs: [
          'kipkit.dev ne dépose aucun cookie, n’utilise ni mesure d’audience, ni pistage, ni publicité, et ne charge rien depuis d’autres sites : les polices et les images viennent de kipkit.dev lui-même.',
          'Notre hébergeur, Cloudflare, traite des données techniques de chaque visite, comme votre adresse IP, votre navigateur et la page demandée, pour distribuer le site et le protéger des attaques. La base légale est notre intérêt légitime à exploiter un site sécurisé (art. 6, paragraphe 1, point f) du RGPD). Cloudflare agit pour notre compte dans le cadre d’un accord de traitement des données et ne conserve ces données que le temps nécessaire à cette fin ; nous ne les stockons pas et ne les utilisons pas pour vous identifier.',
          'Si Cloudflare doit vérifier qu’une visite n’est pas une attaque automatisée, il peut déposer un cookie de sécurité (cf_clearance). Il est strictement nécessaire à cette vérification, ne requiert pas de consentement et ne sert pas à vous suivre.',
        ],
      },
      {
        title: 'Quand vous nous écrivez',
        paragraphs: [
          'Si vous écrivez à contact@kipkit.dev, par exemple pour demander l’alpha, nous recevons votre adresse e-mail et votre message. Nous les utilisons uniquement pour vous répondre et, si vous avez demandé l’alpha, pour vous l’envoyer.',
          'La base légale est notre intérêt légitime à répondre aux messages reçus (art. 6, paragraphe 1, point f) du RGPD) et, pour l’alpha, votre consentement (art. 6, paragraphe 1, point a) du RGPD), que vous pouvez retirer à tout moment en nous écrivant.',
          'Les e-mails nous parviennent via Cloudflare Email Routing et sont conservés dans notre boîte Gmail (Google). Nous les supprimons dès qu’ils ne sont plus utiles pour vous répondre, et au plus tard 12 mois après votre dernier message. Les demandes d’alpha sont supprimées une fois l’alpha envoyée, ou plus tôt si vous le demandez.',
        ],
      },
      {
        title: 'L’appli Kipkit',
        paragraphs: [
          'Kipkit n’a pas de comptes et ne nous envoie aucune donnée. Vos applis et leurs données restent sur votre téléphone, et nous ne pouvons pas les voir.',
          'Kipkit se connecte uniquement : aux registries que vous ajoutez, pour télécharger des applis et vérifier leurs mises à jour ; à GitHub (GitHub, Inc.), au plus toutes les 6 heures, pour vérifier et télécharger les nouvelles versions de Kipkit ; et aux domaines que chaque appli déclare, que vous voyez avant de l’installer. Comme tout site web, ces services voient votre adresse IP ; Kipkit ne leur envoie aucun identifiant de vous ou de votre téléphone. La vérification des mises à jour de Kipkit repose sur notre intérêt légitime à garder l’appli sûre et à jour (art. 6, paragraphe 1, point f) du RGPD).',
          'L’appareil photo sert uniquement à scanner des QR codes, et les notifications uniquement à afficher les rappels que programment vos applis. Vous pouvez retirer ces deux autorisations dans les réglages d’Android.',
        ],
      },
      {
        title: 'Les applis que vous installez',
        paragraphs: [
          'Chaque appli est créée et publiée par son auteur, pas par nous. Une appli ne peut envoyer des données qu’aux domaines qu’elle a déclarés. Si une appli traite des données personnelles, son auteur en est responsable : consultez sa propre politique. Il en va de même pour les registries gérés par d’autres personnes : leur gestionnaire répond de ce qu’ils enregistrent.',
        ],
      },
      {
        title: 'Transferts hors de l’UE',
        paragraphs: [
          'Cloudflare, Google et GitHub sont établis aux États-Unis. Les transferts vers ces sociétés reposent sur le cadre de protection des données UE–États-Unis, auquel elles participent, et sur les clauses contractuelles types de la Commission européenne.',
        ],
      },
      {
        title: 'Vos droits',
        paragraphs: [
          'Vous pouvez nous demander l’accès à vos données, leur rectification ou leur effacement, la limitation de leur traitement, vous opposer à celui-ci et les recevoir dans un format portable. Écrivez à contact@kipkit.dev ; nous répondons dans un délai d’un mois. Comme nous détenons très peu de données, nous pourrons vous demander des précisions pour retrouver celles qui vous concernent, par exemple l’adresse depuis laquelle vous nous avez écrit.',
          'Si vous estimez que vos données n’ont pas été traitées correctement, vous pouvez introduire une réclamation auprès de l’Agence espagnole de protection des données (AEPD, www.aepd.es) ou de l’autorité de protection des données de votre pays, comme la CNIL en France.',
        ],
      },
      {
        title: 'Modifications',
        paragraphs: ['Si cette politique change, la date ci-dessus change avec elle.'],
      },
    ],
  },
};
