"""Fetch an isolated Android build toolchain; do not change machine settings."""
import concurrent.futures
import hashlib
import pathlib
import time
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
CACHE = ROOT / '.toolchain'
PACKAGES = [
    ('jdk', 'https://download.java.net/java/GA/jdk17.0.2/dfd4a8d0985749f896bed50d7138ee7f/8/GPL/openjdk-17.0.2_windows-x64_bin.zip', 'sha256', 'b2208206bda47f2e0c971a39e057a5ec32c40b503d71e486790cb728d926b615'),
    ('platform', 'https://dl.google.com/android/repository/platform-35_r02.zip', 'sha1', '0bb560a90a7a2cbd0dd8348224d518b638fe7949'),
    ('build-tools', 'https://dl.google.com/android/repository/build-tools_r35_windows.zip', 'sha1', 'af059bb67cf7786f45ee0db85e2d24985df1b4b6'),
    ('platform-tools', 'https://dl.google.com/android/repository/platform-tools_r37.0.1-win.zip', 'sha1', 'e03e78b1d80b396f1c3358e31251cb31740e1110'),
]

def fetch(package):
    name, url, algorithm, expected = package
    folder = CACHE / name
    if (folder / '.verified').exists():
        print(name + ': ready', flush=True)
        return
    archive = CACHE / (name + '.zip')
    if not archive.exists():
        partial = archive.with_suffix('.part')
        size, last = 0, time.monotonic()
        with urllib.request.urlopen(url, timeout=60) as response, partial.open('wb') as stream:
            while block := response.read(1024 * 1024):
                stream.write(block)
                size += len(block)
                if time.monotonic() - last > 5:
                    print(f'{name}: {size // 1048576} MiB downloaded', flush=True)
                    last = time.monotonic()
        partial.replace(archive)
    digest = hashlib.new(algorithm, archive.read_bytes()).hexdigest()
    if digest != expected:
        raise RuntimeError(f'{name}: checksum mismatch; remove {archive} before retrying')
    folder.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive) as bundle:
        for item in bundle.infolist():
            target = (folder / item.filename).resolve()
            if not target.is_relative_to(folder.resolve()):
                raise RuntimeError('Unsafe archive entry')
        bundle.extractall(folder)
    (folder / '.verified').write_text(digest)
    print(name + ': verified and extracted', flush=True)

if __name__ == '__main__':
    CACHE.mkdir(parents=True, exist_ok=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        list(pool.map(fetch, PACKAGES))
