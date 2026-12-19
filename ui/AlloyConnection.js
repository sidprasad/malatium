// A single Analyzer result owns this page. The app uses the standard Sterling
// messages, with one same-origin POST per request and no extra websocket port.
class AlloyConnection {
  readyState = WebSocket.OPEN;
  queue = Promise.resolve();

  constructor() {
    queueMicrotask(() => this.onopen?.());
  }
  close() {
    this.readyState = WebSocket.CLOSED;
    this.onclose?.();
  }
  send(data) {
    if (data === 'ping') {
      if (this.readyState === WebSocket.OPEN) this.onmessage?.({ data: 'pong' });
      return;
    }
    this.queue = this.queue.then(async () => {
      if (this.readyState !== WebSocket.OPEN) return;
      let reply;
      try {
        const response = await fetch('./message', {
          method: 'POST', headers: { 'Content-Type': 'application/json' }, body: data
        });
        if (!response.ok) throw new Error(await response.text());
        reply = await response.text();
      } catch (error) {
        const id = JSON.parse(data).payload?.id;
        const message = 'Could not complete the request. Check that Alloy is still open. ' + String(error);
        if (!id) {
          const note = document.createElement('p');
          note.setAttribute('role', 'alert');
          note.textContent = message;
          document.body.prepend(note);
          return;
        }
        reply = JSON.stringify({type:'data', version:1, payload:{update:[{id,diagnosticError:message}]}});
      }
      if (this.readyState === WebSocket.OPEN) this.onmessage?.({ data: reply });
    });
  }
}

// Only the published Alloy provider uses this endpoint. Leave other sockets alone.
window.WebSocket = new Proxy(WebSocket, {
  construct(target, args, newTarget) {
    if (args[0] === 'ws://localhost:4000/alloy') return new AlloyConnection();
    return Reflect.construct(target, args, newTarget);
  }
});
