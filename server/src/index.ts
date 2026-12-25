import type { Ask } from "./home";
import { deviceOf, same, tokenFor } from "./keys";
import { drawing, page } from "./page";

export { Home } from "./home";

const LARGEST_ASK = 2 * 1024 * 1024;
const LARGEST_ICON = 64 * 1024;
const PNG = [0x89, 0x50, 0x4e, 0x47];

/**
 * How a device talks to this server is a number, which it sends along as Goose-Speaks. It goes up when a device that does not
 * know about a change would get something wrong. Devices from before there was a number speak 1. An older one than this is told
 * so, and has to be updated first.
 */
const OLDEST = 1;

const no = (status: number, error: string) => Response.json({ error }, { status });

async function read(request: Request): Promise<Record<string, unknown> | null> {
  if (Number(request.headers.get("content-length") ?? 0) > LARGEST_ASK) return null;
  const body = await request.text();
  if (body.length > LARGEST_ASK) return null;
  try {
    const value: unknown = JSON.parse(body);
    return typeof value === "object" && value !== null && !Array.isArray(value) ? (value as Record<string, unknown>) : null;
  } catch {
    return null;
  }
}

export default {
  async fetch(request, env): Promise<Response> {
    if ((env.KEY ?? "").length < 32) return no(500, "no key yet");
    const { pathname } = new URL(request.url);
    const [, place, id] = pathname.split("/");
    const doing = `${request.method} /${place}`;
    const home = env.HOME.getByName("home");

    if (doing === "GET /" || doing === "GET /join") return page();
    if (doing === "GET /qr.js") return drawing();
    // From here on it is about a device. DELETE is let through, so an old one can still leave.
    const speaks = Number(request.headers.get("goose-speaks") ?? 1);
    if (request.method !== "DELETE" && speaks < Number(env.OLDEST ?? OLDEST)) return no(426, "too old");
    if (doing === "POST /join") {
      const ask = await read(request);
      const { name, kind, key, code } = ask ?? {};
      if (typeof name !== "string" || !name.trim() || name.length > 60 || (kind !== "phone" && kind !== "mac")) return no(400, "name and kind, please");
      let device: string | null = null;
      if (typeof key === "string") device = (await same(key, env.KEY)) ? await home.join(name.trim(), kind) : null;
      else if (typeof code === "string") device = await home.joinWith(code.toUpperCase().replace(/[^A-Z0-9]/g, ""), name.trim(), kind);
      return device ? Response.json({ device, token: await tokenFor(device, env.KEY) }) : no(403, "that did not work");
    }

    // The owner, on the page of a new server.
    if (doing === "POST /code" && !request.headers.has("authorization")) {
      const key = (await read(request))?.key;
      return typeof key === "string" && (await same(key, env.KEY)) ? Response.json(await home.makeCode()) : no(403, "that did not work");
    }

    const token = request.headers.get("authorization")?.replace(/^Bearer /, "") ?? "";
    const device = await deviceOf(token, env.KEY);
    if (!device) return no(401, "who is this");

    if (doing === "POST /sync") {
      const ask = await read(request);
      if (!ask || (ask.rows !== undefined && !Array.isArray(ask.rows))) return no(400, "not a sync");
      const answer = await home.sync(device, ask as unknown as Ask);
      return answer ? Response.json(answer) : no(401, "removed");
    }
    if (doing === "GET /live") {
      if (request.headers.get("upgrade") !== "websocket") return no(400, "a websocket, please");
      return home.fetch(new Request(request, { headers: { upgrade: "websocket", "x-device": device } }));
    }

    if (!(await home.knows(device))) return no(401, "removed");
    switch (doing) {
      case "POST /code":
        return Response.json(await home.makeCode());
      case "GET /devices":
        return Response.json({ you: device, devices: await home.devices() });
      case "DELETE /devices":
        if (!id) return no(400, "which one");
        await home.leave(id);
        return new Response(null, { status: 204 });
      case "PUT /icons": {
        if (Number(request.headers.get("content-length") ?? 0) > LARGEST_ICON) return no(413, "too large");
        const png = await request.arrayBuffer();
        if (png.byteLength > LARGEST_ICON) return no(413, "too large");
        const start = new Uint8Array(png.slice(0, 4));
        if (!id || !PNG.every((byte, i) => start[i] === byte)) return no(400, "not a PNG");
        return (await home.putIcon(id, png)) ? new Response(null, { status: 204 }) : no(400, "not that icon");
      }
      case "GET /icons": {
        const png = id ? await home.icon(id) : null;
        if (!png) return no(404, "no such icon");
        return new Response(png, { headers: { "content-type": "image/png", "cache-control": "private, max-age=31536000, immutable" } });
      }
    }
    return no(404, "nothing here");
  },
} satisfies ExportedHandler<Env>;
