import { evictDurableObject, runInDurableObject } from "cloudflare:test";
import { env, exports } from "cloudflare:workers";
import { expect, test } from "vitest";
import worker from "../src/index";
import type { Answer } from "../src/home";
import type { Sent } from "../src/rows";

const MINUTE = 60_000;
const KEY = env.KEY;

const call = (path: string, init: RequestInit = {}, token = "") =>
  exports.default.fetch(new Request("https://goose.example" + path, { ...init, headers: { authorization: `Bearer ${token}`, ...init.headers } }));
const post = (path: string, body: unknown, token = "") => call(path, { method: "POST", body: JSON.stringify(body) }, token);

async function joinWith(how: { key?: string; code?: string }, name = "Phone", kind = "phone") {
  const response = await post("/join", { name, kind, ...how });
  return { status: response.status, ...(await response.json<{ device: string; token: string }>()) };
}

/** A device that remembers where it was, like the real ones. */
class Pretend {
  since = 0;
  rows = new Map<string, Record<string, unknown> | null>();
  seqs = new Map<string, number>();
  constructor(readonly device: string, readonly token: string) {}

  static async join(name: string, kind = "phone") {
    const { device, token } = await joinWith({ key: KEY }, name, kind);
    return new Pretend(device, token);
  }

  async sync(...rows: Sent[]): Promise<Answer> {
    let answer: Answer;
    const all: Answer["rows"] = [];
    let first: Answer | null = null;
    do {
      const response = await post("/sync", { since: this.since, rows: first ? [] : rows }, this.token);
      expect(response.status).toBe(200);
      answer = await response.json<Answer>();
      first ??= answer;
      all.push(...answer.rows);
      this.since = answer.seq;
    } while (answer.more);
    const not = new Set(first.refused.map((row) => `${row.kind} ${row.id}`));
    for (const row of rows) if (row && !not.has(`${row.kind} ${row.id}`)) this.rows.set(`${row.kind} ${row.id}`, row.body);
    for (const row of all) {
      this.rows.set(`${row.kind} ${row.id}`, row.body);
      this.seqs.set(`${row.kind} ${row.id}`, row.seq);
    }
    return { ...first, rows: all };
  }
}

const used = (id: string, start: number, stop: number, app = "loops"): Sent => ({ kind: "used", id, at: Math.min(stop, Date.now()), body: { app, start, stop } });
const task = (id: string, title: string, at: number): Sent => ({ kind: "task", id, at, body: { title } });
const config = (name: string, was: number): Sent => ({ kind: "config", id: "config", at: Date.now(), was, body: { list: [{ from: 0, config: { name } }] } });

test("strangers get nothing", async () => {
  expect((await joinWith({})).status).toBe(403);
  expect((await joinWith({ key: "wrong" })).status).toBe(403);
  expect((await joinWith({ code: "ABCDEFGH" })).status).toBe(403);
  for (const token of ["", "x", `${crypto.randomUUID()}.${"0".repeat(64)}`]) {
    expect((await post("/sync", { since: 0 }, token)).status).toBe(401);
    expect((await call("/live", { headers: { upgrade: "websocket" } }, token)).status).toBe(401);
    expect((await call("/devices", {}, token)).status).toBe(401);
  }
});

test("a scanned link opens a page that keeps the key to itself", async () => {
  const response = await call("/join");
  expect(response.headers.get("content-type")).toContain("text/html");
  expect(response.headers.get("content-security-policy")).toContain("default-src 'none'");
  expect(await response.text()).toContain("location.hash");
  expect(await (await call("/qr.js")).text()).toContain("qrcode");
});

test("a code lets in one device, once", async () => {
  const phone = await Pretend.join("Phone");
  const { code } = await (await post("/code", {}, phone.token)).json<{ code: string }>();
  expect(code).toMatch(/^[A-Z2-9]{8}$/);
  // However it was typed.
  const mac = await joinWith({ code: ` ${code.slice(0, 4).toLowerCase()}-${code.slice(4)}` }, "Mac", "mac");
  expect(mac.status).toBe(200);
  expect((await joinWith({ code }, "Another", "mac")).status).toBe(403);
  const { you, devices } = await (await call("/devices", {}, mac.token)).json<{ you: string; devices: { name: string }[] }>();
  expect(you).toBe(mac.device);
  expect(devices.map((device) => device.name)).toEqual(expect.arrayContaining(["Phone", "Mac"]));
});

