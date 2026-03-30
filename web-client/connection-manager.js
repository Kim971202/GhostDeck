/**
 * connection-manager.js
 *
 * Manages the WebSocket connection with exponential back-off reconnection.
 * Placeholder for v3 WebRTC P2P / TURN fallback logic.
 *
 * States: DISCONNECTED → CONNECTING → CONNECTED → SUSPENDED → DISCONNECTED
 */

export class ConnectionManager {
  static BACKOFF = [1000, 2000, 4000, 8000, 16000, 30000];

  /**
   * @param {string} serverUrl  - e.g. "ws://localhost:8080"
   * @param {string} accessToken
   * @param {string} sessionId
   * @param {object} callbacks  - { onFrame, onMessage, onStateChange }
   */
  constructor(serverUrl, accessToken, sessionId, callbacks) {
    this.serverUrl   = serverUrl;
    this.accessToken = accessToken;
    this.sessionId   = sessionId;
    this.callbacks   = callbacks;

    this.ws          = null;
    this.state       = 'DISCONNECTED';
    this._attempt    = 0;
    this._reconnTimer = null;
  }

  connect() {
    this._setState('CONNECTING');
    const url = `${this.serverUrl}/ws/client?token=${this.accessToken}&sessionId=${this.sessionId}`;
    this.ws = new WebSocket(url);
    this.ws.binaryType = 'arraybuffer';

    this.ws.onopen = () => {
      this._attempt = 0;
      this._setState('CONNECTED');
      this._startPingMonitor();
    };

    this.ws.onmessage = (evt) => {
      if (evt.data instanceof ArrayBuffer) {
        this.callbacks.onFrame?.(evt.data);
      } else {
        try {
          const msg = JSON.parse(evt.data);
          this.callbacks.onMessage?.(msg);
        } catch (e) {
          console.warn('Invalid JSON from server:', evt.data);
        }
      }
    };

    this.ws.onclose = (evt) => {
      this._clearPingMonitor();
      this._setState('SUSPENDED');
      console.info(`WS closed: code=${evt.code}, reason=${evt.reason}`);
      this._scheduleReconnect();
    };

    this.ws.onerror = (err) => {
      console.error('WebSocket error', err);
    };
  }

  send(obj) {
    if (this.ws?.readyState === WebSocket.OPEN) {
      this.ws.send(JSON.stringify(obj));
    }
  }

  disconnect() {
    clearTimeout(this._reconnTimer);
    this._clearPingMonitor();
    if (this.ws) {
      this.ws.onclose = null; // suppress reconnect
      this.ws.close(1000, 'user disconnect');
      this.ws = null;
    }
    this._setState('DISCONNECTED');
  }

  _scheduleReconnect() {
    const delay = ConnectionManager.BACKOFF[
        Math.min(this._attempt, ConnectionManager.BACKOFF.length - 1)];
    this._attempt++;
    console.info(`Reconnecting in ${delay}ms (attempt ${this._attempt})`);
    this._reconnTimer = setTimeout(() => this.connect(), delay);
  }

  _setState(state) {
    this.state = state;
    this.callbacks.onStateChange?.(state);
  }

  _startPingMonitor() {
    this._lastPong = Date.now();
    this._pingTimer = setInterval(() => {
      if (Date.now() - this._lastPong > 15000) {
        console.warn('Ping timeout — forcing reconnect');
        this.ws?.close();
      }
    }, 5000);
  }

  _clearPingMonitor() {
    clearInterval(this._pingTimer);
  }

  // Called when server sends a ping/pong-equivalent (heartbeat ack)
  onServerPong() {
    this._lastPong = Date.now();
  }
}
