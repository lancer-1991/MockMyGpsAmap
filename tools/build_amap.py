"""Build the local AOSP/SAF edition with AMap using the isolated Android toolchain."""
import datetime
import hashlib
import json
import os
import pathlib
import re
import subprocess
import sys
import zipfile
import xml.etree.ElementTree as ET
import bootstrap_amap

ROOT = pathlib.Path(__file__).resolve().parents[1]
SHARED = ROOT.parent / 'LocationLab'
RUNTIME = ROOT if (ROOT/'.toolchain/platform/android-35/android.jar').exists() else SHARED
TOOLS = RUNTIME/'.toolchain/build-tools/android-15'
JAVA = RUNTIME/'.toolchain/jdk/jdk-17.0.2/bin'
ANDROID = RUNTIME/'.toolchain/platform/android-35/android.jar'
MODULE = ROOT/'android-studio-project/Mock-my-GPS'
MAIN = MODULE/'src/main'
BACKEND = ROOT/'android-studio-project/libs/Mock-my-GPS-UnifiedNlp-Backend-artifacts/src/main'
BUILD = ROOT/'build'/datetime.datetime.now().strftime('amap-%Y%m%d-%H%M%S-%f')
OUT = ROOT/'output'
VERSION = '2.5.3-amap.3'
VERSION_CODE = '2050322'
PACKAGE = 'com.locationlab.fixedpoint'
NAMESPACE = 'com.github.warren_bank.mock_location'
NS = '{http://schemas.android.com/apk/res/android}'
sys.stdout.reconfigure(encoding='utf-8', errors='replace')

def run(*args):
    args = list(map(str,args))
    result = subprocess.run(args,cwd=ROOT,capture_output=True)
    output = (result.stdout+result.stderr).decode('utf-8','replace')
    if result.returncode:
        raise RuntimeError(pathlib.Path(args[0]).name+' failed:\n'+output)
    if output.strip(): print(output.strip(),flush=True)
    return output

def add_archive(archive,source):
    with zipfile.ZipFile(source) as z:
        for entry in z.infolist():
            if not entry.is_dir():
                rebuilt = zipfile.ZipInfo(entry.filename,entry.date_time)
                rebuilt.compress_type = entry.compress_type
                rebuilt.external_attr = entry.external_attr
                archive.writestr(rebuilt,z.read(entry))

