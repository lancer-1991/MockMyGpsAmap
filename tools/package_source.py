"""Export the corresponding source with licenses, excluding private configuration and diagnostics."""
import argparse
import hashlib
import json
import pathlib
import shutil
import zipfile

ROOT=pathlib.Path(__file__).resolve().parents[1]
EXCLUDED={'.local','.dependencies','.toolchain','build','output','.git','node_modules','__pycache__'}

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--desktop',action='store_true')
    args=parser.parse_args()
    info=json.loads((ROOT/'output/build-info.json').read_text(encoding='utf-8-sig'))
    version=info['version']
    apk=ROOT/'output'/('Mock-my-GPS-AMap-'+version+'.apk')
    if hashlib.sha256(apk.read_bytes()).hexdigest()!=info['sha256']:raise RuntimeError('Build digest mismatch')
    secret_path=ROOT/'.local/amap-key.txt'
    secret=secret_path.read_bytes().strip().lower() if secret_path.exists() else b''
    files=[p for p in ROOT.rglob('*') if p.is_file() and not (set(p.relative_to(ROOT).parts)&EXCLUDED)
           and p.name not in {'TEST-RESULTS.md', 'amap-key.txt', '.env'}
           and not p.name.startswith('.env.')
           and p.suffix.lower() not in {'.jks','.keystore','.p12','.pem','.key','.pyc','.apk','.aab','.idsig','.log','.jsonl'}]
    archive=ROOT/'output'/('Mock-my-GPS-AMap-'+version+'-source.zip')
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for file in files:
            data=file.read_bytes()
            if secret and secret in data.lower():raise RuntimeError('Private key found in source inputs')
            z.writestr('MockMyGpsAmap/'+file.relative_to(ROOT).as_posix(),data)
    with zipfile.ZipFile(archive) as z:
        if z.testzip():raise RuntimeError('Source archive integrity failed')
        for required in ['LICENSE.txt','README.md','README-AMap.md','README-UPSTREAM.md','tools/build_amap.py','tools/package_source.py']:
            if 'MockMyGpsAmap/'+required not in z.namelist():raise RuntimeError('Missing corresponding source component')
        for item in z.namelist():
            if set(pathlib.PurePosixPath(item).parts)&EXCLUDED:raise RuntimeError('Private directory in source archive')
            if secret and secret in z.read(item).lower():raise RuntimeError('Private key in source archive')
    if args.desktop:
        desktop=pathlib.Path.home()/'Desktop'
        for file,suffix in [(apk,'.apk'),(archive,'-source.zip')]:
            target=desktop/('Mock-my-GPS-AMap-'+version+suffix)
            if target.exists() and target.read_bytes()!=file.read_bytes():raise RuntimeError('Different desktop file exists: '+str(target))
            if not target.exists():shutil.copy2(file,target)
    print(json.dumps({'source_archive':str(archive),'source_files':len(files),'private_key_excluded':True},ensure_ascii=True))

if __name__=='__main__':main()
