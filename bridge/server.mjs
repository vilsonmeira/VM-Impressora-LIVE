import { createServer } from 'node:http';
import { WebSocketServer, WebSocket } from 'ws';
import { TikTokLiveConnection, WebcastEvent, ControlEvent, RoomIdRouteConfig } from 'tiktok-live-connector';

// Sem chave paga do Euler Stream: usa só as rotas públicas do TikTok.
RoomIdRouteConfig.skipFetchRoomIdFromEulerRoute = true;

const PORT = Number(process.env.PORT || 3000);
let USERNAME = (process.env.TIKTOK_USERNAME || 'vilson_vibes').replace(/^@/, '');
let currentLive = null;
const RETRY_MS = Math.max(5000, Number(process.env.TIKTOK_RETRY_MS || 30000));
const CONNECT_TIMEOUT_MS = Math.max(15000, Number(process.env.TIKTOK_CONNECT_TIMEOUT_MS || 60000));
// Chave gratuita do Euler Stream (assinatura da conexão). Sem ela, algumas redes
// recebem 401 do servidor de assinatura e a ponte não entra na LIVE.
const SIGN_API_KEY = process.env.SIGN_API_KEY || process.env.EULER_API_KEY || '';

// Estado atual da conexão com a LIVE, para /health e para quem conectar no WebSocket.
let tiktokStatus = 'waiting_live'; // waiting_live | live_connected
let connecting = false;
let retryTimer = null;
let attempt = 0;

const server = createServer((req, res) => {
  if (req.url === '/health') {
    res.writeHead(200, { 'content-type': 'application/json' });
    res.end(JSON.stringify({
      ok: true,
      app: 'VM Impressora LIVE',
      username: USERNAME,
      tiktok: tiktokStatus,
      clients: wss.clients.size
    }));
    return;
  }
  res.writeHead(200, { 'content-type': 'text/plain' });
  res.end('VM Impressora LIVE bridge');
});
const wss = new WebSocketServer({ server });
const broadcast = (payload) => {
  const data = JSON.stringify(payload);
  for (const client of wss.clients) {
    if (client.readyState === WebSocket.OPEN) client.send(data);
  }
};
const broadcastStatus = () => broadcast({ type: 'status', status: tiktokStatus, username: USERNAME });

wss.on('connection', socket => {
  socket.send(JSON.stringify({ type: 'status', status: 'bridge_connected', username: USERNAME }));
  socket.send(JSON.stringify({ type: 'status', status: tiktokStatus, username: USERNAME }));
  socket.on('message', raw => {
    try {
      const msg = JSON.parse(raw.toString());
      if (msg.type === 'set_username' && typeof msg.username === 'string') {
        const next = msg.username.trim().replace(/^@/, '');
        if (next && next !== USERNAME) {
          USERNAME = next;
          console.log(`Usuário da LIVE alterado pelo app para @${USERNAME}`);
          try { currentLive?.disconnect(); } catch {}
          currentLive = null;
          tiktokStatus = 'waiting_live';
          if (retryTimer) { clearTimeout(retryTimer); retryTimer = null; }
          broadcastStatus();
          setTimeout(connectToLive, 500);
        }
      }
    } catch {}
  });
});

function avatarOf(user) {
  const candidates = [
    user?.profilePicture?.urls?.[0],
    user?.profilePictureUrl,
    user?.avatarThumb?.urlList?.[0],
    user?.avatarMedium?.urlList?.[0],
    user?.avatarLarger?.urlList?.[0],
    user?.avatarUrl,
    user?.pictureUrls?.[0]
  ];
  return candidates.find(u => typeof u === 'string' && u.startsWith('http')) || '';
}

function attachEventHandlers(live) {
  live.on(ControlEvent.ERROR, err => {
    console.error('TikTok connector error:', err?.message || err);
  });
  live.on(ControlEvent.DISCONNECTED, () => {
    if (tiktokStatus === 'live_connected') {
      console.log('LIVE encerrada ou conexão caiu. Voltando a aguardar a próxima LIVE.');
    }
    tiktokStatus = 'waiting_live';
    broadcastStatus();
    scheduleRetry();
  });
  live.on(WebcastEvent.CHAT, e => broadcast({
    type: 'event', event: 'comment',
    username: e.user?.displayId || 'Usuário', avatar: avatarOf(e.user), text: e.content || ''
  }));
  live.on(WebcastEvent.GIFT, e => broadcast({
    type: 'event', event: 'gift',
    username: e.user?.displayId || 'Usuário', avatar: avatarOf(e.user),
    gift: e.giftDetails?.giftName || e.giftId || 'Presente',
    count: e.repeatCount || 1
  }));
  live.on(WebcastEvent.MEMBER, e => broadcast({
    type: 'event', event: 'member', username: e.user?.displayId || 'Novo usuário', avatar: avatarOf(e.user)
  }));
  live.on(WebcastEvent.LIKE, e => broadcast({
    type: 'event', event: 'like', username: e.user?.displayId || 'Fã da LIVE', avatar: avatarOf(e.user),
    count: e.likeCount || 1
  }));
  live.on(WebcastEvent.SOCIAL, e => {
    const action = String(e.displayType || e.label || '').toLowerCase();
    broadcast({
      type: 'event',
      event: action.includes('follow') || action.includes('seguiu') ? 'follow' : 'share',
      username: e.user?.displayId || 'TikTok', avatar: avatarOf(e.user)
    });
  });
}

function scheduleRetry() {
  if (retryTimer || connecting || tiktokStatus === 'live_connected') return;
  retryTimer = setTimeout(() => {
    retryTimer = null;
    connectToLive();
  }, RETRY_MS);
  retryTimer.unref?.();
}

async function connectToLive() {
  if (connecting || tiktokStatus === 'live_connected') return;
  connecting = true;
  attempt++;
  const live = new TikTokLiveConnection(USERNAME, SIGN_API_KEY ? { apiKey: SIGN_API_KEY } : {});
  currentLive = live;
  attachEventHandlers(live);
  try {
    const state = await Promise.race([
      live.connect(),
      new Promise((_, reject) => setTimeout(() => reject(new Error('connect_timeout')), CONNECT_TIMEOUT_MS))
    ]);
    tiktokStatus = 'live_connected';
    attempt = 0;
    console.log(`TikTok LIVE conectado. Room: ${state.roomId}`);
    broadcastStatus();
  } catch (err) {
    try { live.disconnect(); } catch {}
    tiktokStatus = 'waiting_live';
    if (String(err?.message || err).includes('401') && !SIGN_API_KEY) {
      console.log('O servidor de assinatura pediu uma chave gratuita (SIGN_API_KEY). Crie em eulerstream.com e configure no servidor da ponte.');
    }
    console.log(`@${USERNAME} ainda não está ao vivo (tentativa ${attempt}). Nova tentativa em ${Math.round(RETRY_MS / 1000)}s.`);
    broadcastStatus();
    scheduleRetry();
  } finally {
    connecting = false;
  }
}

// Sobe o servidor primeiro: o app conecta na ponte mesmo antes da LIVE começar,
// e a ponte fica tentando entrar na LIVE sozinha até conseguir.
server.listen(PORT, '0.0.0.0', () => {
  console.log(`VM bridge listening on ${PORT} for @${USERNAME}`);
  connectToLive();
});
