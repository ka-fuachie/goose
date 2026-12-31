#!/usr/bin/env node
// Plays a Mac that shares its limits, to check the phone with. With KIND=phone it plays a phone, to check a Mac with. It keeps its token in build/mac.json.
//   mac.mjs join <server> <key or code>      code      use <app> <seconds>      focus start|stop
//   rest start <seconds>|stop        rested                 how long the last break was meant to be, and "ended" when somebody ended it
//   shut <group> <seconds>           closes <group>          for how many seconds the other one closed it, 0 when it did not
//   apps                             pick <group> <app>       saw <app>      seconds the phone used it
//   sorted <app>                     what the settings say about it: counts, out, essential or nothing
import { createHash, randomUUID } from "node:crypto";
import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { deflateSync } from "node:zlib";

const FILE = "build/mac.json";
const [what, ...args] = process.argv.slice(2);
const mac = what === "join" ? { server: args[0] } : JSON.parse(readFileSync(FILE, "utf8"));

async function call(method, path, body, type = "application/json") {
  const response = await fetch(mac.server + path, { method, body: type === "application/json" && body ? JSON.stringify(body) : body, headers: { "content-type": type, authorization: `Bearer ${mac.token}` } });
  if (!response.ok) throw new Error(`${method} ${path}: ${response.status} ${await response.text()}`);
  return response.status === 204 ? null : response.json();
}

async function sync(...rows) {
  const seen = new Map();
  let answer = await call("POST", "/sync", { since: 0, rows });
  if (answer.refused.length) throw new Error(JSON.stringify(answer.refused));
  for (;;) {
    for (const row of answer.rows) seen.set(`${row.kind} ${row.id}`, row);
    if (!answer.more) return [...seen.values()].filter((row) => row.body);
    answer = await call("POST", "/sync", { since: answer.seq });
  }
}

/** A square of one colour with a lighter one in it. */
function png([r, g, b]) {
  const size = 96;
  const lines = Buffer.concat(Array.from({ length: size }, (_, y) => Buffer.from([0, ...Array.from({ length: size }, (_, x) =>
    x > 28 && x < 68 && y > 28 && y < 68 ? [240, 236, 226] : [r, g, b]).flat()])));
  const crc = (data) => { let c = ~0; for (const byte of data) { c ^= byte; for (let k = 0; k < 8; k++) c = (c >>> 1) ^ (0xedb88320 & -(c & 1)); } return ~c >>> 0; };
  const part = (name, data) => {
    const body = Buffer.concat([Buffer.from(name), data]);
    const out = Buffer.alloc(8 + body.length);
    out.writeUInt32BE(data.length, 0);
    body.copy(out, 4);
    out.writeUInt32BE(crc(body), 4 + body.length);
    return out;
  };
  const head = Buffer.alloc(13);
  head.writeUInt32BE(size, 0);
  head.writeUInt32BE(size, 4);
  head.set([8, 2, 0, 0, 0], 8);
  return Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 13, 10, 26, 10]), part("IHDR", head), part("IDAT", deflateSync(lines)), part("IEND", Buffer.alloc(0))]);
}

const now = Date.now();
switch (what) {
  case "join":
    Object.assign(mac, await call("POST", "/join", { name: process.env.KIND === "phone" ? "Galaxy Note20" : "MacBook Air", kind: process.env.KIND ?? "mac", ...(args[1].length === 8 ? { code: args[1] } : { key: args[1] }) }));
    mkdirSync("build", { recursive: true });
    writeFileSync(FILE, JSON.stringify(mac));
    break;
  case "code":
    console.log((await call("POST", "/code", {})).code);
    break;
  case "use":
    await sync({ kind: "used", id: randomUUID(), at: now, body: { app: args[0], start: now - args[1] * 1000, stop: now } });
    break;
  case "shut":
    await sync({ kind: "shut", id: randomUUID(), at: now, body: { group: args[0], start: now, stop: now + args[1] * 1000 } });
    break;
  case "closes": {
    const all = (await sync()).filter((row) => row.kind === "shut" && row.device !== mac.device && row.body.group === args[0]);
    console.log(Math.max(0, ...all.map(({ body }) => Math.round((body.stop - body.start) / 1000))));
    break;
  }
  case "focus":
    if (args[0] === "start") {
      mac.focus = { session: randomUUID(), run: randomUUID(), start: now };
      writeFileSync(FILE, JSON.stringify(mac));
    }
    {
      const { session, run, start } = mac.focus;
      const stop = args[0] === "start" ? null : now;
      await sync({ kind: "session", id: session, at: now, body: { task: null, start, stop } }, { kind: "run", id: run, at: now, body: { session, start, stop } });
    }
    break;
  case "rest": {
    if (args[0] === "start") {
      mac.rest = { id: randomUUID(), start: now, length: args[1] * 1000 };
      writeFileSync(FILE, JSON.stringify(mac));
    }
    const { id, start, length } = mac.rest;
    await sync({ kind: "rest", id, at: now, body: { start, stop: args[0] === "start" ? start + length : Math.min(now, start + length - 1), length } });
    break;
  }
  case "rested": {
    const last = (await sync()).filter((row) => row.kind === "rest").sort((a, b) => a.body.start - b.body.start).at(-1);
    console.log(last ? `${last.body.length / 1000}${last.body.stop < last.body.start + last.body.length ? " ended" : ""}` : "none");
    break;
  }
  case "apps":
    for (const [app, name, colour] of process.env.KIND === "phone" ? [["com.example.bank", "Bank", [48, 130, 96]], ["com.example.rides", "Rides", [60, 64, 74]], ["com.example.food", "Food", [214, 104, 52]]] : [["com.apple.Chess", "Chess", [107, 74, 44]], ["com.apple.Terminal", "Terminal", [44, 44, 44]], ["com.google.Chrome", "Google Chrome", [60, 120, 90]], ["com.apple.dt.Xcode", "Xcode", [40, 90, 180]]]) {
      const icon = png(colour);
      const hash = createHash("sha256").update(icon).digest("hex");
      await call("PUT", `/icons/${hash}`, icon, "image/png");
      await sync({ kind: "app", id: `${mac.device}:${process.env.KIND === "phone" ? "" : "mac:"}${app}`, at: now, body: { name, icon: hash } });
    }
    break;
  case "pick": {
    const row = (await sync()).find((row) => row.kind === "config");
    for (const { config } of row.body.list) config.groups.find((group) => group.id === args[0]).apps.push(args[1]);
    await sync({ kind: "config", id: "config", at: now, was: row.seq, body: row.body });
    break;
  }
  case "saw": {
    const uses = (await sync()).filter((row) => row.kind === "used" && row.device !== mac.device && row.body.app === args[0]);
    console.log(Math.round(uses.reduce((sum, { body }) => sum + body.stop - body.start, 0) / 1000));
    break;
  }
  case "sorted": {
    const { config } = (await sync()).find((row) => row.kind === "config").body.list.at(-1);
    const has = (kind) => config.groups.some((group) => group.kind === kind && group.apps.includes(args[0]));
    console.log(has("Open") ? "essential" : has("Everything") ? "out" : config.sorted?.includes(args[0]) ? "counts" : "nothing");
    break;
  }
  default:
    throw new Error("what?");
}