test("the owner gets a code with the key, for the first device", async () => {
  expect((await post("/code", { key: "wrong" }, "").then((answer) => answer.status))).toBe(401);
  const ask = (body: unknown) => exports.default.fetch(new Request("https://goose.example/code", { method: "POST", body: JSON.stringify(body) }));
  for (const wrong of [{}, { key: "wrong" }, { key: 7 }, []]) expect((await ask(wrong)).status).toBe(403);
  const { code, until } = await (await ask({ key: KEY })).json<{ code: string; until: number }>();
  expect(until).toBeGreaterThan(Date.now() + 4 * MINUTE);
  expect((await joinWith({ code })).status).toBe(200);
  expect((await joinWith({ code })).status).toBe(403);
});

test("guessing uses the code up", async () => {
  const phone = await Pretend.join("Phone");
  const { code } = await (await post("/code", {}, phone.token)).json<{ code: string }>();
  await Promise.all(Array.from({ length: 5 }, () => joinWith({ code: "AAAAAAAA" })));
  expect((await joinWith({ code })).status).toBe(403);
});

test("a code runs out", async () => {
  const phone = await Pretend.join("Phone");
  const { code } = await (await post("/code", {}, phone.token)).json<{ code: string }>();
  await runInDurableObject(env.HOME.getByName("home"), (_, state) => void state.storage.sql.exec("UPDATE code SET until = ?", Date.now() - 1));
  expect((await joinWith({ code })).status).toBe(403);
});

test("what one device used, the other knows", async () => {
  const [phone, mac] = [await Pretend.join("Phone"), await Pretend.join("Mac", "mac")];
  const start = Date.now() - 30 * MINUTE;
  const id = crypto.randomUUID();
  expect((await phone.sync(used(id, start, start + MINUTE))).rows.some((row) => row.id === id)).toBe(false);
  const got = await mac.sync();
  expect(got.rows.find((row) => row.id === id)).toMatchObject({ device: phone.device, body: { app: "loops", start, stop: start + MINUTE } });
  // It grows while the app is open.
  await phone.sync(used(id, start, start + 5 * MINUTE));
  await mac.sync();
  expect(mac.rows.get(`used ${id}`)).toMatchObject({ stop: start + 5 * MINUTE });
});

test("time that was used cannot be taken back", async () => {
  const [phone, mac] = [await Pretend.join("Phone"), await Pretend.join("Mac", "mac")];
  const start = Date.now() - 30 * MINUTE;
  const id = crypto.randomUUID();
  await phone.sync(used(id, start, start + 20 * MINUTE));
  const shorter = await phone.sync(used(id, start + 10 * MINUTE, start + 11 * MINUTE));
  expect(shorter.refused).toEqual([]);
  expect(phone.rows.get(`used ${id}`)).toMatchObject({ start, stop: start + 20 * MINUTE });
  const { refused } = await phone.sync({ kind: "used", id, at: Date.now(), body: null });
  expect(refused).toEqual([{ kind: "used", id, why: "bad" }]);
  await mac.sync();
  expect(mac.rows.get(`used ${id}`)).toMatchObject({ start, stop: start + 20 * MINUTE });
});

test("focus started on one device can be stopped on the other", async () => {
  const [phone, mac] = [await Pretend.join("Phone"), await Pretend.join("Mac", "mac")];
  const start = Date.now() - 10 * MINUTE;
  const id = crypto.randomUUID();
  const session = (stop: number | null): Sent => ({ kind: "session", id, at: stop ?? start, body: { task: null, start, stop } });
  await phone.sync(session(null));
  await mac.sync(session(start + 9 * MINUTE));
  // The phone was offline and still thinks it is running, then says it ended later. The first end counts.
  await phone.sync(session(null));
  expect(phone.rows.get(`session ${id}`)).toMatchObject({ stop: start + 9 * MINUTE });
  await phone.sync(session(start + 10 * MINUTE));
  expect(phone.rows.get(`session ${id}`)).toMatchObject({ stop: start + 9 * MINUTE });
  await mac.sync();
  expect(mac.rows.get(`session ${id}`)).toMatchObject({ stop: start + 9 * MINUTE });
});

