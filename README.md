# VM Impressora LIVE — Android + TikTok LIVE

Aplicativo Android nativo em Kotlin + Jetpack Compose, com impressora virtual animada e integração por ponte WebSocket.

## App Android
- Impressora virtual com papel avançando.
- Fila de eventos e contador de impressões.
- Botões de demonstração e seleção de foto.
- Campo de usuário TikTok (configurado inicialmente como @vilson_vibes).
- Campo para endereço WebSocket da ponte TikTok e botões conectar/desconectar.

## Ponte TikTok (backend)
A pasta `bridge/` contém um servidor Node.js que lê eventos públicos da LIVE de `TIKTOK_USERNAME` e os retransmite aos celulares conectados por WebSocket.

Requisitos: Node.js 20 ou superior.

```bash
cd bridge
npm install
TIKTOK_USERNAME=vilson_vibes npm start
```

O servidor abre a porta definida em `PORT` (padrão 3000) e fornece `/health`. Configure no Android o endereço WebSocket público do servidor, por exemplo `wss://SEU-DOMINIO/`. Em produção, hospede atrás de TLS/HTTPS e use um serviço que mantenha processos Node.js e WebSockets persistentes. Não use uma URL HTTP comum no campo WebSocket.

## Gerar APK
1. Abra a aba **Actions** do GitHub.
2. Aguarde o fluxo **Build Android APK** terminar com sucesso.
3. Abra a execução e baixe o artefato `VM-Impressora-LIVE-debug`.
4. Extraia o ZIP e instale `app-debug.apk` no Android.

## Limitações e segurança
A leitura de eventos usa `tiktok-live-connector`, um projeto não oficial de engenharia reversa. O protocolo pode mudar, a conexão só funciona quando a conta está ao vivo e alguns eventos podem não estar disponíveis em todas as regiões/salas. Não informe senha, cookies ou códigos do TikTok. O bridge apenas lê eventos públicos e retransmite ao app.
