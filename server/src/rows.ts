/** What devices send each other, and how two versions of the same thing become one. See ../README.md. */

export type Body = Record<string, unknown>;

/** A row as a device sends it. [body] is null when it was removed. */
export interface Sent {
  kind: string;
  id: string;
  /** When it was changed, by the server's clock. */
  at: number;
  body: Body | null;
  /** For the settings: the seq of the version this was made from, or 0. */
  was?: number;
}

/** A row as the server keeps it and hands it out. */
export interface Row {
  seq: number;
  kind: string;
  id: string;
  at: number;
  device: string;
  body: Body | null;
}

/** Why a row was not taken: it makes no sense, it is from the future, the settings changed in between, or it is another device's. */
export type Why = "bad" | "clock" | "changed" | "theirs";

/** How far ahead a device's clock may be. */
const AHEAD = 60_000;
const LONGEST_PASS = 24 * 3_600_000;
const LONGEST_REST = 4 * 3_600_000;
const LONGEST_SHUT = 24 * 3_600_000;
const LARGEST = 64 * 1024;
/** The settings hold every version of the last two days, which is a lot on a day of trying things out. */
const LARGEST_CONFIG = 1024 * 1024;

const time = (value: unknown): value is number => Number.isSafeInteger(value) && (value as number) >= 0;
const text = (value: unknown): value is string => typeof value === "string" && value.length > 0;
const past = (value: unknown, now: number) => time(value) && value <= now + AHEAD;

interface Kind {
  /** Whether [body] has what it needs. */
  good(body: Body, now: number): boolean;
  /** Whether it can be removed. History cannot, or removing it would give time back. */
  removable?: boolean;
  merge(old: Row, sent: Sent): { at: number; body: Body | null } | null;
}

const once: Kind["merge"] = () => null;
const latest: Kind["merge"] = (old, sent) => (sent.at > old.at ? sent : null);
const earliest = (a: unknown, b: unknown) => (time(a) && time(b) ? Math.min(a, b) : (a ?? b ?? null));

/** What ended stays ended, at the earliest end anyone saw. */
const ends: Kind["merge"] = (old, sent) => {
  const stop = earliest(old.body!.stop, sent.body!.stop);
  return stop === (old.body!.stop ?? null) ? null : { at: Math.max(old.at, sent.at), body: { ...old.body, stop } };
};

const ended = (body: Body, now: number) =>
  past(body.start, now) && (body.stop == null || (past(body.stop, now) && (body.stop as number) >= (body.start as number)));

/** Starts by now, and ends at a time that was decided at the start, [most] later at most. */
const planned = (body: Body, now: number, most: number) =>
  past(body.start, now) && time(body.stop) && body.stop >= (body.start as number) && body.stop <= (body.start as number) + most;

const KINDS: Record<string, Kind> = {
  /** Time an app was on screen. It only ever grows. */
  used: {
    good: (body, now) => text(body.app) && ended(body, now) && time(body.stop),
    merge(old, sent) {
      const start = Math.min(old.body!.start as number, sent.body!.start as number);
      const stop = Math.max(old.body!.stop as number, sent.body!.stop as number);
      if (start === old.body!.start && stop === old.body!.stop) return null;
      return { at: Math.max(old.at, sent.at), body: { ...old.body, start, stop } };
    },
  },
  session: { good: ended, merge: ends },
  run: { good: (body, now) => text(body.session) && ended(body, now), merge: ends },
  pass: { good: (body, now) => planned(body, now, LONGEST_PASS), merge: ends },
  /** A break after focus. */
  rest: { good: (body, now) => planned(body, now, LONGEST_REST), merge: ends },
  /** A group somebody closed for a while. It stays closed that long, so nothing changes it. */
  shut: { good: (body, now) => text(body.group) && planned(body, now, LONGEST_SHUT), merge: once },
  /** Something was closed. */
  stop: { good: (body, now) => text(body.app) && past(body.start, now), merge: once },
  /** A change to the settings, for the list of changes. */
  edit: { good: (body, now) => past(body.start, now) && text(body.before) && text(body.after), merge: once },
  task: { good: (body) => text(body.title), removable: true, merge: latest },
  /** An app that is on a device. Its id starts with the device's. */
  app: { good: (body) => text(body.name), removable: true, merge: latest },
  /** The settings now and from later on. One row, and [Sent.was] decides instead of the time. */
  config: { good: (body) => Array.isArray(body.list) && body.list.length > 0, merge: (_, sent) => sent },
};

/** Why [sent] cannot be taken, or null. */
export function refuse(sent: Sent, old: Row | null, device: string, now: number): Why | null {
  if (typeof sent !== "object" || sent === null) return "bad";
  const kind = Object.hasOwn(KINDS, sent.kind) ? KINDS[sent.kind]! : null;
  if (!kind || !text(sent.id) || sent.id.length > 300 || !time(sent.at)) return "bad";
  if (sent.at > now + AHEAD) return "clock";
  if (sent.body === null) {
    if (!kind.removable) return "bad";
  } else {
    if (typeof sent.body !== "object" || Array.isArray(sent.body) || JSON.stringify(sent.body).length > (sent.kind === "config" ? LARGEST_CONFIG : LARGEST)) return "bad";
    // The same row an hour from now would be fine, so say that it is the clock.
    if (!kind.good(sent.body, now)) return kind.good(sent.body, Number.MAX_SAFE_INTEGER - AHEAD) ? "clock" : "bad";
  }
  if (sent.kind === "app" && !sent.id.startsWith(device + ":")) return "theirs";
  if (sent.kind === "config" && (sent.id !== "config" || (sent.was ?? 0) !== (old?.seq ?? 0))) return sent.id === "config" ? "changed" : "bad";
  return null;
}

/** What to keep once [sent] arrives, or null when nothing changes. */
export function merge(old: Row | null, sent: Sent): { at: number; body: Body | null } | null {
  return old ? KINDS[sent.kind]!.merge(old, sent) : { at: sent.at, body: sent.body };
}
