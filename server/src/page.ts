import qr from "./qr.txt";

/** Draws codes. Only a computer asks for it. */
export const drawing = () => new Response(qr, { headers: { "content-type": "text/javascript; charset=utf-8", "cache-control": "public, max-age=86400" } });

/** What a scanned code opens. On a computer it shows that code, for the phone. The key is after the #, which browsers keep to themselves, so it never reaches the server or its logs. */
export const page = () => {
  const nonce = crypto.randomUUID();
  return new Response(
    `<!doctype html>
<html lang="en">
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="color-scheme" content="dark">
<title>Goose</title>
<style nonce="${nonce}">
  body { margin: 0; min-height: 100dvh; box-sizing: border-box; padding: 24px; display: flex; flex-direction: column; justify-content: center; gap: 28px;
    max-width: 420px; margin-inline: auto; background: #11100e; color: #ede8de; font: 17px/1.5 system-ui, sans-serif }
  h1 { font: 400 40px/1.07 Georgia, serif; letter-spacing: -0.02em; margin: 0 }
  p { margin: 0; color: #a59d91 }
  a { background: #ede8de; color: #11100e; border-radius: 16px; padding: 15px; text-align: center; text-decoration: none; font-weight: 500 }
  #code { background: #fff; border-radius: 20px; padding: 20px }
  #code svg { display: block; width: 100%; height: auto }
  [hidden] { display: none }
</style>
<h1>Share your limits</h1>
<p id="about">This is the server your devices share them through. Open the link you were given to add one.</p>
<div id="code" hidden></div>
<a id="open" hidden>Open in Goose</a>
<script nonce="${nonce}">
  const given = new URLSearchParams(location.hash.slice(1));
  const how = ["key", "code"].find((name) => given.get(name));
  if (how) {
    const open = document.getElementById("open");
    open.href = "goose://join?" + new URLSearchParams({ server: location.origin, [how]: given.get(how) });
    const say = (text) => { document.getElementById("about").textContent = text; };
    if (matchMedia("(pointer: coarse)").matches) {
      open.hidden = false;
      say("Goose has to be on this device already.");
    } else {
      const draw = document.createElement("script");
      draw.nonce = "${nonce}";
      draw.src = "/qr.js";
      draw.onload = () => {
        const code = qrcode(0, "M");
        code.addData(location.href);
        code.make();
        const box = document.getElementById("code");
        box.innerHTML = code.createSvgTag({ scalable: true, margin: 0 });
        box.hidden = false;
        say("Scan this with your phone. Do not show it to anyone else, because it lets a device in.");
      };
      document.body.append(draw);
    }
  }
</script>
`,
    {
      headers: {
        "content-type": "text/html; charset=utf-8",
        "content-security-policy": `default-src 'none'; style-src 'nonce-${nonce}'; script-src 'nonce-${nonce}'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
        "referrer-policy": "no-referrer",
        "cache-control": "no-store",
      },
    },
  );
};
