import { test } from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import { audioScript } from '../src/audio.mjs';

function fixture(responses, token = 'a'.repeat(43)) {
 let now = Date.now(); const elements = new Map(), timers = [], calls = [], revoked = [];
 const make = tag => ({ tag, children: [], disabled: false, textContent: '', paused: false,
  append(...nodes) { for (const node of nodes) { node.parent = this; this.children.push(node); } },
  replaceChildren() { this.children = []; },
  remove() { this.parent.children = this.parent.children.filter(node => node !== this); },
  pause() { this.paused = true; }
 });
 const el = id => { if (!elements.has(id)) elements.set(id, make(id)); return elements.get(id); };
 const audio = () => el('clips').children.flatMap(node => node.children).filter(node => node.tag === 'audio');
 class Clock extends Date { static now() { return now; } }
 const context = { token, deadline: 0, el, Date: Clock, AbortSignal,
  document: { createElement: make, querySelectorAll: audio },
  URL: { createObjectURL: () => 'blob:test', revokeObjectURL: url => revoked.push(url) },
  setInterval: fn => timers.push(fn),
  fetch: async (path, options) => { calls.push({ path, options }); return responses.shift(); }
 };
 vm.runInNewContext(audioScript, context);
 return { el, audio, calls, revoked, now, context, tick: time => { now = time; timers.forEach(fn => fn()); } };
}
const clip = { id: '9b96bd29-673d-436a-bb5e-ac64aa19ee87', createdAt: Date.now(), durationMs: 1000 };
const response = data => ({ ok: true, status: 200, json: async () => data, blob: async () => new Blob(['test']) });

test('guardian audio requires manual loading, never autoplays, and clears players at expiry', async () => {
 const expiresAt = Date.now() + 60000;
 const f = fixture([response({ clips: [clip], expiresAt }), response(null)]);
 assert.equal(f.calls.length, 0);
 await f.el('load-audio').onclick(); assert.equal(f.calls.length, 1); assert.equal(f.audio().length, 0);
 await f.el('clips').children[0].children[1].onclick();
 assert.equal(f.calls[1].options.headers.Authorization, 'Bearer ' + 'a'.repeat(43));
 const player = f.audio()[0]; assert.equal(player.controls, true); assert.equal(player.autoplay, undefined);
 f.tick(expiresAt); assert.equal(player.paused, true); assert.equal(f.audio().length, 0);
 assert.deepEqual(f.revoked, ['blob:test']); assert.equal(f.el('load-audio').disabled, true);
});

test('expiry while a clip downloads prevents late audio from returning to the page', async () => {
 let finishBlob;
 const expiresAt = Date.now() + 60000;
 const f = fixture([response({ clips: [clip], expiresAt }), { ok: true, status: 200,
  blob: () => new Promise(resolve => { finishBlob = resolve; }) }]);
 await f.el('load-audio').onclick(); const pending = f.el('clips').children[0].children[1].onclick();
 await new Promise(resolve => setImmediate(resolve)); f.tick(expiresAt);
 finishBlob(new Blob(['test'])); await pending;
 assert.equal(f.audio().length, 0); assert.equal(f.el('clips').children.length, 0);
});

test('incomplete guardian credentials cannot load shared audio', async () => {
 const f = fixture([], 'invalid'); assert.equal(f.el('load-audio').disabled, true);
 await f.el('load-audio').onclick(); assert.equal(f.calls.length, 0);
});
