"""Release checks. Failures only report paths or fixed messages, never matched values."""
import argparse
import hashlib
from pathlib import Path, PurePosixPath
import re
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
META = 'shared/src/commonMain/kotlin/com/liar/jmcomicplus/AppMeta.kt'
VERSION = re.compile(r'(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})')
ROOT_FILES = {'.gitignore', 'LICENSE', 'README.md', 'build.gradle.kts', 'settings.gradle.kts',
              'gradle.properties', 'gradlew', 'gradlew.bat', '.github/workflows/release.yml'}
SOURCE_DIRS = ('androidApp/src/', 'shared/src/', 'shared/icons/', 'iosApp/iosApp/',
               'gradle/', 'tests/', 'tools/', 'docs/')
MODULE_FILES = {'androidApp/build.gradle.kts', 'androidApp/proguard-rules.pro', 'shared/build.gradle.kts'}
BLOCKED_SUFFIXES = {'.apk', '.aab', '.key', '.keystore', '.jks', '.pfx', '.p12', '.pem', '.so',
                    '.db', '.sqlite', '.sqlite3', '.log', '.hprof', '.cbz', '.kdbx'}
TOKEN = re.compile(rb'(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{40,}|-----BEGIN(?: [A-Z]+)? PRIVATE KEY-----)')


def git(*args):
    return subprocess.check_output(['git', *args], cwd=ROOT)


def public_path(name):
    path = PurePosixPath(name)
    if path.is_absolute() or '\\' in name or any(p in {'.', '..'} for p in path.parts):
        return False
    if any(p.lower() in {'build', 'dist', 'release-apk', 'captures', '__pycache__'} for p in path.parts):
        return False
    if any(p.startswith('.') and p != '.github' for p in path.parts) and name != '.gitignore':
        return False
    if path.suffix.lower() in BLOCKED_SUFFIXES or path.name.lower() in {
        'local.properties', 'keystore.properties', 'signing.properties', 'local-proxy-subscription.txt',
    }:
        return False
    if path.suffix.lower() == '.jar' and name != 'gradle/wrapper/gradle-wrapper.jar':
        return False
    if name.startswith('androidApp/src/main/assets/licenses/mihomo.'):
        return False
    return name in ROOT_FILES or name in MODULE_FILES or name.startswith(SOURCE_DIRS)


def check_tracked():
    errors = []
    for raw in git('ls-files', '-z', '--stage').split(b'\0'):
        if not raw:
            continue
        header, raw_name = raw.split(b'\t', 1)
        mode, oid, stage = header.split()
        name = raw_name.decode('utf-8')
        if not public_path(name) or mode not in (b'100644', b'100755') or stage != b'0':
            errors.append(f'Not a public regular file: {name}')
            continue
        size = int(git('cat-file', '-s', oid.decode('ascii')))
        if size > 5 * 1024 * 1024:
            errors.append(f'Unexpectedly large public file: {name}')
            continue
        data = git('cat-file', 'blob', oid.decode('ascii'))
        if TOKEN.search(data):
            errors.append(f'Credential pattern: {name}')
        if name.endswith('/ProxyModels.kt') and not re.search(rb'\bSUBSCRIPTION_URL\s*=\s*"(?:https://[^"\s]+)?"\s*(?:\r?\n|$)', data):
            errors.append(f'Default subscription must be empty or an explicitly published HTTPS URL: {name}')
    if errors:
        raise SystemExit('\n'.join(errors))


def parse_version(value):
    match = VERSION.fullmatch(value)
    if match is None:
        raise SystemExit('Expected a stable X.Y.Z version without a v prefix')
    return tuple(map(int, match.groups()))


def read_meta(text):
    name = re.search(r'^\s*const val APP_VERSION = "([^"]+)"\s*$', text, re.M)
    code = re.search(r'^\s*const val APP_VERSION_CODE = ([0-9]+)\s*$', text, re.M)
    if not name or not code or not 1 <= int(code[1]) <= 2_100_000_000:
        raise SystemExit('Cannot find valid application version metadata')
    return name[1], int(code[1])


def check_version(expected, history=False):
    wanted = parse_version(expected)
    name, code = read_meta((ROOT / META).read_text(encoding='utf-8'))
    if name != expected:
        raise SystemExit('Requested version does not match AppMeta')
    if history:
        tags = []
        for tag in git('tag', '--list', 'v*').decode().splitlines():
            if VERSION.fullmatch(tag[1:]):
                tags.append((parse_version(tag[1:]), tag))
        if tags:
            previous_version, previous_tag = max(tags)
            if wanted <= previous_version:
                raise SystemExit('Version must be higher than the latest stable tag')
            _, previous_code = read_meta(git('show', f'{previous_tag}:{META}').decode('utf-8'))
            if code <= previous_code:
                raise SystemExit('Android versionCode must increase')
    return code


def check_apk(apk, badging, version, code):
    metadata = badging.read_text(encoding='utf-8-sig')
    fields = re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'", metadata, re.M)
    if not fields or fields.groups() != ('com.liar.jmcomicplus.manwa', str(code), version):
        raise SystemExit('APK does not match the expected package and version')
    with zipfile.ZipFile(apk) as archive:
        names = archive.namelist()
        if any(n.rsplit('/', 1)[-1].lower() == 'local-proxy-subscription.txt' for n in names):
            raise SystemExit('APK contains a private subscription asset')
        from fetch_public_core import CORE_SHA256, LICENSE_SHA256, NOTICE_SHA256
        expected = {
            'lib/arm64-v8a/libmihomo.so': CORE_SHA256,
            'assets/licenses/mihomo.LICENSE.txt': LICENSE_SHA256,
            'assets/licenses/mihomo.NOTICE.txt': NOTICE_SHA256,
        }
        for name, digest in expected.items():
            if names.count(name) != 1:
                raise SystemExit('APK is missing the verified public core or its license')
            with archive.open(name) as stream:
                if hashlib.file_digest(stream, 'sha256').hexdigest() != digest:
                    raise SystemExit('APK public core/license does not match the pinned source')
        abis = {n.split('/')[1] for n in names if n.startswith('lib/') and n.endswith('.so') and len(n.split('/')) > 2}
        if abis != {'arm64-v8a'}:
            raise SystemExit('Expected a single arm64-v8a Android APK')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--tracked', action='store_true')
    parser.add_argument('--version')
    parser.add_argument('--history', action='store_true')
    parser.add_argument('--apk', type=Path)
    parser.add_argument('--badging', type=Path)
    args = parser.parse_args()
    if args.tracked:
        check_tracked()
    if args.version:
        code = check_version(args.version, args.history)
        if args.apk and args.badging:
            check_apk(args.apk, args.badging, args.version, code)
        elif args.apk or args.badging:
            parser.error('--apk and --badging must be supplied together')
    elif args.apk or args.badging or args.history:
        parser.error('--version is required for APK/history checks')
    print('Public release checks passed')


if __name__ == '__main__':
    main()
