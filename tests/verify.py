from pathlib import Path
import json,hashlib,xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
m=json.loads((root/'manifest.json').read_text())
count=0
for rec in m['projects']:
 p=root/'apps'/rec['id']; q=json.loads((p/'manifest.json').read_text())
 assert len(q['files'])==rec['file_count']
 actual={x.relative_to(p).as_posix() for x in (p/'source').rglob('*') if x.is_file()}
 assert actual=={f['path'] for f in q['files']}
 for f in q['files']:
  path=p/f['path']; assert path.resolve().is_relative_to(p.resolve())
  b=path.read_bytes();assert len(b)==f['bytes'] and hashlib.sha256(b).hexdigest()==f['sha256']
  if path.suffix=='.xml':ET.fromstring(b)
  count+=1
print(f'PASS: {len(m["projects"])} project manifests, {count} file hashes and XML syntax')