test("a pass can only get shorter", async () => {
  const phone = await Pretend.join("Phone");
  const start = Date.now();
  const id = crypto.randomUUID();
  const pass = (stop: number): Sent => ({ kind: "pass", id, at: start, body: { start, stop } });
  await phone.sync(pass(start + 5 * MINUTE));
  await phone.sync(pass(start + MINUTE));
  await phone.sync(pass(start + 60 * MINUTE));
  const other = await Pretend.join("Mac", "mac");
  await other.sync();
  expect(other.rows.get(`pass ${id}`)).toMatchObject({ stop: start + MINUTE });
  const long = { ...pass(start + 48 * 60 * MINUTE), id: crypto.randomUUID() };
  expect((await phone.sync(long)).refused[0]?.why).toBe("bad");
});

test("a break can end early, and a group that was closed stays closed", async () => {
  const phone = await Pretend.join("Phone");
  const start = Date.now();
  const [rest, shut] = [crypto.randomUUID(), crypto.randomUUID()];
  const row = (kind: string, id: string, stop: number, more = {}): Sent => ({ kind, id, at: start, body: { start, stop, ...more } });
  const social = { group: "social" };
  for (const minutes of [5, 2, 30]) {
    await phone.sync(row("rest", rest, start + minutes * MINUTE), row("shut", shut, start + minutes * 10 * MINUTE, social));
  }
  const other = await Pretend.join("Mac", "mac");
  await other.sync();
  expect(other.rows.get(`rest ${rest}`)).toMatchObject({ stop: start + 2 * MINUTE });
  expect(other.rows.get(`shut ${shut}`)).toMatchObject({ ...social, stop: start + 50 * MINUTE });
  const why = async (one: Sent) => (await phone.sync({ ...one, id: crypto.randomUUID() })).refused[0]?.why;
  expect(await why(row("rest", "", start + 5 * 60 * MINUTE))).toBe("bad");
  expect(await why(row("shut", "", start + 25 * 60 * MINUTE, social))).toBe("bad");
  expect(await why(row("shut", "", start + MINUTE))).toBe("bad");
  // Neither can be taken back.
  expect((await phone.sync({ kind: "shut", id: shut, at: start, body: null })).refused[0]?.why).toBe("bad");
});

test("a break knows how long it was meant to be, also once it was ended", async () => {
  const [phone, mac] = [await Pretend.join("Phone"), await Pretend.join("Mac", "mac")];
  const start = Date.now() - 20 * MINUTE;
  const id = crypto.randomUUID();
  const rest = (stop: number) => ({ kind: "rest", id, at: Date.now(), body: { start, stop, length: 5 * MINUTE } });
  await phone.sync(rest(start + 5 * MINUTE));
  await mac.sync();
  expect(mac.rows.get(`rest ${id}`)).toEqual({ start, stop: start + 5 * MINUTE, length: 5 * MINUTE });
  await mac.sync(rest(start + 5 * MINUTE - 1));
  await phone.sync(rest(start + 5 * MINUTE));
  expect(phone.rows.get(`rest ${id}`)).toEqual({ start, stop: start + 5 * MINUTE - 1, length: 5 * MINUTE });
});

test("the latest change to a task wins, whenever it arrives", async () => {
  const [phone, mac] = [await Pretend.join("Phone"), await Pretend.join("Mac", "mac")];
  const now = Date.now();
  const id = crypto.randomUUID();
  await mac.sync(task(id, "Newer", now));
  await phone.sync(task(id, "Older, from a phone that was offline", now - MINUTE));
  expect(phone.rows.get(`task ${id}`)).toEqual({ title: "Newer" });
  await phone.sync({ kind: "task", id, at: now + 1, body: null });
  await mac.sync();
  await mac.sync(task(id, "Older again", now));
  expect(mac.rows.get(`task ${id}`)).toBeNull();
});

