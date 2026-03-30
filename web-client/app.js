/**
 * app.js — GhostDeck Web Client
 *
 * Sections:
 *  1. Auth  — login / signup → JWT storage
 *  2. Devices — list devices, connect to session
 *  3. Remote  — render JPEG frames on Canvas, relay input
 */

import { InputHandler }     from './input-handler.js';
import { ConnectionManager } from './connection-manager.js';

// ── Config ────────────────────────────────────────────────────────────────
const SERVER_HTTP = window.location.origin;                     // http://host:8080
const SERVER_WS   = SERVER_HTTP.replace(/^http/, 'ws');        // ws://host:8080

// ── State ─────────────────────────────────────────────────────────────────
let accessToken  = localStorage.getItem('gd_access_token');
let sessionId    = null;
let connMgr      = null;
let inputHandler = null;
let frameCount   = 0;
let lastFrameTs  = 0;

// ── DOM ───────────────────────────────────────────────────────────────────
const $ = (id) => document.getElementById(id);
const authSection    = $('auth-section');
const deviceSection  = $('device-section');
const remoteSection  = $('remote-section');
const overlay        = $('connection-overlay');
const overlayMsg     = $('overlay-msg');
const canvas         = $('screen-canvas');
const ctx            = canvas.getContext('2d');

// ── Bootstrap ─────────────────────────────────────────────────────────────
if (accessToken) {
  showDevices();
} else {
  show(authSection);
}

// ── Auth ──────────────────────────────────────────────────────────────────
$('login-btn').addEventListener('click', () => doAuth('/api/auth/login'));
$('signup-btn').addEventListener('click', () => doAuth('/api/auth/signup'));

async function doAuth(endpoint) {
  const email    = $('email').value.trim();
  const password = $('password').value;
  const name     = email.split('@')[0]; // used only for signup

  try {
    const res = await api(endpoint, 'POST',
        endpoint.includes('signup') ? { email, password, name } : { email, password }, false);
    accessToken = res.accessToken;
    localStorage.setItem('gd_access_token', accessToken);
    $('auth-error').textContent = '';
    showDevices();
  } catch (e) {
    $('auth-error').textContent = e.message;
  }
}

// ── Devices ───────────────────────────────────────────────────────────────
async function showDevices() {
  hide(authSection);
  hide(remoteSection);
  show(deviceSection);

  const devices = await api('/api/devices', 'GET');
  const list = $('device-list');

  if (!devices.length) {
    list.innerHTML = '<p style="color:#6b7a90">No devices registered. Run the PC Agent to register.</p>';
    return;
  }

  list.innerHTML = devices.map(d => `
    <div class="device-card">
      <div class="device-info">
        <div class="device-name">
          <span class="status-dot ${d.online ? 'online' : 'offline'}"></span>${d.deviceName}
        </div>
        <div class="device-os">${d.osInfo || '—'}</div>
      </div>
      <button class="connect-btn" data-id="${d.id}" ${d.online ? '' : 'disabled'}>
        ${d.online ? 'Connect' : 'Offline'}
      </button>
    </div>
  `).join('');

  list.querySelectorAll('.connect-btn:not([disabled])').forEach(btn => {
    btn.addEventListener('click', () => connectDevice(Number(btn.dataset.id), btn.closest('.device-card').querySelector('.device-name').textContent.trim()));
  });
}

async function connectDevice(deviceId, deviceName) {
  showOverlay(`Connecting to ${deviceName}…`);
  try {
    const session = await api('/api/sessions', 'POST', { deviceId });
    sessionId = session.sessionId;
    $('toolbar-device-name').textContent = deviceName;
    startRemoteSession();
  } catch (e) {
    hideOverlay();
    alert(`Failed to connect: ${e.message}`);
  }
}

// ── Remote Session ────────────────────────────────────────────────────────
function startRemoteSession() {
  hide(deviceSection);
  show(remoteSection);

  connMgr = new ConnectionManager(SERVER_WS, accessToken, sessionId, {
    onFrame:       renderFrame,
    onMessage:     handleServerMsg,
    onStateChange: handleStateChange,
  });
  connMgr.connect();

  inputHandler = new InputHandler(canvas, (msg) => connMgr.send(msg));
  inputHandler.start();

  $('disconnect-btn').addEventListener('click', endSession, { once: true });
  $('fullscreen-btn').addEventListener('click', () => canvas.requestFullscreen?.());

  // FPS counter update
  setInterval(updateLatencyDisplay, 1000);
}

async function endSession() {
  inputHandler?.stop();
  connMgr?.disconnect();
  if (sessionId) {
    await api(`/api/sessions/${sessionId}`, 'DELETE').catch(() => {});
    sessionId = null;
  }
  hide(remoteSection);
  showDevices();
}

// ── Frame Rendering ───────────────────────────────────────────────────────
function renderFrame(buffer) {
  // Skip frame header (8 bytes) and decode JPEG
  const jpeg = new Uint8Array(buffer, 8);
  const blob = new Blob([jpeg], { type: 'image/jpeg' });
  const url  = URL.createObjectURL(blob);
  const img  = new Image();
  img.onload = () => {
    if (canvas.width !== img.width || canvas.height !== img.height) {
      canvas.width  = img.width;
      canvas.height = img.height;
    }
    ctx.drawImage(img, 0, 0);
    URL.revokeObjectURL(url);
    frameCount++;
    lastFrameTs = Date.now();
  };
  img.src = url;
}

// ── Server Messages ───────────────────────────────────────────────────────
function handleServerMsg(msg) {
  switch (msg.type) {
    case 'AGENT_READY':
      inputHandler?.setRemoteResolution(msg.screenWidth, msg.screenHeight);
      hideOverlay();
      break;
    case 'CLIPBOARD':
      navigator.clipboard?.writeText(msg.text).catch(() => {});
      break;
    case 'HEARTBEAT':
      connMgr?.onServerPong();
      break;
  }
}

function handleStateChange(state) {
  switch (state) {
    case 'CONNECTED':   hideOverlay(); break;
    case 'SUSPENDED':   showOverlay('Reconnecting…'); break;
    case 'DISCONNECTED': hideOverlay(); break;
  }
}

// ── Clipboard paste → remote ───────────────────────────────────────────────
document.addEventListener('paste', async (e) => {
  if (!connMgr || connMgr.state !== 'CONNECTED') return;
  const text = e.clipboardData?.getData('text');
  if (text) connMgr.send({ type: 'CLIPBOARD', text });
});

// ── UI Helpers ─────────────────────────────────────────────────────────────
function show(el) { el.classList.remove('hidden'); }
function hide(el) { el.classList.add('hidden'); }
function showOverlay(msg) { overlayMsg.textContent = msg; show(overlay); }
function hideOverlay()    { hide(overlay); }

function updateLatencyDisplay() {
  const fps = frameCount;
  frameCount = 0;
  $('toolbar-latency').textContent = `${fps} FPS`;
}

// ── API Helper ─────────────────────────────────────────────────────────────
async function api(path, method = 'GET', body = null, auth = true) {
  const headers = { 'Content-Type': 'application/json' };
  if (auth && accessToken) headers['Authorization'] = `Bearer ${accessToken}`;

  const res = await fetch(SERVER_HTTP + path, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });

  if (res.status === 401) {
    localStorage.removeItem('gd_access_token');
    accessToken = null;
    location.reload();
    throw new Error('Session expired');
  }

  const text = await res.text();
  if (!res.ok) {
    let msg = text;
    try { msg = JSON.parse(text).message || text; } catch (_) {}
    throw new Error(msg);
  }

  return text ? JSON.parse(text) : null;
}
