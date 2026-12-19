"""Bundle the latest published Alloy viewer with Malatium's local transport."""
from hashlib import sha256
import json
from pathlib import Path
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile

BUILD = Path('build')
LATEST = 'https://api.github.com/repos/sidprasad/copeanddrag/releases/latest'
D3 = 'https://d3js.org/d3.v4.min.js'
D3_SHA256 = '8585db4092b8a9d26201e0d58e343d1b40fa034c4b9c343878923d7649bb1699'


def download(url):
    return subprocess.check_output(['curl', '-fsSL', '--retry', '2', url])


def checked_file(name, url, digest):
    path = BUILD / name
    if '--ui' not in sys.argv and path.is_file():
        if sha256(path.read_bytes()).hexdigest() == digest:
            return path
    data = download(url)
    if sha256(data).hexdigest() != digest:
        sys.exit(f'Invalid SHA-256 checksum for {name}')
    path.write_bytes(data)
    return path


release = json.loads(download(LATEST))
print('Cope and Drag', release['tag_name'], flush=True)
asset = next((a for a in release['assets'] if a['name'] == 'sterling-alloy.zip'), None)
digest = asset.get('digest') if asset else None
if not digest or not digest.startswith('sha256:'):
    sys.exit('Latest Cope and Drag release lacks sterling-alloy.zip or its SHA-256 checksum')
bundle = checked_file(asset['name'], asset['browser_download_url'], digest.removeprefix('sha256:'))
d3 = checked_file('d3.v4.min.js', D3, D3_SHA256)

with TemporaryDirectory(dir=BUILD) as temp:
    web = Path(temp) / 'web'
    with ZipFile(bundle) as archive:
        archive.extractall(web)
    version = json.loads((web / 'version.json').read_text())
    if version['build'] != 'alloy' or version['version'] != release['tag_name'].removeprefix('v'):
        sys.exit('Cope and Drag bundle does not match the latest Alloy release')

    index = web / 'index.html'
    html = index.read_text()
    # Fail before packaging if the upstream app no longer uses the endpoint we adapt.
    main = (web / 'main.bundle.js').read_text()
    if '<head>' not in html or D3 not in html or 'ws://localhost:4000/alloy' not in main:
        sys.exit('Cope and Drag entry point changed. Check the Malatium adapter.')
    shutil.copy(d3, web)
    shutil.copy('ui/AlloyConnection.js', web)
    adapter = '<title>Malatium</title><script src="AlloyConnection.js"></script>'
    index.write_text(html.replace('<head>', '<head>' + adapter, 1).replace(D3, d3.name))

    if (BUILD / 'web').exists():
        shutil.rmtree(BUILD / 'web')
    web.rename(BUILD / 'web')
