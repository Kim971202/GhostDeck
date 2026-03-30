/**
 * input-handler.js
 *
 * Captures keyboard and mouse events on the remote canvas and converts them
 * to GhostDeck protocol messages.
 *
 * Coordinate scaling: canvas may be displayed smaller than the remote screen
 * resolution. We scale (x,y) from canvas CSS pixels → remote screen pixels.
 */

export class InputHandler {
  /** @param {HTMLCanvasElement} canvas */
  /** @param {(msg: object) => void} sendFn */
  constructor(canvas, sendFn) {
    this.canvas   = canvas;
    this.sendFn   = sendFn;
    this.remoteW  = 1920;
    this.remoteH  = 1080;
    this._bound   = {};
    this._active  = false;
  }

  setRemoteResolution(w, h) {
    this.remoteW = w;
    this.remoteH = h;
  }

  start() {
    if (this._active) return;
    this._active = true;

    this._bound.mouseMove    = (e) => this._onMouseMove(e);
    this._bound.mouseDown    = (e) => this._onMouseDown(e);
    this._bound.mouseUp      = (e) => this._onMouseUp(e);
    this._bound.contextMenu  = (e) => e.preventDefault();
    this._bound.wheel        = (e) => this._onWheel(e);
    this._bound.keyDown      = (e) => this._onKeyDown(e);
    this._bound.keyUp        = (e) => this._onKeyUp(e);

    this.canvas.addEventListener('mousemove',   this._bound.mouseMove);
    this.canvas.addEventListener('mousedown',   this._bound.mouseDown);
    this.canvas.addEventListener('mouseup',     this._bound.mouseUp);
    this.canvas.addEventListener('contextmenu', this._bound.contextMenu);
    this.canvas.addEventListener('wheel',       this._bound.wheel, { passive: true });
    window.addEventListener('keydown',  this._bound.keyDown);
    window.addEventListener('keyup',    this._bound.keyUp);
  }

  stop() {
    if (!this._active) return;
    this._active = false;

    this.canvas.removeEventListener('mousemove',   this._bound.mouseMove);
    this.canvas.removeEventListener('mousedown',   this._bound.mouseDown);
    this.canvas.removeEventListener('mouseup',     this._bound.mouseUp);
    this.canvas.removeEventListener('contextmenu', this._bound.contextMenu);
    this.canvas.removeEventListener('wheel',       this._bound.wheel);
    window.removeEventListener('keydown', this._bound.keyDown);
    window.removeEventListener('keyup',   this._bound.keyUp);
  }

  _scale(e) {
    const rect   = this.canvas.getBoundingClientRect();
    const scaleX = this.remoteW / rect.width;
    const scaleY = this.remoteH / rect.height;
    return {
      x: Math.round((e.clientX - rect.left) * scaleX),
      y: Math.round((e.clientY - rect.top)  * scaleY),
    };
  }

  _onMouseMove(e) {
    const { x, y } = this._scale(e);
    this.sendFn({ type: 'MOUSE_MOVE', x, y });
  }

  _onMouseDown(e) {
    e.preventDefault();
    const { x, y } = this._scale(e);
    this.sendFn({ type: 'MOUSE_PRESS', x, y, button: e.button + 1 });
  }

  _onMouseUp(e) {
    const { x, y } = this._scale(e);
    this.sendFn({ type: 'MOUSE_RELEASE', x, y, button: e.button + 1 });
  }

  _onWheel(e) {
    this.sendFn({ type: 'SCROLL', deltaY: e.deltaY });
  }

  _onKeyDown(e) {
    // Let browser shortcuts (F5, Ctrl+R, etc.) pass through if canvas not focused
    if (document.activeElement !== this.canvas && document.activeElement !== document.body) return;
    e.preventDefault();
    this.sendFn({ type: 'KEY_DOWN', keyCode: e.keyCode, key: e.key });
  }

  _onKeyUp(e) {
    if (document.activeElement !== this.canvas && document.activeElement !== document.body) return;
    e.preventDefault();
    this.sendFn({ type: 'KEY_UP', keyCode: e.keyCode, key: e.key });
  }
}