test("settings are only changed by a device that saw the latest ones", async () => {
  const [phone, mac] = [await Pretend.join("Phone"), await Pretend.join("Mac", "mac")];
  await Promise.all([phone.sync(), mac.sync()]);
  const seq = phone.seqs.get("config config") ?? 0;
  await phone.sync(config("from the phone", seq));
  const late = await mac.sync(config("from the Mac", seq));
  expect(late.refused).toEqual([{ kind: "config", id: "config", why: "changed" }]);
  // It gets the other change at once, and can make its own again on top.
  expect(mac.rows.get("config config")).toEqual(config("from the phone", 0).body);
  const again = await mac.sync(config("both", mac.seqs.get("config config")!));
  expect(again.refused).toEqual([]);
  await phone.sync();
  expect(phone.rows.get("config config")).toEqual(config("both", 0).body);
});

test("nothing from the future, or without sense", async () => {
  const phone = await Pretend.join("Phone");
  const later = Date.now() + 60 * MINUTE;
  const good = crypto.randomUUID();
  const { refused } = await phone.sync(
    used("future", later, later + MINUTE),
    { ...task("ahead", "x", later) },
    { kind: "used", id: "backwards", at: 1, body: { app: "loops", start: 5, stop: 1 } },
    { kind: "used", id: "nothing", at: 1, body: {} },
    { kind: "toString", id: "a", at: 1, body: {} },
    { kind: "app", id: "someone:loops", at: 1, body: { name: "Loops" } },
    { kind: "task", id: "large", at: 1, body: { title: "x".repeat(70_000) } },
    null as unknown as Sent,
    task(good, "This one is fine", Date.now()),
  );
  expect(refused.map(({ why }) => why)).toEqual(["clock", "clock", "bad", "bad", "bad", "theirs", "bad", "bad"]);
  const mac = await Pretend.join("Mac", "mac");
  await mac.sync();
  expect(mac.rows.get(`task ${good}`)).toEqual({ title: "This one is fine" });
});

test("a long history comes in parts, with nothing missing", async () => {
  const phone = await Pretend.join("Phone");
  const start = Date.now() - 600 * MINUTE;
  const ids = Array.from({ length: 1_100 }, () => crypto.randomUUID());
  for (let i = 0; i < ids.length; i += 500) await phone.sync(...ids.slice(i, i + 500).map((id) => used(id, start, start + 1)));
  const mac = await Pretend.join("Mac", "mac");
  await mac.sync();
  expect(ids.filter((id) => !mac.rows.has(`used ${id}`))).toEqual([]);
});

test("a device that was removed is out, and its history stays", async () => {
  const [phone, mac] = [await Pretend.join("Phone"), await Pretend.join("Mac", "mac")];
  const id = crypto.randomUUID();
  await mac.sync(used(id, 1_000, 2_000), { kind: "app", id: `${mac.device}:code`, at: Date.now(), body: { name: "Code" } });
  expect((await call(`/devices/${mac.device}`, { method: "DELETE" }, phone.token)).status).toBe(204);
  expect((await post("/sync", { since: 0 }, mac.token)).status).toBe(401);
  expect((await call("/devices", {}, mac.token)).status).toBe(401);
  await phone.sync();
  expect(phone.rows.get(`used ${id}`)).toMatchObject({ stop: 2_000 });
  expect(phone.rows.get(`app ${mac.device}:code`)).toBeNull();
});

test("icons are kept by what they are", async () => {
  const phone = await Pretend.join("Phone");
  const png = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 1, 2, 3]);
  const hash = [...new Uint8Array(await crypto.subtle.digest("SHA-256", png))].map((b) => b.toString(16).padStart(2, "0")).join("");
  const put = (id: string, body: Uint8Array<ArrayBuffer>) => call(`/icons/${id}`, { method: "PUT", body }, phone.token);
  expect((await put(hash, png)).status).toBe(204);
  expect((await put("0".repeat(64), png)).status).toBe(400);
  expect((await put(hash, new Uint8Array([1, 2, 3, 4]))).status).toBe(400);
  expect((await put(hash, new Uint8Array(70_000))).status).toBe(413);
  const got = await call(`/icons/${hash}`, {}, phone.token);
  expect(new Uint8Array(await got.arrayBuffer())).toEqual(png);
  expect((await call(`/icons/${"0".repeat(64)}`, {}, phone.token)).status).toBe(404);
});

