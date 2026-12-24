#!/bin/bash
# mac/crash.sh: says where Goose stopped, from the latest report macOS wrote about it.
last=$(ls -t ~/Library/Logs/DiagnosticReports/Goose*.ips 2>/dev/null | head -1)
[ -n "$last" ] || { echo "No report"; exit; }
python3 - "$last" <<'P'
import json, sys
text = open(sys.argv[1]).read().split("\n", 1)[1]
report = json.loads(text)
print(report["exception"], report.get("asi"), report.get("termination"))
images = report["usedImages"]
for thread in report["threads"]:
    if thread.get("triggered"):
        for frame in thread["frames"][:25]: print("  ", images[frame["imageIndex"]].get("name"), frame.get("symbol"), frame.get("symbolLocation"))
P