def main():
    for folder in [BUILD,OUT,BUILD/'generated',BUILD/'classes',BUILD/'dex',BUILD/'test-classes',BUILD/'sdk-assets']:
        folder.mkdir(parents=True,exist_ok=True)
    for required in [JAVA/'javac.exe',TOOLS/'aapt2.exe',TOOLS/'aidl.exe',ANDROID]:
        if not required.exists(): raise RuntimeError('Run python tools/bootstrap.py first: '+str(required))
    bootstrap_amap.ROOT = RUNTIME
    sdk,lock = bootstrap_amap.prepare()
    sdk_jar = sdk/lock['jar']
    gson = ROOT/'.dependencies/gson-2.8.6.jar'
    if not gson.exists() or hashlib.sha256(gson.read_bytes()).hexdigest()!='c8fb4839054d280b3033f800d1f5a97de2f028eb8ba2eb458ad287e536f3f25f':
        raise RuntimeError('Get the official gson-2.8.6.jar from Maven Central into .dependencies/; see README.md')
    key=(ROOT/'.local/amap-key.txt').read_text(encoding='ascii').strip()
    if not re.fullmatch('[0-9a-fA-F]{32}',key): raise RuntimeError('Invalid local AMap key format')
    with zipfile.ZipFile(sdk_jar) as z:
        for item in z.infolist():
            if item.filename.startswith('assets/') and not item.is_dir():
                target=(BUILD/'sdk-assets'/item.filename[7:]).resolve()
                if not target.is_relative_to((BUILD/'sdk-assets').resolve()): raise RuntimeError('Unsafe SDK asset path')
                target.parent.mkdir(parents=True,exist_ok=True)
                target.write_bytes(z.read(item))
    ET.register_namespace('android',NS[1:-1])
    manifest=ET.parse(MAIN/'AndroidManifest.xml')
    root=manifest.getroot()
    root.set('package',PACKAGE)
    app=root.find('application')
    app.set(NS+'label','模拟我的GPS·高德版')
    app.set(NS+'hardwareAccelerated','true')
    app.set(NS+'extractNativeLibs','true')
    for node in app:
        if node.get(NS+'name','').startswith('.'):
            node.set(NS+'name',NAMESPACE+node.get(NS+'name'))
        if node.tag=='activity' and node.get(NS+'label'):
            node.set(NS+'label','模拟我的GPS·高德版')
        if node.tag=='activity' and node.get(NS+'name')==NAMESPACE+'.ui.MainActivity':
            node.set(NS+'windowSoftInputMode','stateAlwaysHidden|adjustResize')
    for permission in ['INTERNET','ACCESS_NETWORK_STATE','ACCESS_WIFI_STATE','WAKE_LOCK']:
        ET.SubElement(root,'uses-permission',{NS+'name':'android.permission.'+permission})
    ET.SubElement(root,'uses-feature',{NS+'glEsVersion':'0x00020000',NS+'required':'true'})
    ET.SubElement(app,'meta-data',{NS+'name':'com.amap.api.v2.apikey',NS+'value':key})
    ET.SubElement(app,'activity',{NS+'name':PACKAGE+'.MapPickerActivity',NS+'exported':'false',
        NS+'theme':'@android:style/Theme.Material.Light.NoActionBar'})
    manifest.write(BUILD/'AndroidManifest.xml',encoding='utf-8',xml_declaration=True)
    resources=[]
    for index,source in enumerate([MAIN/'res',MODULE/'src/withAllLanguageTranslations/res']):
        archive=BUILD/('resources-'+str(index)+'.zip')
        run(TOOLS/'aapt2.exe','compile','--dir',source,'-o',archive)
        resources.extend(['-R',archive])
    run(TOOLS/'aapt2.exe','link','-o',BUILD/'resources.apk','--manifest',BUILD/'AndroidManifest.xml',
        '-I',ANDROID,'--java',BUILD/'generated','--custom-package',NAMESPACE,
        '--min-sdk-version','31','--target-sdk-version','35','--version-code',VERSION_CODE,
        '--version-name',VERSION,*resources,'-A',BUILD/'sdk-assets','--auto-add-overlay')
    aidl=BACKEND/'aidl/com/github/warren_bank/mock_location/service/microg_nlp_backend/ILocationService.aidl'
    run(TOOLS/'aidl.exe','-I'+str(BACKEND/'aidl'),'-p'+str(RUNTIME/'.toolchain/platform/android-35/framework.aidl'),
        '-o'+str(BUILD/'generated'),aidl)
    config=BUILD/'generated/com/github/warren_bank/mock_location/BuildConfig.java'
    config.write_text('package '+NAMESPACE+'; public final class BuildConfig { public static final boolean ENABLE_BACKUP_RESTORE=true; public static final boolean DEBUG=false; }',encoding='utf-8')
    source_roots=[MAIN/'java',MODULE/'src/withAospLocationProviders/java',MODULE/'src/withBackupRestoreSAF/java',BACKEND/'java',BUILD/'generated']
    sources=[p for folder in source_roots for p in sorted(folder.rglob('*.java'))]
    argfile=BUILD/'sources.txt'
    argfile.write_text('\n'.join('"'+p.as_posix()+'"' for p in sources),encoding='utf-8')
    run(JAVA/'javac.exe','-J-Dfile.encoding=UTF-8','-encoding','UTF-8','--release','8','-classpath',
        os.pathsep.join(map(str,[ANDROID,sdk_jar,gson])),'-d',BUILD/'classes','@'+str(argfile))
    with zipfile.ZipFile(BUILD/'classes.jar','w',zipfile.ZIP_DEFLATED) as z:
        for file in (BUILD/'classes').rglob('*.class'): z.write(file,file.relative_to(BUILD/'classes').as_posix())
    run(JAVA/'java.exe','-Xmx2048m','-cp',TOOLS/'lib/d8.jar','com.android.tools.r8.D8','--min-api','31',
        '--lib',ANDROID,'--output',BUILD/'dex',BUILD/'classes.jar',sdk_jar,gson)
    run(JAVA/'javac.exe','-J-Dfile.encoding=UTF-8','-encoding','UTF-8','--release','8','-d',BUILD/'test-classes',
        MAIN/'java/com/locationlab/fixedpoint/MockEngine.java',MAIN/'java/com/locationlab/fixedpoint/CoordinateSolver.java',ROOT/'tests/CoordinateSolverTest.java')
    tests=run(JAVA/'java.exe','-ea','-cp',BUILD/'test-classes','com.locationlab.fixedpoint.CoordinateSolverTest')
    run(JAVA/'javac.exe','-J-Dfile.encoding=UTF-8','-encoding','UTF-8','--release','8','-d',BUILD/'test-classes',
        MAIN/'java/com/github/warren_bank/mock_location/ui/setup/SetupFlow.java',ROOT/'tests/SetupFlowTest.java')
    setup_tests=run(JAVA/'java.exe','-ea','-cp',BUILD/'test-classes','SetupFlowTest')
    search_classpath = os.pathsep.join(map(str, [BUILD/'test-classes', BUILD/'classes', sdk_jar, ANDROID]))
    run(JAVA/'javac.exe', '-encoding', 'UTF-8', '--release', '8', '-classpath', search_classpath,
        '-d', BUILD/'test-classes', ROOT/'tests/AmapPlaceSearchTest.java')
    search_tests = run(JAVA/'java.exe', '-ea', '-cp', search_classpath, 'com.locationlab.fixedpoint.AmapPlaceSearchTest')
    with zipfile.ZipFile(BUILD/'unsigned.apk','w',zipfile.ZIP_DEFLATED) as z:
        add_archive(z,BUILD/'resources.apk')
        for dex in (BUILD/'dex').glob('*.dex'): z.write(dex,dex.name)
        for abi in lock['abis']:
            for so in (sdk/abi).glob('*.so'): z.write(so,'lib/'+abi+'/'+so.name)
    run(TOOLS/'zipalign.exe','-f','-P','16','4',BUILD/'unsigned.apk',BUILD/'aligned.apk')
    signing=RUNTIME/'.toolchain/keys/locationlab-debug.jks'
    if not signing.exists():
        signing.parent.mkdir(parents=True,exist_ok=True)
        run(JAVA/'keytool.exe','-genkeypair','-keystore',signing,'-storepass','android','-keypass','android',
            '-alias','locationlab','-keyalg','RSA','-keysize','2048','-validity','3650',
            '-dname','CN=LocationLab Debug,O=Local Test,C=CN','-noprompt')
    apk=OUT/('Mock-my-GPS-AMap-'+VERSION+'.apk')
    run(JAVA/'java.exe','-jar',TOOLS/'lib/apksigner.jar','sign','--ks',signing,'--ks-key-alias','locationlab',
        '--ks-pass','pass:android','--key-pass','pass:android','--out',apk,BUILD/'aligned.apk')
    signature=run(JAVA/'java.exe','-jar',TOOLS/'lib/apksigner.jar','verify','--verbose','--print-certs',apk)
    run(TOOLS/'zipalign.exe','-c','-P','16','4',apk)
    with zipfile.ZipFile(apk) as z:
        if z.testzip(): raise RuntimeError('APK archive corruption')
        if z.getinfo('resources.arsc').compress_type != zipfile.ZIP_STORED:
            raise RuntimeError('Android 11+ requires uncompressed resources.arsc for this target SDK')
        for file in (BUILD/'sdk-assets').rglob('*'):
            if file.is_file() and z.read('assets/'+file.relative_to(BUILD/'sdk-assets').as_posix())!=file.read_bytes():
                raise RuntimeError('Map resource mismatch')
        for abi in lock['abis']:
            for so in (sdk/abi).glob('*.so'):
                if z.read('lib/'+abi+'/'+so.name)!=so.read_bytes(): raise RuntimeError('Native library mismatch')
    digest=hashlib.sha256(apk.read_bytes()).hexdigest()
    (OUT/(apk.name+'.sha256')).write_text(digest+'  '+apk.name+'\n',encoding='ascii')
    info={'apk':str(apk),'package':PACKAGE,'version':VERSION,'version_code':int(VERSION_CODE),'bytes':apk.stat().st_size,
          'sha256':digest,'coordinate_tests':tests.strip(),'setup_tests':setup_tests.strip(),'search_tests':search_tests.strip(),
          'signature':signature.strip(),'archive_map_assets_verified':True,
          'upstream_tag':'service/v02.05.03','device_verification':'pending'}
    (OUT/'build-info.json').write_text(json.dumps(info,ensure_ascii=False,indent=2),encoding='utf-8')
    print('BUILT '+str(apk),flush=True)

if __name__=='__main__': main()
