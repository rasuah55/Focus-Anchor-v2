"""Gets a computer ready for the build and says what is missing:  python PRD/tools/build/tools/start.py
Changes nothing except app/local.properties (the path of the Android SDK), which git ignores."""
import os, pathlib, re, shutil, subprocess, sys
sys.path.insert(0, __file__.replace('\\', '/').rpartition('/')[0] or '.')   # some Pythons don't look beside the script
from g import ROOT
sys.stdout.reconfigure(encoding='utf-8'); NEED = ['platforms/android-37.1', 'build-tools/36.0.0', 'platform-tools']; missing = []
def say(ok, what, help=''): print(('ok      ' if ok else 'MISSING ') + what + ('' if ok or not help else '\n        ' + help)); ok or missing.append(what)
def out(*a):
    try: r = subprocess.run(a, capture_output=True, text=True); return r.stdout + r.stderr
    except OSError: return ''
say(sys.version_info >= (3, 9), f'Python {sys.version.split()[0]} (3.9 or newer)', 'python.org')
say(bool(shutil.which('bash')), 'Git with Git Bash', 'git-scm.com')
home = os.environ.get('JAVA_HOME', ''); java = pathlib.Path(home, 'bin', 'java') if home else 'java'; v = re.search(r'version "(\d+)', out(str(java), '-version'))
say(bool(v) and int(v[1]) >= 17, f'JDK 17 (found: {v[1] if v else "none"})', 'Eclipse Temurin 17 from adoptium.net, with the option that sets JAVA_HOME')
prop = ROOT / 'app' / 'local.properties'; now = re.search(r'sdk\.dir=(.+)', prop.read_text(encoding='utf-8')) if prop.exists() else None
places = [now[1].strip().replace('\\:', ':').replace('\\\\', '/') if now else '', os.environ.get('ANDROID_HOME', ''), os.environ.get('ANDROID_SDK_ROOT', ''), str(pathlib.Path(os.environ.get('LOCALAPPDATA', ''), 'Android', 'Sdk')), str(pathlib.Path.home() / 'Library/Android/sdk'), str(pathlib.Path.home() / 'Android/Sdk'), 'E:/Android/Sdk']
there = [pathlib.Path(p) for p in places if p and pathlib.Path(p).is_dir()]; sdk = max(there, key=lambda p: sum((p / n).exists() for n in NEED), default=None)
say(bool(sdk), f'Android SDK ({sdk})', 'Install Android Studio and start it once, or unpack the command line tools; then run this again')
if sdk:
    lack = [n for n in NEED if not (sdk / n).exists()]
    say(not lack, 'its parts: ' + ', '.join(NEED), 'In the SDK\'s cmdline-tools/latest/bin:  sdkmanager ' + ' '.join(f'"{n.replace("/", ";")}"' for n in lack) + '\n        or in Android Studio: Settings, Android SDK, "Show package details"')
    prop.write_text('sdk.dir=' + str(sdk).replace('\\', '/').replace(':', '\\:', 1) + '\n', encoding='utf-8', newline='\n')
caches = pathlib.Path(os.environ.get('GRADLE_USER_HOME') or pathlib.Path.home() / '.gradle', 'caches', 'modules-2', 'files-2.1', 'org.robolectric').exists()
print('\nNot ready yet: ' + '; '.join(missing) if missing else '\nReady. ' + ('' if caches else 'The first build fetches the libraries, so it needs internet and some minutes:\n') + ('Check everything once:' if caches else ''))
if not missing: print('  cd app && ' + ('' if caches else 'ONLINE=1 ') + 'bash ../PRD/tools/build/tools/g.sh :core:test :data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :desktop:test :wake:testDebugUnitTest')
sys.exit(1 if missing else 0)
