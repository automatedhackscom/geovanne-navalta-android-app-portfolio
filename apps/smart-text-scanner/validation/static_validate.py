"""Static source and export validation. Run from Android project root."""
import pathlib,xml.etree.ElementTree as ET,zipfile,json,csv,re,hashlib
p=pathlib.Path('.').resolve()
report=[]
def check(label,condition):
    assert condition,label
    report.append('PASS: '+label)
xmlfiles=list((p/'app/src/main').rglob('*.xml'))
for f in xmlfiles: ET.parse(f)
check(f'All {len(xmlfiles)} Android XML source files well-formed',True)
layout=ET.parse(p/'app/src/main/res/layout/activity_main.xml')
ids={v.split('/')[-1] for e in layout.iter() for k,v in e.attrib.items() if k=='{http://schemas.android.com/apk/res/android}id'}
def camel(s):
    a=s.split('_');return a[0]+''.join(x.title() for x in a[1:])
bound={camel(s) for s in ids}|{'getRoot'}
main=(p/'app/src/main/java/com/geo/smarttextscanner/MainActivity.java').read_text()
uses=set(re.findall(r'\bui\.([A-Za-z][A-Za-z0-9]*)',main))
check('All ViewBinding references have matching layout IDs',uses<=bound)
check('Original package name and app version preserved/bumped','applicationId "com.geo.smarttextscanner"' in (p/'app/build.gradle').read_text() and 'versionName "1.1.0"' in (p/'app/build.gradle').read_text())
original=p.parent/'original/Geo_Smart_Text_Scanner'
if original.exists():
    for f in ['build.gradle','settings.gradle','gradle.properties','gradle/wrapper/gradle-wrapper.jar','gradle/wrapper/gradle-wrapper.properties','gradlew','gradlew.bat','app/src/test/java/com/geo/smarttextscanner/TextMergerTest.java','app/src/main/res/drawable/ic_app.xml']:
        check('Original unchanged: '+f,(p/f).read_bytes()==(original/f).read_bytes())
source_zips=list((p.parent/'chat_files').glob('*/*.zip'))
if source_zips:
    check('Source ZIP remains unchanged (SHA-256)',hashlib.sha256(source_zips[0].read_bytes()).hexdigest()=='8c95d8ad077ce18f07cf0aacb719e4ac2fcb55575d8eb1654d1a0ea4ff87caf5')
sample='Kamusta, mundo!\n日本語 & <test> 😀\n=1+1'
check('JSON opens and Unicode round-trips',json.loads((p/'validation/sample.json').read_text())['text']==sample)
with (p/'validation/sample.csv').open(newline='',encoding='utf-8') as f: rows=list(csv.reader(f))
check('CSV parser verifies 3 data rows and formula neutralization',len(rows)==4 and rows[3][1]=="'=1+1")
with zipfile.ZipFile(p/'validation/sample.docx') as z:
    check('DOCX ZIP CRCs valid',z.testzip() is None)
    for f in z.namelist(): ET.fromstring(z.read(f))
    doc=ET.fromstring(z.read('word/document.xml'))
    text='\n'.join(e.text or '' for e in doc.iter('{http://schemas.openxmlformats.org/wordprocessingml/2006/main}t'))
    check('DOCX XML namespaces and Unicode text round-trip',text==sample)
check('Feature matrix covers all 40 requested improvements',len(re.findall(r'^\| \d+ \|',(p/'docs/FEATURE_MATRIX.md').read_text(),re.M))==40)
check('No stale APK or local machine config at release packaging',not list(p.rglob('*.apk')) and not (p/'local.properties').exists())
output='\n'.join(report)+'\nTOTAL: '+str(len(report))+' static checks passed\n'
(p/'validation/static-validation.log').write_text(output)
print(output)
