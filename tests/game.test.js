// Checks the game's own logic without a phone: node --test tests/game.test.js
// Reads the page as shipped, so it can never drift from what is in the app.
const test = require('node:test'), assert = require('node:assert'), fs = require('node:fs'), path = require('node:path'), vm = require('node:vm');
const page = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/index.html'), 'utf8');
const script = page.match(/<script>([\s\S]*?)<\/script>/)[1];
const logic = script.slice(script.indexOf('/* ---- Tiles:'), script.indexOf('/* ---- Game state'));
const G = new Function('performance', logic + ';return{BOARDS,jboard,wboard,dealFor,jdeal,rngOf,mk,SEEDS,solver,DAYS,DSEED,CSEED,WSEED,WEEK1,eboard,epick,tboard,tpick,pboard,ppick,SLOTS}')(performance);

const isFree = (s, on, i) => !s[i].up.some(j => on[j]) && !(s[i].ice && s[i].ice.every(j => on[j])) && (!s[i].l.some(j => on[j]) || !s[i].r.some(j => on[j]));

test('the script has no syntax errors', () => { new vm.Script(script); });

test('nothing loads from the internet', () => {
  const urls = (page.match(/https?:\/\/[^"'`\s)]+/g) || []).filter(u => u !== 'http://www.w3.org/2000/svg');
  assert.deepStrictEqual(urls, []);
  for (const [, file] of page.matchAll(/url\((fonts\/[^)]+)\)/g)) assert.ok(fs.existsSync(path.join(__dirname, '../app/src/main/assets', file)), file);
});

test('every journey deal can be cleared, twists included', () => {
  let deals = 0;
  for (let n = 1; n <= 120; n++) for (const seed of G.SEEDS[n - 1]) {
    const { o, s } = G.jdeal(n, G.rngOf('j' + n + ':' + seed)), on = new Uint8Array(s.length).fill(1);
    for (const pair of o.ord) {
      for (const i of pair) assert.ok(on[i] && isFree(s, on, i), `board ${n}, deal ${seed}`);
      assert.strictEqual(G.mk(o[pair[0]]), G.mk(o[pair[1]]));
      on[pair[0]] = on[pair[1]] = 0;
    }
    assert.ok(!on.some(Boolean)); deals++;
  }
  assert.strictEqual(deals, 720);
});

const clears = (b, r) => {
  const o = G.dealFor(b, r), on = new Uint8Array(b.s.length).fill(1);
  for (const pair of o.ord) {
    for (const i of pair) assert.ok(on[i] && isFree(b.s, on, i), b.name);
    assert.strictEqual(G.mk(o[pair[0]]), G.mk(o[pair[1]]));
    on[pair[0]] = on[pair[1]] = 0;
  }
  assert.ok(!on.some(Boolean), b.name);
};

test('every daily, classic and weekly deal can be cleared', () => {
  const board = n => n <= 60 ? G.jboard(n) : G.BOARDS[n - 61];
  assert.deepStrictEqual(G.DAYS.flat().sort((a, b) => a - b), Array.from({ length: 66 }, (_, i) => i + 1), 'daily uses every board once');
  for (const n of G.DAYS.flat()) for (const s of G.DSEED[n]) clears(board(n), G.rngOf('d' + n + ':' + s));
  for (const b of G.BOARDS) for (const s of G.CSEED[b.id].split(',')) clears(b, G.rngOf('c' + b.id + ':' + s));
  G.WSEED.forEach((s, w) => {
    const d = new Date(Date.parse(G.WEEK1) + w * 6048e5).toISOString().slice(0, 10);
    clears(G.wboard(d), G.rngOf('w-' + d + ':' + s));
  });
});

test('the first 400 endless levels can be cleared, look right and are the same every time', () => {
  const again = new Function('performance', logic + ';return{epick}')(performance), seen = new Set();
  for (let n = 1; n <= 400; n++) {
    const b = G.eboard(n), { o, s, flag } = G.epick(n, 0, true), on = new Uint8Array(s.length).fill(1);
    assert.ok(b.s.length % 2 === 0 && b.s.length >= 58 && b.s.length <= 152, `Endless ${n} has ${b.s.length} tiles`);
    for (const p of b.s) assert.ok(b.s.some(q => q.x === -p.x && q.y === p.y && q.z === p.z), `Endless ${n} is lopsided`);
    for (const pair of o.ord) {
      for (const i of pair) assert.ok(on[i] && isFree(s, on, i), `Endless ${n}`);
      assert.strictEqual(G.mk(o[pair[0]]), G.mk(o[pair[1]]));
      on[pair[0]] = on[pair[1]] = 0;
    }
    assert.ok(!on.some(Boolean));
    seen.add(JSON.stringify(b.s.map(p => [p.x, p.y, p.z])));
    if (n % 40 === 0) { const x = again.epick(n, 0, true); assert.deepStrictEqual([{ ...x.o }, x.flag], [{ ...o }, flag]); }
  }
  assert.ok(seen.size >= 395, `only ${seen.size} different layouts`);
});

test('the first 400 tray levels can be cleared with room to spare, and are the same every time', () => {
  const again = new Function('performance', logic + ';return{tpick}')(performance);
  for (let n = 1; n <= 400; n++) {
    const s = G.tboard(n).s, { o, flag, seq } = G.tpick(n, 0, true), on = new Uint8Array(s.length).fill(1), tray = [];
    assert.ok(s.length % 2 === 0 && s.length >= 30 && s.length <= 110, `Tray ${n} has ${s.length} tiles`);
    assert.ok(Math.max(...s.map(p => p.x)) - Math.min(...s.map(p => p.x)) <= 5, `Tray ${n} is too wide`);
    for (const t of s) if (t.z) assert.ok(s.some(u => u.z === t.z - 1 && Math.abs(u.x - t.x) < 1 && Math.abs(u.y - t.y) < 1), `Tray ${n} has a floating tile`);
    for (const a of s) for (const b of s) assert.ok(a === b || a.z !== b.z || Math.abs(a.x - b.x) >= 1 || Math.abs(a.y - b.y) >= 1, `Tray ${n} has two tiles in one place`);
    for (const i of seq) {
      assert.ok(on[i] && isFree(s, on, i), `Tray ${n}`); on[i] = 0;
      const at = tray.indexOf(o[i]); if (at < 0) tray.push(o[i]); else tray.splice(at, 1);
      assert.ok(tray.length < G.SLOTS, `Tray ${n} fills up`);
    }
    assert.ok(!on.some(Boolean) && !tray.length);
    if (n < 8) assert.deepStrictEqual(flag, {});
    if (n % 40 === 0) { const x = again.tpick(n, 0, true); assert.deepStrictEqual(x, { o, flag, seq }); }
  }
});

test('the first 400 Play levels can be cleared, sit properly and are the same every time', () => {
  const again = new Function('performance', logic + ';return{ppick}')(performance), seen = new Set();
  for (let n = 1; n <= 400; n++) {
    const s = G.pboard(n).s, { o, flag } = G.ppick(n, 0, true), on = new Uint8Array(s.length).fill(1);
    assert.ok(s.length % 2 === 0 && s.length >= 30 && s.length <= 120, `Level ${n} has ${s.length} tiles`);
    assert.ok(Math.max(...s.map(p => p.x)) - Math.min(...s.map(p => p.x)) <= 5, `Level ${n} is too wide`);
    for (const t of s) if (t.z) assert.ok(s.some(u => u.z === t.z - 1 && Math.abs(u.x - t.x) < 1 && Math.abs(u.y - t.y) < 1), `Level ${n} has a floating tile`);
    for (const a of s) for (const b of s) assert.ok(a === b || a.z !== b.z || Math.abs(a.x - b.x) >= 1 || Math.abs(a.y - b.y) >= 1, `Level ${n} has two tiles in one place`);
    for (const pair of o.ord) {
      for (const i of pair) assert.ok(on[i] && isFree(s, on, i), `Level ${n}`);
      assert.strictEqual(o[pair[0]], o[pair[1]]);
      on[pair[0]] = on[pair[1]] = 0;
    }
    assert.ok(!on.some(Boolean));
    seen.add(JSON.stringify(s.map(p => [p.x, p.y, p.z])));
    if (n % 40 === 0) { const x = again.ppick(n, 0, true); assert.deepStrictEqual([{ ...x.o }, x.flag], [{ ...o }, flag]); }
  }
  assert.ok(seen.size >= 395, `only ${seen.size} different layouts`);
});

test('every board has an even number of tiles and nothing floating', () => {
  const weeks = Array.from({ length: 60 }, (_, i) => G.wboard(new Date(Date.UTC(2026, 11, 21 + 7 * i)).toISOString().slice(0, 10)));
  for (const b of [...G.BOARDS, ...Array.from({ length: 120 }, (_, i) => G.jboard(i + 1)), ...weeks]) {
    assert.strictEqual(b.s.length % 2, 0, b.name);
    for (const t of b.s) if (t.z) assert.ok(b.s.some(u => u.z === t.z - 1 && Math.abs(u.x - t.x) < 1 && Math.abs(u.y - t.y) < 1), b.name);
  }
});

test('The Turtle uses a full 144-tile set', () => {
  const b = G.BOARDS.find(b => b.id === 'classic'), o = G.dealFor(b, G.rngOf('set')), count = {};
  b.s.forEach((_, i) => count[o[i]] = (count[o[i]] || 0) + 1);
  assert.strictEqual(b.s.length, 144);
  assert.strictEqual(Object.values(count).filter(n => n === 4).length, 34);
  assert.strictEqual(Object.values(count).filter(n => n === 1).length, 8);
});