async function live(device: Pretend) {
  const response = await call("/live", { headers: { upgrade: "websocket" } }, device.token);
  const socket = response.webSocket!;
  const heard: Record<string, any>[] = [];
  const waiting: (() => void)[] = [];
  let closed = 0;
  socket.addEventListener("message", ({ data }) => { heard.push(data === "pong" ? { pong: true } : JSON.parse(data as string)); waiting.shift()?.(); });
  socket.addEventListener("close", ({ code }) => { closed = code; waiting.shift()?.(); });
  socket.accept();
  const next = async () => {
    if (!heard.length && !closed) await new Promise<void>((done) => waiting.push(done));
    return heard.shift() ?? { closed };
  };
  return { socket, next, say: (value: unknown) => socket.send(typeof value === "string" ? value : JSON.stringify(value)) };
}

test("the other device hears of it at once, also after the server slept", async () => {
  const [phone, mac] = [await Pretend.join("Phone"), await Pretend.join("Mac", "mac")];
  const [a, b] = [await live(phone), await live(mac)];
  a.say("ping");
  expect(await a.next()).toEqual({ pong: true });

  const id = crypto.randomUUID();
  a.say({ re: 1, since: 0, rows: [used(id, 1_000, 2_000)] });
  const answer = await a.next();
  expect(answer).toMatchObject({ re: 1, refused: [] });
  const word = await b.next();
  expect(word.seq).toBeGreaterThan(0);
  b.say({ re: "x", since: word.seq - 1 });
  expect((await b.next()).rows).toMatchObject([{ id, body: { stop: 2_000 } }]);

  await evictDurableObject(env.HOME.getByName("home"));
  a.say({ re: 2, since: word.seq, rows: [used(id, 1_000, 3_000)] });
  expect((await b.next()).seq).toBeGreaterThan(word.seq);

  // Asking without news does not wake the other one, so they do not keep each other busy.
  expect((await a.next()).re).toBe(2);
  a.say({ re: 3, since: 0 });
  expect((await a.next()).re).toBe(3);
  await call(`/devices/${phone.device}`, { method: "DELETE" }, mac.token);
  let end = await a.next();
  while (!end.closed) end = await a.next();
  expect(end.closed).toBe(4001);
});

test("settings with many versions are taken", async () => {
  const phone = await Pretend.join("Phone");
  const mac = await Pretend.join("Mac", "mac");
  await phone.sync();
  const was = phone.seqs.get("config config") ?? 0;
  const list = Array.from({ length: 60 }, (_, from) => ({ from, config: { groups: [{ id: "social", apps: Array(80).fill("com.example.some.app") }] } }));
  expect(JSON.stringify(list).length).toBeGreaterThan(100_000);
  expect((await phone.sync({ kind: "config", id: "config", at: Date.now(), was, body: { list } })).refused).toEqual([]);
  await mac.sync();
  expect(mac.rows.get("config config")).toEqual({ list });
  const huge = [{ from: 0, config: { name: "a".repeat(1024 * 1024) } }];
  expect((await phone.sync({ kind: "config", id: "config", at: Date.now(), was: phone.seqs.get("config config")!, body: { list: huge } })).refused[0]?.why).toBe("bad");
});

test("an app that is too old is told so, and can still leave", async () => {
  const [old, other] = [await Pretend.join("Old"), await Pretend.join("Mac", "mac")];
  const speaking = (path: string, speaks: string | null, oldest: string, init: RequestInit = {}) =>
    worker.fetch(new Request("https://goose.example" + path, { ...init, headers: { authorization: `Bearer ${old.token}`, ...(speaks ? { "goose-speaks": speaks } : {}) } }) as Request<unknown, IncomingRequestCfProperties>, { ...env, OLDEST: oldest });
  const sync = { method: "POST", body: JSON.stringify({ since: 0 }) };
  expect((await speaking("/sync", null, "1", sync)).status).toBe(200);
  expect((await speaking("/sync", null, "2", sync)).status).toBe(426);
  expect((await speaking("/sync", "2", "2", sync)).status).toBe(200);
  expect((await speaking("/live", "1", "2")).status).toBe(426);
  expect((await speaking("/join", "1", "2")).status).toBe(200);
  expect((await speaking(`/devices/${old.device}`, "1", "2", { method: "DELETE" })).status).toBe(204);
  expect((await call("/devices", {}, other.token).then((answer) => answer.json<{ devices: { id: string }[] }>())).devices.map((one) => one.id)).not.toContain(old.device);
});
