import { DurableObject } from "cloudflare:workers";
import { newCode, same, sha256 } from "./keys";
import { merge, refuse, type Row, type Sent, type Why } from "./rows";

export interface Ask {
  /** The last seq the device has. */
  since: number;
  rows?: Sent[];
}

export interface Answer {
  /** The server's clock. */
  now: number;
  /** What to send as [Ask.since] next time. */
  seq: number;
  rows: Row[];
  /** There is more, so ask again. */
  more: boolean;
  refused: { kind: string; id: string; why: Why }[];
}

export interface Device {
  id: string;
  name: string;
  kind: string;
  joined: number;
  seen: number;
}

const PAGE = 500;
const MOST_ICONS = 3_000;
const CODE_LASTS = 5 * 60_000;
const TRIES = 5;

type Stored = { seq: number; kind: string; id: string; at: number; device: string; body: string | null };
const unpack = (row: Stored): Row => ({ ...row, body: row.body === null ? null : JSON.parse(row.body) });

/** Everything one person's devices share. There is one of these. */
export class Home extends DurableObject<Env> {
  private readonly sql = this.ctx.storage.sql;

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    this.sql.exec(`
      CREATE TABLE IF NOT EXISTS row (seq INTEGER PRIMARY KEY, kind TEXT NOT NULL, id TEXT NOT NULL, at INTEGER NOT NULL,
        device TEXT NOT NULL, body TEXT, UNIQUE (kind, id));
      CREATE TABLE IF NOT EXISTS device (id TEXT PRIMARY KEY, name TEXT NOT NULL, kind TEXT NOT NULL, joined INTEGER NOT NULL, seen INTEGER NOT NULL);
      CREATE TABLE IF NOT EXISTS code (code TEXT PRIMARY KEY, until INTEGER NOT NULL, tries INTEGER NOT NULL);
      CREATE TABLE IF NOT EXISTS icon (hash TEXT PRIMARY KEY, png BLOB NOT NULL);
    `);
    ctx.setWebSocketAutoResponse(new WebSocketRequestResponsePair("ping", "pong"));
  }

  // Devices

  join(name: string, kind: string): string {
    const id = crypto.randomUUID();
    const now = Date.now();
    this.sql.exec("INSERT INTO device VALUES (?, ?, ?, ?, ?)", id, name, kind, now, now);
    return id;
  }

  /** A code to type on a new device. A new one replaces the last. */
  makeCode(): { code: string; until: number } {
    const made = { code: newCode(), until: Date.now() + CODE_LASTS };
    this.sql.exec("DELETE FROM code");
    this.sql.exec("INSERT INTO code VALUES (?, ?, 0)", made.code, made.until);
    return made;
  }

  /** Works once. A few wrong guesses use it up too. */
  async joinWith(code: string, name: string, kind: string): Promise<string | null> {
    const [open] = this.sql.exec<{ code: string; until: number; tries: number }>("SELECT * FROM code").toArray();
    if (!open || open.until < Date.now() || open.tries >= TRIES) return null;
    // Counted before anything waits, so guesses at the same moment count too.
    this.sql.exec("UPDATE code SET tries = tries + 1");
    if (!(await same(code, open.code))) return null;
    if (this.sql.exec("DELETE FROM code WHERE code = ?", open.code).rowsWritten === 0) return null;
    return this.join(name, kind);
  }

  knows(device: string): boolean {
    return this.sql.exec("SELECT 1 FROM device WHERE id = ?", device).toArray().length > 0;
  }

  devices(): Device[] {
    return this.sql.exec("SELECT * FROM device ORDER BY joined").toArray() as unknown as Device[];
  }

  /** Its history stays, or taking a device out would give time back. */
  leave(device: string): void {
    this.sql.exec("DELETE FROM device WHERE id = ?", device);
    for (const [kind, id] of [...this.sql.exec("SELECT kind, id FROM row WHERE kind = 'app' AND device = ? AND body IS NOT NULL", device).raw()]) {
      this.put({ kind: kind as string, id: id as string, at: Date.now(), body: null }, device, true);
    }
    for (const socket of this.ctx.getWebSockets(device)) socket.close(4001, "removed");
    this.tell(device);
  }

  // Rows

  private last(): number {
    return (this.sql.exec("SELECT max(seq) AS seq FROM row").one().seq as number | null) ?? 0;
  }

  private find(kind: string, id: string): Row | null {
    const [row] = this.sql.exec<Stored>("SELECT * FROM row WHERE kind = ? AND id = ?", kind, id).toArray();
    return row ? unpack(row) : null;
  }

  private put(row: Pick<Row, "kind" | "id" | "at" | "body">, device: string, exists: boolean): number {
    const seq = this.last() + 1;
    const body = row.body === null ? null : JSON.stringify(row.body);
    if (exists) this.sql.exec("UPDATE row SET seq = ?, at = ?, device = ?, body = ? WHERE kind = ? AND id = ?", seq, row.at, device, body, row.kind, row.id);
    else this.sql.exec("INSERT INTO row VALUES (?, ?, ?, ?, ?, ?)", seq, row.kind, row.id, row.at, device, body);
    return seq;
  }

  /** Takes what [device] sends and gives back what it does not have yet. */
  sync(device: string, ask: Ask): Answer | null {
    if (!this.knows(device)) return null;
    const now = Date.now();
    const refused: Answer["refused"] = [];
    /** Rows that were kept just as they were sent, so there is no need to send them back. */
    const known = new Set<number>();
    /** Rows that differ from what was sent, which it has to hear about even if it had them before. */
    const corrected = new Map<number, Row>();
    const before = this.last();

    this.ctx.storage.transactionSync(() => {
      this.sql.exec("UPDATE device SET seen = ? WHERE id = ? AND seen < ?", now, device, now - 60_000);
      for (const sent of (ask.rows ?? []).slice(0, PAGE)) {
        const old = text(sent?.kind) && text(sent?.id) ? this.find(sent.kind, sent.id) : null;
        const why = refuse(sent, old, device, now);
        if (why) {
          refused.push({ kind: String(sent?.kind), id: String(sent?.id), why });
          continue;
        }
        const kept = merge(old, sent);
        if (!kept) {
          // What it sent lost to what was here, and it may have been told about that long ago.
          if (JSON.stringify(old!.body) !== JSON.stringify(sent.body)) corrected.set(old!.seq, old!);
          continue;
        }
        // History belongs to the device it happened on, whoever else adds to it.
        const seq = this.put({ kind: sent.kind, id: sent.id, ...kept }, old && old.kind !== "task" && old.kind !== "config" ? old.device : device, old !== null);
        // The settings always go back, because the next change needs their seq.
        if (sent.kind !== "config" && JSON.stringify(kept.body) === JSON.stringify(sent.body)) known.add(seq);
      }
    });

    const last = this.last();
    if (last > before) this.tell(device);

    const since = Number.isSafeInteger(ask.since) && ask.since >= 0 ? ask.since : 0;
    const found = this.sql.exec<Stored>("SELECT * FROM row WHERE seq > ? ORDER BY seq LIMIT ?", since, PAGE + 1).toArray();
    const more = found.length > PAGE;
    const page = found.slice(0, PAGE);
    const rows = page.filter((row) => !known.has(row.seq)).map(unpack);
    for (const row of rows) corrected.delete(row.seq);
    return { now, seq: more ? page.at(-1)!.seq : last, rows: [...corrected.values(), ...rows], more, refused };
  }

  // Live

  /** Lets the other devices know there is something new. They ask for it themselves. */
  private tell(from: string): void {
    const word = JSON.stringify({ seq: this.last() });
    for (const socket of this.ctx.getWebSockets()) {
      if (this.ctx.getTags(socket)[0] !== from) socket.send(word);
    }
  }

  override async fetch(request: Request): Promise<Response> {
    const device = request.headers.get("x-device")!;
    if (!this.knows(device)) return new Response("removed", { status: 401 });
    const { 0: theirs, 1: ours } = new WebSocketPair();
    // One for each device, so a connection that was lost does not linger.
    for (const old of this.ctx.getWebSockets(device)) old.close(4000, "replaced");
    this.ctx.acceptWebSocket(ours, [device]);
    return new Response(null, { status: 101, webSocket: theirs });
  }

  override webSocketMessage(socket: WebSocket, message: string | ArrayBuffer): void {
    let ask: Ask & { re?: unknown };
    try {
      ask = JSON.parse(message as string);
    } catch {
      return socket.close(4002, "not JSON");
    }
    const answer = this.sync(this.ctx.getTags(socket)[0]!, ask);
    if (!answer) return socket.close(4001, "removed");
    socket.send(JSON.stringify({ re: ask.re, ...answer }));
  }

  override webSocketClose(socket: WebSocket, code: number): void {
    // 1005 and 1006 only say that there was no code, and cannot be sent.
    socket.close(code === 1005 || code === 1006 ? 1000 : code);
  }

  // Icons

  async putIcon(hash: string, png: ArrayBuffer): Promise<boolean> {
    if ((await sha256(png)) !== hash) return false;
    if ((this.sql.exec("SELECT count(*) AS n FROM icon").one().n as number) >= MOST_ICONS) return false;
    this.sql.exec("INSERT OR IGNORE INTO icon VALUES (?, ?)", hash, png);
    return true;
  }

  icon(hash: string): ArrayBuffer | null {
    const [found] = this.sql.exec<{ png: ArrayBuffer }>("SELECT png FROM icon WHERE hash = ?", hash).toArray();
    return found?.png ?? null;
  }
}

const text = (value: unknown): value is string => typeof value === "string";
