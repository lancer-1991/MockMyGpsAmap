"""Prepare the pinned AMap SDK from Maven Central or the original offline cache."""
import hashlib
import io
import json
import pathlib
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
LOCK = json.loads((ROOT/'tools/amap-sdk.lock.json').read_text(encoding='utf-8'))

def prepare_maven(folder):
    folder.mkdir(parents=True, exist_ok=True)
    jar = folder / LOCK['jar']
    if not jar.is_file():
        with urllib.request.urlopen(LOCK['maven_url'], timeout=60) as response:
            data = response.read()
        if hashlib.sha256(data).hexdigest() != LOCK['maven_sha256']:
            raise RuntimeError('AMap Maven download failed SHA-256 verification')
        jar.write_bytes(data)
    elif hashlib.sha256(jar.read_bytes()).hexdigest() != LOCK['maven_sha256']:
        raise RuntimeError('Invalid cached AMap JAR. Remove the file and retry: ' + str(jar))

    # The Maven JAR embeds both ARM variants alongside the Java classes and assets.
    with zipfile.ZipFile(jar) as sdk:
        for abi in LOCK['abis']:
            native = folder / abi
            native.mkdir(exist_ok=True)
            for name in sdk.namelist():
                entry = pathlib.PurePosixPath(name)
                if entry.parent.as_posix() == 'lib/' + abi and entry.suffix == '.so':
                    (native / entry.name).write_bytes(sdk.read(name))
    return folder, LOCK

def prepare():
    folder = ROOT/'.toolchain/amap'
    archive = folder/LOCK['archive']
    if not archive.is_file() or hashlib.sha256(archive.read_bytes()).hexdigest() != LOCK['sha256']:
        return prepare_maven(folder / 'maven' / LOCK['maven_sha256'][:12])
    target = folder/'sdk'
    if not (target/LOCK['jar']).exists():
        with zipfile.ZipFile(archive) as outer:
            data = outer.read(LOCK['nested_archive'])
        target.mkdir(parents=True,exist_ok=True)
        with zipfile.ZipFile(io.BytesIO(data)) as sdk:
            for item in sdk.infolist():
                if not (target/item.filename).resolve().is_relative_to(target.resolve()):
                    raise RuntimeError('Unsafe SDK archive entry')
            sdk.extractall(target)
    return target, LOCK

if __name__=='__main__':
    sdk, lock = prepare()
    print('AMap map SDK '+lock['map_version']+' ready: '+str(sdk))
