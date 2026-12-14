import type { Content } from '../content.ts';

// Brazilian Portuguese.
export const pt: Content = {
  code: 'pt-BR',
  locale: 'pt_BR',
  name: 'Português',
  home: {
    path: '/pt/',
    title: 'Kipkit: crie apps simples com IA e compartilhe com um código',
    description:
      'Descreva para sua IA o app de que você precisa, publique com um comando e abra com um código de seis caracteres. Os apps do Kipkit funcionam offline, podem te lembrar das coisas e não precisam de loja de apps nem de servidor.',
  },
  privacy: {
    path: '/pt/privacidade/',
    title: 'Política de privacidade | Kipkit',
    description:
      'O que o site do Kipkit e o app Kipkit para Android fazem com seus dados: sem contas, sem rastreamento e nada enviado aos nossos servidores.',
  },
  notFound: {
    title: 'Página não encontrada | Kipkit',
    text: 'Esta página não existe. O endereço pode estar errado ou a página mudou de lugar.',
    back: 'Ir para a página inicial',
  },
  skip: 'Pular para o conteúdo',
  nav: {
    label: 'Principal',
    download: 'Baixar',
    build: 'Para desenvolvedores',
    language: 'Idioma',
  },
  hero: {
    title: 'Descreva um app para sua IA. Use em minutos.',
    lead: 'O Kipkit é o novo jeito de fazer apps simples: sua IA cria o app, um comando publica e qualquer pessoa abre com um código, um link ou um QR. Sem loja de apps, sem fila de revisão e sem servidor para manter. Os apps funcionam offline e podem te lembrar das coisas.',
    download: 'Obter o Kipkit',
    build: 'Criar um app',
    codeLabel: 'Código de instalação',
    exampleNote: 'Código de exemplo',
    gridLabel: 'Apps instalados no Kipkit',
    apps: ['Notas', 'Tempo', 'Hábitos'],
    newApp: 'Gastos',
    platforms: 'O Kipkit funciona hoje no Android. Depois vem o Windows.',
  },
  steps: {
    title: 'Da ideia ao app',
    items: [
      {
        title: 'Peça o app para sua IA',
        text: 'Claude, ChatGPT ou qualquer assistente cria o app com a skill ou o servidor MCP do Kipkit. HTML, CSS e JavaScript puros, ou React, Vue, Svelte: qualquer coisa que gere arquivos estáticos.',
      },
      {
        title: 'Publique',
        text: 'Um comando assina o pacote com a sua chave e o coloca em um registry: uma pasta no seu PC ou qualquer hospedagem estática. Você recebe um código de seis caracteres.',
        code: 'kipkit publish',
      },
      {
        title: 'Abra com o código',
        text: 'Digite o código no Kipkit ou envie para quem você quiser que tenha o app. O Kipkit mostra o que o app pode fazer antes de instalá-lo, e as atualizações chegam sozinhas, só do mesmo autor.',
      },
    ],
  },
  comparison: {
    title: 'O que uma página web não consegue fazer',
    lead: 'Um app do Kipkit é um app web normal. O Kipkit acrescenta o que o navegador não deixa fazer.',
    caption: 'Um app web no navegador comparado com o mesmo app no Kipkit',
    web: 'App web no navegador',
    kipkit: 'O mesmo app no Kipkit',
    rows: [
      {
        topic: 'Instalar',
        web: 'A partir de um site hospedado, pelo menu do navegador',
        kipkit: 'Um código, link ou QR de qualquer hospedagem estática, até do seu PC',
      },
      {
        topic: 'Offline',
        web: 'Só o que o service worker guardou, e o navegador pode apagar',
        kipkit: 'O pacote assinado inteiro fica no celular e nunca é apagado sozinho',
      },
      {
        topic: 'Lembretes agendados',
        web: 'Não disponível',
        kipkit: 'Sim, mesmo com o app fechado',
      },
      {
        topic: 'Tarefas em segundo plano',
        web: 'Só no Chromium, com horas de intervalo',
        kipkit: 'Previsto',
      },
      {
        topic: 'Integridade do código',
        web: 'O servidor pode mudar o código a qualquer momento',
        kipkit: 'Assinado; só atualiza com a mesma chave do autor',
      },
      {
        topic: 'Rede',
        web: 'Qualquer site por padrão',
        kipkit: 'Bloqueada por padrão; só os domínios que o app declara',
      },
      {
        topic: 'Onde funciona',
        web: 'Qualquer navegador, inclusive no iPhone',
        kipkit: 'Android hoje; Windows depois',
      },
    ],
  },
  safety: {
    title: 'Seguro por padrão',
    facts: [
      {
        term: 'Cada app no seu canto',
        text: 'Cada app roda na sua própria origem. Não consegue ler os dados de outro app nem sair das próprias páginas.',
      },
      {
        term: 'Sem rede se não declarar',
        text: 'Um app só acessa os domínios que lista, e você vê essa lista antes de instalar.',
      },
      {
        term: 'Pacotes assinados',
        text: 'A primeira instalação fixa a chave do autor. Uma atualização assinada com outra chave é recusada.',
      },
      {
        term: 'Nada chega até nós',
        text: 'O Kipkit não tem contas e não envia dados aos nossos servidores.',
      },
    ],
  },
  build: {
    title: 'Para desenvolvedores',
    lead: 'Programe com a web que você já conhece. O mesmo pacote roda em qualquer navegador, e dentro do Kipkit ganha lembretes, notificações e um armazenamento que não some.',
    points: [
      'Qualquer framework que gere HTML, CSS, JavaScript e WebAssembly estáticos.',
      'Um SDK pequeno: você verifica um recurso com host.has() e o app continua funcionando onde ele não existe.',
      'Uma CLI, um servidor MCP e uma skill, para que uma IA crie, valide e publique apps de primeira.',
    ],
    snippetLabel: 'Agendar um lembrete diário',
    copy: 'Copiar código',
    copied: 'Copiado',
    copyFailed: 'Não foi possível copiar',
  },
  download: {
    title: 'Obtenha o Kipkit',
    requirements: 'Requer Android 8.0 ou mais recente. Depois vem o Windows.',
    soonText: 'A versão alfa está quase pronta. Escreva para nós e enviamos assim que sair.',
    soonAction: 'Pedir a alfa',
    soonSubject: 'Alfa do Kipkit',
    soonNote: 'Usaremos seu e-mail só para enviar a alfa.',
    button: (version, size) => `Baixar Kipkit ${version} (${size})`,
    checksum: 'SHA-256',
    copyChecksum: 'Copiar o hash SHA-256',
    sideload: 'Na primeira vez, o celular vai pedir permissão para instalar apps pelo navegador.',
  },
  footer: {
    license: 'O Kipkit é código aberto com licença Apache 2.0.',
    contact: 'Contato',
    privacy: 'Privacidade',
    source: 'Código-fonte',
    issues: 'Relatar um problema',
    languages: 'Idiomas',
  },
  privacyPage: {
    updated: 'Última atualização: 14 de dezembro de 2026',
    sections: [
      {
        title: 'Quem é o responsável',
        paragraphs: [
          'O responsável pelos seus dados (controlador) é {controller}, na Espanha. Para qualquer assunto sobre esta política, escreva para contact@kipkit.dev.',
          'Não vendemos dados, não criamos perfis nem tomamos decisões automatizadas sobre você.',
        ],
      },
      {
        title: 'Este site',
        paragraphs: [
          'O kipkit.dev não usa cookies, não tem análise de tráfego, rastreamento nem publicidade e não carrega nada de outros sites: as fontes e as imagens vêm do próprio kipkit.dev.',
          'Nossa hospedagem, a Cloudflare, trata dados técnicos de cada visita, como seu endereço IP, seu navegador e a página solicitada, para entregar o site e protegê-lo contra ataques. A base legal é nosso interesse legítimo em manter um site seguro (art. 6(1)(f) do RGPD). A Cloudflare age em nosso nome, com um contrato de tratamento de dados, e guarda esses dados só pelo tempo necessário para essa finalidade; nós não os armazenamos nem os usamos para identificar você.',
          'Se a Cloudflare precisar verificar que uma visita não é um ataque automatizado, ela pode gravar um cookie de segurança (cf_clearance). Ele é estritamente necessário para essa verificação, não exige consentimento e não serve para rastrear você.',
        ],
      },
      {
        title: 'Quando você nos escreve',
        paragraphs: [
          'Se você escrever para contact@kipkit.dev, por exemplo para pedir a alfa, recebemos seu endereço de e-mail e sua mensagem. Só os usamos para responder e, se você pediu a alfa, para enviá-la.',
          'A base legal é nosso interesse legítimo em responder às mensagens que recebemos (art. 6(1)(f) do RGPD) e, para a alfa, o seu consentimento (art. 6(1)(a) do RGPD), que você pode retirar a qualquer momento escrevendo para nós.',
          'O e-mail chega até nós pelo Cloudflare Email Routing e fica guardado na nossa caixa do Gmail (Google). Apagamos quando não precisamos mais dele para responder e, no máximo, 12 meses após sua última mensagem. Os pedidos da alfa são apagados depois que a enviamos, ou antes, se você pedir.',
        ],
      },
      {
        title: 'O app Kipkit',
        paragraphs: [
          'O Kipkit não tem contas e não nos envia dados. Seus apps e os dados deles ficam no seu celular, e nós não conseguimos vê-los.',
          'O Kipkit só se conecta a: os registries que você adiciona, para baixar apps e buscar atualizações deles; o GitHub (GitHub, Inc.), no máximo a cada 6 horas, para buscar e baixar novas versões do Kipkit; e os domínios que cada app declara, que você vê antes de instalar. Como qualquer site, esses serviços veem seu endereço IP; o Kipkit não envia a eles nenhum identificador seu ou do seu celular. A verificação de atualizações do Kipkit se baseia em nosso interesse legítimo em manter o app seguro e atualizado (art. 6(1)(f) do RGPD).',
          'A câmera é usada só para ler códigos QR, e as notificações só para mostrar os lembretes que seus apps agendam. Você pode revogar as duas permissões nas configurações do Android.',
        ],
      },
      {
        title: 'Apps que você instala',
        paragraphs: [
          'Cada app é criado e publicado pelo seu autor, não por nós. Um app só pode enviar dados aos domínios que declarou. Se um app trata dados pessoais, o responsável é o autor: consulte a política dele. O mesmo vale para registries de outras pessoas: quem os administra responde pelo que eles registram.',
        ],
      },
      {
        title: 'Transferências para fora da UE',
        paragraphs: [
          'A Cloudflare, o Google e o GitHub têm sede nos Estados Unidos. As transferências para essas empresas se baseiam no Quadro de Privacidade de Dados UE-EUA, do qual elas participam, e nas cláusulas contratuais-padrão da Comissão Europeia.',
        ],
      },
      {
        title: 'Seus direitos',
        paragraphs: [
          'Você pode nos pedir acesso aos seus dados, a correção ou a exclusão deles, limitar o uso ou se opor a ele e recebê-los em formato portátil. Escreva para contact@kipkit.dev; respondemos em até um mês. Como guardamos pouquíssimos dados, talvez peçamos algum detalhe para encontrar os seus, como o endereço de onde você escreveu.',
          'Se achar que não tratamos seus dados corretamente, você pode reclamar à Agência Espanhola de Proteção de Dados (AEPD, www.aepd.es) ou à autoridade de proteção de dados do seu país, como a ANPD no Brasil.',
        ],
      },
      {
        title: 'Mudanças',
        paragraphs: ['Se esta política mudar, a data acima muda junto.'],
      },
    ],
  },
};
