/** What a scanned code opens. The key is after the #, which browsers keep to themselves, so it never reaches the server or its logs. */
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
  [hidden] { display: none }
</style>
<h1>Share your limits</h1>
<p id="about">This is the server your devices share them through. Open the link you were given to add one.</p>
<a id="open" hidden>Open in Goose</a>
<script nonce="${nonce}">
  const given = new URLSearchParams(location.hash.slice(1));
  const how = ["key", "code"].find((name) => given.get(name));
  if (how) {
    const open = document.getElementById("open");
    open.href = "goose://join?" + new URLSearchParams({ server: location.origin, [how]: given.get(how) });
    open.hidden = false;
    document.getElementById("about").textContent = "Goose has to be on this device already.";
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
