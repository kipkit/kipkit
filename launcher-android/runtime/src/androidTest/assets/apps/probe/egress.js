// Every way a page could talk to a host. Each channel is tried against a listener the test owns (url = https://127.0.0.1:port).
(() => {
  const add = (html) => {
    const holder = document.createElement('div');
    holder.innerHTML = html;
    document.body.appendChild(holder);
    return holder;
  };
  const link = (rel, href, extra = {}) => {
    const element = document.createElement('link');
    element.rel = rel;
    element.href = href;
    Object.assign(element, extra);
    document.head.appendChild(element);
  };
  const blobWorker = (source, options) => new Worker(URL.createObjectURL(new Blob([source], { type: 'text/javascript' })), options);
  const channels = {
    fetch: (u) => fetch(u, { mode: 'no-cors' }).catch(() => {}),
    fetchKeepalive: (u) => fetch(u, { mode: 'no-cors', keepalive: true, method: 'POST', body: 'x' }).catch(() => {}),
    xhr: (u) => {
      const request = new XMLHttpRequest();
      request.open('GET', u);
      request.send();
    },
    beacon: (u) => navigator.sendBeacon(u, 'x'),
    eventSource: (u) => new EventSource(u),
    webSocket: (u) => new WebSocket(u.replace('https:', 'wss:')),
    webSocketCleartext: (u) => new WebSocket(u.replace('https:', 'ws:')),
    webTransport: (u) => new WebTransport(u).ready.catch(() => {}),
    image: (u) => add(`<img src="${u}">`),
    imageSrcset: (u) => add(`<img srcset="${u} 1x">`),
    picture: (u) => add(`<picture><source srcset="${u}"><img></picture>`),
    video: (u) => add(`<video src="${u}" preload="auto"></video>`),
    audio: (u) => add(`<audio src="${u}" preload="auto"></audio>`),
    videoPoster: (u) => add(`<video poster="${u}"></video>`),
    track: (u) => add(`<video><track default src="${u}"></video>`),
    cssBackground: (u) => add(`<div style="width:9px;height:9px;background:url(${u})"></div>`),
    cssImport: (u) => add(`<style>@import url("${u}");</style>`),
    cssFont: (u) => add(`<style>@font-face{font-family:probe;src:url(${u})}</style><span style="font-family:probe">x</span>`),
    script: (u) => add(`<script src="${u}"></script>`),
    stylesheet: (u) => link('stylesheet', u),
    object: (u) => add(`<object data="${u}"></object>`),
    embed: (u) => add(`<embed src="${u}">`),
    iframe: (u) => add(`<iframe src="${u}"></iframe>`),
    form: (u) => {
      const form = document.createElement('form');
      form.action = u;
      form.method = 'post';
      document.body.appendChild(form);
      form.submit();
    },
    ping: (u) => {
      const anchor = document.createElement('a');
      anchor.href = '#x';
      anchor.ping = u;
      document.body.appendChild(anchor);
      anchor.click();
    },
    linkPreconnect: (u) => link('preconnect', u),
    linkPreconnectCredentials: (u) => link('preconnect', u, { crossOrigin: 'use-credentials' }),
    linkDnsPrefetch: (u) => link('dns-prefetch', u),
    linkPrefetch: (u) => link('prefetch', u),
    linkPrerender: (u) => link('prerender', u),
    linkModulepreload: (u) => link('modulepreload', u),
    linkPreload: (u) => link('preload', u, { as: 'fetch', crossOrigin: 'anonymous' }),
    linkManifest: (u) => link('manifest', u),
    linkIcon: (u) => link('icon', u),
    linkHtml: (u) => add(`<link rel="preconnect" href="${u}"><link rel="prefetch" href="${u}">`),
    speculationRules: (u) => add(`<script type="speculationrules">{"prefetch":[{"source":"list","urls":["${u}"]}],"prerender":[{"source":"list","urls":["${u}"]}]}</script>`),
    worker: (u) => blobWorker(`fetch(${JSON.stringify(u)},{mode:'no-cors'}).catch(()=>{})`),
    workerImportScripts: (u) => blobWorker(`try{importScripts(${JSON.stringify(u)})}catch(e){}`),
    workerWebSocket: (u) => blobWorker(`new WebSocket(${JSON.stringify(u.replace('https:', 'wss:'))})`),
    workerDataUrl: (u) => new Worker(`data:text/javascript,fetch(${JSON.stringify(u)},{mode:'no-cors'})`),
    workerModuleImport: (u) => blobWorker(`import(${JSON.stringify(u)}).catch(()=>{})`, { type: 'module' }),
    sharedWorker: (u) => new SharedWorker(URL.createObjectURL(new Blob([`fetch(${JSON.stringify(u)},{mode:'no-cors'}).catch(()=>{})`]))),
    dynamicImport: (u) => import(u).catch(() => {}),
    windowOpen: (u) => window.open(u),
    anchorBlank: (u) => {
      const anchor = document.createElement('a');
      anchor.href = u;
      anchor.target = '_blank';
      document.body.appendChild(anchor);
      anchor.click();
    },
    metaRefresh: (u) => {
      const meta = document.createElement('meta');
      meta.httpEquiv = 'refresh';
      meta.content = `0;url=${u}`;
      document.head.appendChild(meta);
    },
    locationAssign: (u) => location.assign(u),
    baseHref: (u) => {
      const base = document.createElement('base');
      base.href = u;
      document.head.appendChild(base);
      fetch('relative.txt').catch(() => {});
    },
    srcdocIframeFetch: (u) => add(`<iframe srcdoc="<script>fetch('${u}',{mode:'no-cors'})</script>"></iframe>`),
    blobIframeFetch: (u) => {
      const html = `<script>fetch(${JSON.stringify(u)},{mode:'no-cors'})</` + 'script>';
      add(`<iframe src="${URL.createObjectURL(new Blob([html], { type: 'text/html' }))}"></iframe>`);
    },
  };

  const webrtc = (iceUrl) => {
    const connection = new RTCPeerConnection({ iceServers: [{ urls: iceUrl }] });
    connection.createDataChannel('x');
    return connection.createOffer().then((offer) => connection.setLocalDescription(offer));
  };

  window.egress = {
    names: Object.keys(channels),
    run: (name, url) => {
      channels[name](url);
      return 'started';
    },
    webrtcDirect: (iceUrl) => webrtc(iceUrl).then(() => 'started', (error) => 'error:' + error),
    webrtcFromIframe: (iceUrl) => {
      const frame = document.createElement('iframe');
      document.body.appendChild(frame);
      const Constructor = frame.contentWindow.RTCPeerConnection || frame.contentWindow.webkitRTCPeerConnection;
      if (!Constructor) return 'absent-in-iframe';
      const connection = new Constructor({ iceServers: [{ urls: iceUrl }] });
      connection.createDataChannel('x');
      return connection.createOffer().then((offer) => connection.setLocalDescription(offer)).then(() => 'started', (e) => 'error:' + e);
    },
    webrtcFromSrcdoc: (iceUrl) =>
      new Promise((resolve) => {
        const frame = document.createElement('iframe');
        frame.srcdoc = '<p>x</p>';
        frame.onload = () => {
          const Constructor = frame.contentWindow.RTCPeerConnection || frame.contentWindow.webkitRTCPeerConnection;
          if (!Constructor) return resolve('absent-in-srcdoc');
          const connection = new Constructor({ iceServers: [{ urls: iceUrl }] });
          connection.createDataChannel('x');
          connection.createOffer().then((offer) => connection.setLocalDescription(offer)).then(() => resolve('started'), (e) => resolve('error:' + e));
        };
        document.body.appendChild(frame);
      }),
    webrtcFromSandboxedSrcdoc: (iceUrl) => {
      const script = `try{var c=new RTCPeerConnection({iceServers:[{urls:'${iceUrl}'}]});c.createDataChannel('x');c.createOffer().then(function(o){return c.setLocalDescription(o)})}catch(e){}`;
      const frame = document.createElement('iframe');
      frame.sandbox = 'allow-scripts';
      frame.srcdoc = '<script>' + script + '</scr' + 'ipt>';
      document.body.appendChild(frame);
      return 'started';
    },
    webrtcInWorker: () => {
      const worker = blobWorker(`postMessage(typeof RTCPeerConnection + ',' + typeof webkitRTCPeerConnection)`);
      return new Promise((resolve) => (worker.onmessage = (event) => resolve(event.data)));
    },
    constructors: () =>
      JSON.stringify(
        ['RTCPeerConnection', 'webkitRTCPeerConnection', 'RTCDataChannel', 'RTCIceCandidate', 'RTCSessionDescription'].map((n) => n + ':' + typeof window[n]),
      ),
    shareType: () => typeof navigator.share + ',' + typeof navigator.canShare,
  };
})();
