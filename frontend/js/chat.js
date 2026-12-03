(function () {
  let client = null;
  let connected = false;
  let chatActive = false;
  let classSubscription = null;
  let presenceSubscription = null;

  const emit = (name, detail) => window.dispatchEvent(new CustomEvent(name, { detail }));

  function websocketUrl() {
    const url = new URL(window.APP_CONFIG.API_BASE);
    url.protocol = url.protocol === 'https:' ? 'https:' : 'http:';
    url.pathname = url.pathname.replace(/\/api\/v1\/?$/, '/ws');
    url.search = '';
    return url.toString();
  }

  function parseMessage(message) {
    try {
      return JSON.parse(message.body);
    } catch (error) {
      emit('chat:error', { message: 'Received an invalid chat response.' });
      return null;
    }
  }

  function subscribeToChat(instance) {
    if (!connected || !chatActive || instance !== client) return;
    if (!classSubscription) {
      classSubscription = instance.subscribe('/topic/class', message => {
        const body = parseMessage(message);
        if (body) emit('chat:message', body);
      });
    }
    if (!presenceSubscription) {
      presenceSubscription = instance.subscribe('/topic/presence', message => {
        const body = parseMessage(message);
        if (body && Array.isArray(body.online)) emit('chat:presence', body.online);
      });
    }
  }

  function unsubscribeFromChat() {
    if (classSubscription) classSubscription.unsubscribe();
    if (presenceSubscription) presenceSubscription.unsubscribe();
    classSubscription = null;
    presenceSubscription = null;
  }

  function start() {
    if (!Api.isLoggedIn() || client) return;
    if (!window.StompJs || !window.StompJs.Client || !window.SockJS) {
      emit('chat:connection', { connected: false, error: 'Chat client could not be loaded.' });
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
        connected = true;
        emit('chat:connection', { connected: true });
        instance.subscribe('/topic/notifications', message => {
          const event = parseMessage(message);
          if (event) emit('chat:notification', event);
        });
        subscribeToChat(instance);
      },
      onWebSocketClose: () => {
        if (client !== instance) return;
        connected = false;
        unsubscribeFromChat();
        emit('chat:connection', { connected: false });
      },
      onStompError: frame => {
        if (client !== instance) return;
        connected = false;
        unsubscribeFromChat();
        emit('chat:connection', {
          connected: false,
          error: frame.headers.message || 'Chat connection failed.'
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
    unsubscribeFromChat();
    if (instance) await instance.deactivate();
    emit('chat:connection', { connected: false });
  }

  function setChatActive(active) {
    chatActive = active;
    if (!active) {
      unsubscribeFromChat();
      return;
    }
    subscribeToChat(client);
  }

  function send(content) {
    if (!client || !connected || !navigator.onLine) return false;
    client.publish({
      destination: '/app/chat.send',
      body: JSON.stringify({ content })
    });
    return true;
  }

  window.ChatSocket = { start, stop, setChatActive, send };
})();
