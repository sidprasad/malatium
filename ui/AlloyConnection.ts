// A single Analyzer result owns this page. The app uses the standard Sterling
// messages, with one same-origin POST per request and no extra websocket port.
export class AlloyConnection {
  onopen?: () => void;
  onclose?: () => void;
  onmessage?: (event: { data: string }) => void;
  readyState = 1;
  private queue = Promise.resolve();

  constructor() {
    queueMicrotask(() => this.onopen?.());
  }
  close() {
    this.readyState = 3;
    this.onclose?.();
  }
  send(data: string) {
    if (data === 'ping') {
      if (this.readyState === 1) this.onmessage?.({ data: 'pong' });
      return;
    }
    this.queue = this.queue.then(async () => {
      if (this.readyState !== 1) return;
      let reply: string;
      try {
        const offline = (window as any).alloyDemo;
        if (offline) reply = JSON.stringify(offline(JSON.parse(data)));
        else {
          const response = await fetch('./message', {
            method: 'POST', headers: { 'Content-Type': 'application/json' }, body: data
          });
          if (!response.ok) throw new Error(await response.text());
          reply = await response.text();
        }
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
      if (this.readyState === 1) this.onmessage?.({ data: reply });
    });
  }
}
