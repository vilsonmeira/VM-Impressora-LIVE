import { createServer } from 'node:http';
import { WebSocketServer, WebSocket } from 'ws';
import { TikTokLiveConnection, WebcastEvent, ControlEvent } from 'tiktok-live-connector';

const PORT = Number(process.env.PORT || 3000);
const USERNAME = (process.env.TIKTOK_USERNAME || 'vilson_vibes').replace(/^@/, '');
const server = createServer((req, res) => {
  if (req.url === '/health') {
    res.writeHead(200, { 'content-type': 'application/json' });
    res.end(JSON.stringify({ ok: true, app: 'VM Impressora LIVE', username: USERNAME }));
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
wss.on('connection', socket => {
  socket.send(JSON.stringify({ type: 'status', status: 'bridge_connected', username: USERNAME }));
});

const live = new TikTokLiveConnection(USERNAME);
live.on(ControlEvent.ERROR, err => {
  console.error('TikTok connector error:', err?.message || err);
  broadcast({ type: 'status', status: 'error', message: String(err?.message || err) });
});
live.on(ControlEvent.DISCONNECTED, () => broadcast({ type: 'status', status: 'disconnected' }));
live.on(WebcastEvent.CHAT, e => broadcast({
  type: 'event', event: 'comment',
  username: e.user?.displayId || 'Usuário', text: e.content || ''
}));
live.on(WebcastEvent.GIFT, e => broadcast({
  type: 'event', event: 'gift',
  username: e.user?.displayId || 'Usuário',
  gift: e.giftDetails?.giftName || e.giftId || 'Presente',
  count: e.repeatCount || 1
}));
live.on(WebcastEvent.MEMBER, e => broadcast({
  type: 'event', event: 'member', username: e.user?.displayId || 'Novo usuário'
}));
live.on(WebcastEvent.LIKE, e => broadcast({
  type: 'event', event: 'like', username: e.user?.displayId || 'Fã da LIVE',
  count: e.likeCount || 1
}));
live.on(WebcastEvent.SOCIAL, e => {
  const action = String(e.displayType || e.label || '').toLowerCase();
  broadcast({
    type: 'event',
    event: action.includes('follow') || action.includes('seguiu') ? 'follow' : 'share',
    username: e.user?.displayId || 'TikTok'
  });
});
try {
  const state = await live.connect();
  console.log('TikTok LIVE conectado. Room:', state.roomId);
  broadcast({ type: 'status', status: 'live_connected', username: USERNAME });
} catch (err) {
  console.error('Não foi possível conectar à LIVE:', err?.message || err);
  broadcast({ type: 'status', status: 'offline_or_error', message: String(err?.message || err) });
}
server.listen(PORT, '0.0.0.0', () => console.log(`VM bridge listening on ${PORT} for @${USERNAME}`));
