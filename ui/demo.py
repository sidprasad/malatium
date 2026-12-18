"""Make an offline replay from real replies for each pin choice in placement.als."""
from base64 import b64encode
import json
from pathlib import Path
import re
import subprocess
from zipfile import ZipFile

jar = Path("dist/Malatium.jar")
model = Path("examples/placement.als").resolve()
def click(pins, previous):
    return {"type": "click", "payload": {"onClick": "near-miss",
            "context": {"keep":pins, "previous":previous}}}
calls = [{"type":"meta"}, {"type":"data"}]
for mask in range(8):
    pins = [i for i in range(3) if mask & (1 << i)]
    calls.append(click(pins, []))
    # Only "some copies" may be pinned if both corrections are to remain.
    if 0 not in pins and 2 not in pins:
        calls.append(click(pins, [[2]]))
proc = subprocess.run(["java", "-Dorg.slf4j.simpleLogger.defaultLogLevel=warn",
                       "-cp", str(jar), "org.alloytools.counterfactual.Explore",
                       str(model), "0", "--stdio"],
                      input="".join(json.dumps(c)+"\n" for c in calls),
                      capture_output=True, text=True, check=True)
answers = [json.loads(line) for line in proc.stdout.splitlines()]
assert len(answers) == len(calls)
assert answers[2]["payload"]["enter"][0]["nearMiss"]["previous"] == [[2]]
assert answers[3]["payload"]["enter"][0]["nearMiss"]["previous"] == [[2], [0]]
for reply in answers[1:]:
    reply["payload"]["enter"][0]["evaluator"] = False
answers[0]["payload"].pop("evaluator", None)
answers[0]["payload"]["name"] = "Malatium · Offline storage example"
lookup = {}
for call, reply in zip(calls[2:], answers[2:]):
    ctx = call["payload"]["context"]
    key = json.dumps([ctx["keep"], ctx["previous"]], separators=(",", ":"))
    lookup[key] = reply
payload = [answers[0], answers[1], lookup]
data = json.dumps(payload).replace(str(model.parent) + "/", "").replace("<", r"\u003c")
replay = """
// These replies were computed by Alloy for placement.als. No server is required.
(() => {
  const answers = ANSWERS;
  let serial = 1;
  window.alloyDemo = msg => {
    if (msg.type === 'meta') return answers[0];
    if (msg.type === 'data') return answers[1];
    const {keep, previous} = msg.payload.context;
    const choice = JSON.stringify([[...keep].sort(), previous]);
    const result = JSON.parse(JSON.stringify(answers[2][choice]));
    result.payload.enter[0].id = String(++serial);
    return result;
  };
})();
""".replace("ANSWERS", data)

with ZipFile(jar) as z:
    def resource(name):
        return z.read("web/"+name.removeprefix("./")).decode()
    def font(m):
        name=m.group(1)
        return '"data:font/'+name.split('.')[-1]+';base64,'+b64encode(z.read("web/"+name)).decode()+'"'
    styles = resource('vendor/react-component-integration.css')
    files = re.findall(r'<script [^>]*src="([^"]+)"', resource("index.html"))
    scripts = [replay]
    for name in files:
        js = resource(name)
        js = re.sub(r'\b\w+\.p\+"([a-f0-9]+\.(?:woff2?|ttf))"', font, js)
        assert "</script" not in js.lower()
        scripts.append(js)
    notices = "\n".join(z.read(f).decode() for f in z.namelist() if f.startswith("web/") and f.endswith(("LICENSE.txt", "NOTICE.txt")))
html = """<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Malatium · Cope and Drag</title>
<style>""" + styles + """</style></head><body><div id="root"></div>"""
html += "\n".join("<script>"+s+"\n</script>" for s in scripts)
html += "\n<!--\n" + notices.replace("-->", "-- >") + "\n--></body></html>"
Path("dist/storage-demo.html").write_text(html)

