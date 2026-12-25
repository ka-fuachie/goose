import qr from "./qr.txt";

/** Draws codes. Only a computer asks for it. */
export const drawing = () => new Response(qr, { headers: { "content-type": "text/javascript; charset=utf-8", "cache-control": "public, max-age=86400" } });

/** The digits of the Doto font, as in the apps. See licenses/Doto-OFL.txt. */
const DIGITS = {
  0: "00100 01010 10001 10001 10001 01010 00100", 1: "00100 01100 10100 00100 00100 00100 11111", 2: "01110 10001 00001 00110 01000 10000 11111",
  3: "11111 00001 00010 00110 00001 10001 01110", 4: "00010 00110 01010 10010 11111 00010 00010", 5: "11111 10000 10110 11001 00001 10001 01110",
  6: "00110 01000 10000 10110 11001 10001 01110", 7: "11111 00001 00010 00010 00100 01000 01000", 8: "01110 10001 10001 01110 10001 10001 01110",
  9: "01110 10001 10011 01101 00001 00010 01100", ":": "000 010 111 010 000 010 111 010",
};

/**
 * Three things in one, by what comes after the #, which browsers keep to themselves:
 * - #code, what a scanned code opens. A button passes it on to Goose.
 * - #key on a computer, which the owner gets after setting up the server. It asks for a code to let the first device in with.
 * - Nothing, for who just looks.
 */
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
  * { box-sizing: border-box }
  body { margin: 0; min-height: 100dvh; padding: 32px 24px; display: flex; flex-wrap: wrap; align-items: center; align-content: center; justify-content: center; gap: 40px 90px;
    color: #ede8de; font: 17px/1.5 system-ui, sans-serif; background: #11100e radial-gradient(120% 340px at 50% -60px, #2b2621, #11100e) no-repeat }
  main { flex: 0 1 400px; display: flex; flex-direction: column; gap: 18px }
  h1 { font: 400 clamp(40px, 5vw, 56px)/1.07 Georgia, serif; letter-spacing: -0.02em; margin: 0 }
  p { margin: 0; color: #a59d91 }
  a { margin-top: 12px; background: #ede8de; color: #11100e; border-radius: 16px; padding: 14px; text-align: center; text-decoration: none; font-weight: 500 }
  a:active, button:active { transform: scale(.98) }
  :focus-visible { outline: 2px solid #ede8de; outline-offset: 3px }
  small { font-size: 15px; color: #a59d91 }
  aside { display: flex; flex-direction: column; align-items: center; text-align: center }
  #picture { background: #fff; border-radius: 22px; padding: 22px }
  #picture svg { display: block; width: 212px; height: 212px }
  #letters { margin-top: 22px; font-size: 30px; line-height: 1.15; font-weight: 500; letter-spacing: .06em }
  #left { display: flex; align-items: center; gap: 12px; margin-top: 14px; font-size: 15px; color: #a59d91 }
  #left svg { height: 26px; overflow: visible; fill: #ede8de }
  .off { opacity: .12 }
  button { margin-top: 8px; min-height: 44px; padding: 0 12px; border: 0; background: none; color: #a59d91; font: 500 15px system-ui, sans-serif; cursor: pointer }
  [hidden] { display: none !important }
</style>
<main>
  <h1 id="title">Share your limits</h1>
  <p id="about">This is the server your devices share them through. On one that is in, open Devices and choose Add a device.</p>
  <a id="open" hidden>Open in Goose</a>
  <small id="mine" hidden>Only for your own devices. Whoever uses it shares your limits and sees your history and tasks.</small>
</main>
<aside hidden>
  <div id="picture"></div>
  <div id="letters"></div>
  <div id="left"><span>Works once, for</span><svg role="img"></svg></div>
  <button>New code</button>
</aside>
<script nonce="${nonce}">
  const find = (what) => document.querySelector(what), digits = ${JSON.stringify(DIGITS)};
  const given = new URLSearchParams(location.hash.slice(1)), key = given.get("key"), code = given.get("code");
  const hand = matchMedia("(pointer: coarse)").matches, mac = /Mac/.test(navigator.platform);
  const goose = (how, secret) => {
    find("#open").href = "goose://join?" + new URLSearchParams({ server: location.origin, [how]: secret });
    find("#open").hidden = false;
  };
  const tell = (title, about) => { find("#title").innerHTML = title; find("#about").textContent = about; };

  const dots = (text) => {
    let at = 0, cells = "";
    for (const letter of text) {
      const rows = digits[letter].split(" ");
      rows.forEach((row, y) => [...row].forEach((dot, x) => { if (dot === "1" || letter !== ":") cells += '<rect x="' + (at + x) + '" y="' + y + '" width=".86" height=".86" rx=".1"' + (dot === "1" ? "" : ' class="off"') + " />"; }));
      at += rows[0].length + 1;
    }
    const svg = find("#left svg");
    svg.setAttribute("viewBox", "0 0 " + (at - 1) + " 7");
    svg.setAttribute("aria-label", text);
    svg.innerHTML = cells;
  };

  let until = 0, counting;
  const show = (code) => {
    const picture = qrcode(0, "M");
    picture.addData(location.origin + "/join#code=" + code);
    picture.make();
    find("#picture").innerHTML = picture.createSvgTag({ scalable: true, margin: 0 });
    find("#letters").textContent = code.slice(0, 4) + "\\u00a0\\u00a0" + code.slice(4);
    find("aside").hidden = false;
    if (mac) goose("code", code);
  };
  let asking = false;
  const ask = async () => {
    if (asking) return;
    asking = true;
    try {
      const answer = await fetch("/code", { method: "POST", body: JSON.stringify({ key }) });
      if (answer.status === 403) {
        clearInterval(counting);
        find("#mine").hidden = true;
        return tell("That key does<br>not fit", "It may be from another server. Run scripts/server.sh again to get the right page.");
      }
      if (!answer.ok) throw answer.status;
      const made = await answer.json();
      // By how long it lasts, because the clock here can be off.
      until = performance.now() + 5 * 60_000;
      show(made.code);
    } catch { until = performance.now() + 5_000; }
    finally { asking = false; }
  };
  const count = () => {
    const left = Math.ceil((until - performance.now()) / 1000);
    if (left <= 0) return void ask();
    dots((left / 60 | 0) + ":" + String(left % 60).padStart(2, "0"));
  };

  if (key && !hand) {
    tell("Your server<br>is ready", "Add your first device. After that, each device can let in the next one.");
    find("#open").textContent = "Open in Goose on this Mac";
    find("#mine").hidden = false;
    find("button").onclick = ask;
    const draw = document.createElement("script");
    draw.nonce = "${nonce}";
    draw.src = "/qr.js";
    draw.onload = async () => { counting = setInterval(count, 500); count(); };
    document.body.append(draw);
  } else if (key || code) {
    goose(key ? "key" : "code", key || code);
    find("#about").textContent = "Goose has to be on this device already. It asks before it shares anything.";
  }
</script>
`,
    {
      headers: {
        "content-type": "text/html; charset=utf-8",
        "content-security-policy": `default-src 'none'; style-src 'nonce-${nonce}'; script-src 'nonce-${nonce}'; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
        "referrer-policy": "no-referrer",
        "cache-control": "no-store",
      },
    },
  );
};
