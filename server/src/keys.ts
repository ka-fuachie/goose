const bytes = (value: string) => new TextEncoder().encode(value);
const hex = (value: ArrayBuffer) => [...new Uint8Array(value)].map((b) => b.toString(16).padStart(2, "0")).join("");
const unhex = (value: string) => new Uint8Array((value.match(/../g) ?? []).map((b) => parseInt(b, 16)));

const signer = (key: string) => crypto.subtle.importKey("raw", bytes(key), { name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"]);

/** A device shows this with every request. It can be checked without waking anything up, so strangers cost nothing. */
export async function tokenFor(device: string, key: string): Promise<string> {
  return `${device}.${hex(await crypto.subtle.sign("HMAC", await signer(key), bytes("device " + device)))}`;
}

/** The device [token] was made for, or null when it was not made with [key]. */
export async function deviceOf(token: string, key: string): Promise<string | null> {
  const [, device, mark] = /^([0-9a-f-]{36})\.([0-9a-f]{64})$/.exec(token) ?? [];
  if (!device || !mark) return null;
  return (await crypto.subtle.verify("HMAC", await signer(key), unhex(mark), bytes("device " + device))) ? device : null;
}

/** Compares without giving away how much was right. */
export async function same(a: string, b: string): Promise<boolean> {
  const [x, y] = await Promise.all([a, b].map((value) => crypto.subtle.digest("SHA-256", bytes(value))));
  return crypto.subtle.timingSafeEqual(x!, y!);
}

export const sha256 = async (value: ArrayBuffer) => hex(await crypto.subtle.digest("SHA-256", value));

/** Without letters and digits that look alike. */
const LETTERS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

export function newCode(): string {
  let code = "";
  while (code.length < 8) {
    // 248 is 8 times 31, so every letter is as likely.
    for (const byte of crypto.getRandomValues(new Uint8Array(16))) if (byte < 248 && code.length < 8) code += LETTERS[byte % 31];
  }
  return code;
}
