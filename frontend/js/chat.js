(function () {
  let client = null;
  let connected = false;
  let activeRoomId = null;
  let hasConnectedOnce = false;
  let roomSubs = [];
  let userSub = null;

  const emit = (name, detail) => window.dispatchEvent(new CustomEvent(name, { detail }));

  function websocketUrl() {
    const base = (window.APP_CONFIG && window.APP_CONFIG.API_BASE) || 'http://localhost:8080/api/v1';
    const url = new URL(base, location.origin);
    url.protocol = url.protocol === 'https:' ? 'https:' : 'http:';
    url.pathname = url.pathname.replace(/\/api\/v1\/?$/, '/ws');
    url.search = '';
    return url.toString();
  }

  function parseMessage(message) {
    try {
      return JSON.parse(message.body);
    } catch {
      emit('chat:error', { message: 'Received an invalid WebSocket payload.' });
      return null;
    }
  }

  function unsubscribeRoom() {
    roomSubs.forEach(sub => { try { sub.unsubscribe(); } catch { /* ignore */ } });
    roomSubs = [];
  }

  function subscribeRoom(instance, roomId) {
    unsubscribeRoom();
    if (!instance || !connected || !roomId || instance !== client) return;
    roomSubs.push(
      instance.subscribe(`/topic/classrooms/${roomId}/chat`, msg => {
        const body = parseMessage(msg);
        if (body) emit('chat:message', body);
      }),
      instance.subscribe(`/topic/classrooms/${roomId}/presence`, msg => {
        const body = parseMessage(msg);
        if (body && Array.isArray(body.online)) emit('chat:presence', { roomId, online: body.online });
      }),
      instance.subscribe(`/topic/classrooms/${roomId}/notifications`, msg => {
        const body = parseMessage(msg);
        if (body) emit('chat:notification', body);
      })
    );
  }

  function start() {
    if (!Api.isLoggedIn() || client) return;
    if (!window.StompJs || !window.StompJs.Client || !window.SockJS) {
      emit('chat:connection', { connected: false, error: 'Live chat client unavailable; REST fallback active.' });
      return;
    }

    const instance = new window.StompJs.Client({
      webSocketFactory: () => new window.SockJS(websocketUrl()),
      connectHeaders: { Authorization: 'Bearer ' + Api.token() },
      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        if (client !== instance) return;
        const reconnected = hasConnectedOnce;
        hasConnectedOnce = true;
        connected = true;
        emit('chat:connection', { connected: true, reconnected });
        userSub = instance.subscribe('/user/queue/notifications', msg => {
          const body = parseMessage(msg);
          if (body) emit('chat:notification', body);
        });
        if (activeRoomId) {
          subscribeRoom(instance, activeRoomId);
          if (reconnected) emit('chat:reconnected', { roomId: activeRoomId });
        }
      },
      onWebSocketClose: () => {
        if (client !== instance) return;
        connected = false;
        unsubscribeRoom();
        userSub = null;
        emit('chat:connection', { connected: false });
      },
      onStompError: frame => {
        if (client !== instance) return;
        connected = false;
        unsubscribeRoom();
        userSub = null;
        emit('chat:connection', {
          connected: false,
          error: (frame.headers && frame.headers.message) || 'Chat connection failed.'
        });
      }
    });

    client = instance;
    instance.activate();
  }

  async function stop() {
    const instance = client;
    client = null;
    connected = false;
    hasConnectedOnce = false;
    activeRoomId = null;
    unsubscribeRoom();
    if (userSub) { try { userSub.unsubscribe(); } catch { /* ignore */ } userSub = null; }
    if (instance) await instance.deactivate();
    emit('chat:connection', { connected: false });
  }

  function openRoom(roomId) {
    activeRoomId = roomId ? Number(roomId) : null;
    if (!client) start();
    else subscribeRoom(client, activeRoomId);
  }

  function closeRoom() {
    activeRoomId = null;
    unsubscribeRoom();
  }

  function sendToRoom(roomId, content, clientMessageId) {
    if (!client || !connected || !navigator.onLine) return false;
    client.publish({
      destination: `/app/classrooms/${roomId}/chat.send`,
      body: JSON.stringify({ content, clientMessageId })
    });
    return true;
  }

  window.ChatSocket = { start, stop, openRoom, closeRoom, sendToRoom };
})();
