#!/usr/bin/env python3
"""Static project checks and SQLite migration fixture. No Android runtime is simulated."""
from pathlib import Path
import sqlite3, re, ast, xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
java=root/'app/src/main/java/com/geo/countdown'
manifest=ET.parse(root/'app/src/main/AndroidManifest.xml')
ns='{http://schemas.android.com/apk/res/android}'
permissions={x.get(ns+'name') for x in manifest.findall('uses-permission')}
assert 'android.permission.INTERNET' not in permissions
assert {'android.permission.CAMERA','android.permission.SYSTEM_ALERT_WINDOW','android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION','android.permission.FOREGROUND_SERVICE_CAMERA'}<=permissions
print('PASS offline manifest and capture permissions')
services=manifest.findall('./application/service')
assert len(services)==2 and all(x.get(ns+'exported')=='false' for x in services)
assert any(x.get(ns+'foregroundServiceType')=='camera|mediaProjection' for x in services)
print('PASS separate non-exported timer and capture foreground services')
text='\n'.join(p.read_text() for p in java.glob('*.java'))
assert 'SheetsSync' not in text and 'SheetsWorker' not in text and 'com.google.android.gms' not in text
assert '"Task name' not in text and '"Task details' not in text
assert 'versionName \'2.1.0\'' in (root/'app/build.gradle').read_text()
print('PASS removed task forms and cloud integration; bumped release')
store=(java/'TaskStore.java').read_text()
def sql(prefix):
    m=re.search(r'db\.execSQL\(\s*("'+prefix+r'.*?)\);',store,re.S)
    assert m,prefix
    return ''.join(ast.literal_eval(x) for x in re.findall(r'"(?:[^"\\]|\\.)*"',m[1]))
db=sqlite3.connect(':memory:')
db.execute(sql('CREATE TABLE tasks'))
db.execute("INSERT INTO tasks VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",('old','Legacy name','Legacy details','50000','PAUSED','49999000','0','0',1,1,10,20,0,0,2,1))
before=db.execute('SELECT * FROM tasks').fetchall()
# v1 -> v2 adds the event table and index without dropping old rows.
db.execute(sql('CREATE TABLE events'));db.execute(sql('CREATE INDEX session_events'))
assert db.execute('SELECT * FROM tasks').fetchall()==before
db.execute("INSERT INTO events (id,session_id,kind,wall,remaining,screen_status,camera_status) VALUES (?,?,?,?,?,?,?)",('event','old','PAUSE',100,'49999000','QUEUED','OFF'))
assert db.execute("SELECT screen_path,camera_path,screen_time,camera_time FROM events").fetchone()==('','',0,0)
db.execute("UPDATE events SET screen_status='INTERRUPTED' WHERE screen_status IN ('QUEUED','CAPTURING')")
assert db.execute('SELECT screen_status,camera_status FROM events').fetchone()==('INTERRUPTED','OFF')
print('PASS SQLite schema migration preserves legacy task and active timer; event defaults/recovery')
for p in (root/'app/src/main/res').rglob('*.xml'):ET.parse(p)
print('PASS resource XML parse')
