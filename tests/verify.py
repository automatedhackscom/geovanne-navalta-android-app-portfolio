from pathlib import Path
import hashlib,json,xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
manifest=json.loads((root/'manifest.json').read_text())
total=0
for app in manifest['projects']:
 d=root/'apps'/app['id']; m=json.loads((d/'source-integrity.json').read_text())
 assert (d/'app/src/main/AndroidManifest.xml').is_file()
 assert any((d/p).is_file() for p in ('settings.gradle','settings.gradle.kts'))
 assert any((d/p).is_file() for p in ('app/build.gradle','app/build.gradle.kts'))
 assert len(m['files']) == app['file_count']
 for f in m['files']:
  p=d/f['path']; assert p.resolve().is_relative_to(d.resolve())
  b=p.read_bytes();assert hashlib.sha256(b).hexdigest()==f['sha256'] and len(b)==f['bytes'],p
  if p.suffix=='.xml':ET.fromstring(b)
  total+=1
print(f'PASS: {len(manifest["projects"])} Android Studio projects; {total} archived files verified')
