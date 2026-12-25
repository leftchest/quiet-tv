#!/usr/bin/env python3
"""Build, sign and archive one optimized release APK without contacting a TV."""
import argparse
from datetime import datetime
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys

import build_apk

ROOT = build_apk.ROOT
ARCHIVE = ROOT / 'dist/apk'
BUILD_HOME = Path.home() / '.quiet-tv-build'
DEFAULT_SDK = BUILD_HOME / 'android-sdk'
DEFAULT_JAVA_HOME = BUILD_HOME / 'jdk21/Contents/Home'
DEFAULT_GRADLE_HOME = BUILD_HOME / 'gradle-home'
DEFAULT_KEY = Path.home() / '.quiet-tv-signing/quiet-tv-release.p12'
DEFAULT_PASSWORD = Path.home() / '.quiet-tv-signing/password.txt'
DEFAULT_ALIAS = 'quiettv-release'


def sdk_dir():
    local = ROOT / 'local.properties'
    if local.exists():
        for line in local.read_text().splitlines():
            if line.startswith('sdk.dir='):
                configured = Path(line[8:].strip()).expanduser()
                if configured.is_dir():
                    return configured
    for candidate in (os.environ.get('ANDROID_SDK_ROOT'), os.environ.get('ANDROID_HOME')):
        if candidate and Path(candidate).is_dir():
            return Path(candidate)
    if DEFAULT_SDK.is_dir():
        return DEFAULT_SDK
    raise SystemExit('未找到 Android SDK，请检查 local.properties 的 sdk.dir 或 ANDROID_HOME')


def java_home():
    candidates = [os.environ.get('JAVA_HOME'), str(DEFAULT_JAVA_HOME)]
    for candidate in candidates:
        if candidate and (Path(candidate) / 'bin/javac').exists():
            return Path(candidate)
    try:
        found = subprocess.check_output(['/usr/libexec/java_home', '-v', '21'], text=True).strip()
        if found and (Path(found) / 'bin/javac').exists():
            return Path(found)
    except (OSError, subprocess.CalledProcessError):
        pass
    raise SystemExit('未找到 JDK 21，请先设置 JAVA_HOME')


def gradle_home():
    configured = os.environ.get('GRADLE_USER_HOME')
    if configured:
        return Path(configured)
    return DEFAULT_GRADLE_HOME


def apksigner(sdk):
    candidates = sorted((sdk / 'build-tools').glob('*/apksigner'))
    if not candidates:
        raise SystemExit(f'Android SDK 中找不到 apksigner: {sdk}')
    return candidates[-1]


def used_build_numbers():
    numbers = set()
    if not ARCHIVE.exists():
        return numbers
    for path in ARCHIVE.rglob('*.json'):
        try:
            value = json.loads(path.read_text()).get('version_code')
            if isinstance(value, int):
                numbers.add(value)
        except (OSError, ValueError, TypeError):
            pass
    for path in ARCHIVE.rglob('*.apk'):
        match = re.search(r'-(\d+)_', path.name)
        if match:
            numbers.add(int(match.group(1)))
    return numbers


def next_build_number():
    used = used_build_numbers()
    return max(used, default=0) + 1


def run(command, log_path, env):
    with log_path.open('w') as log:
        result = subprocess.run(command, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT, env=env)
    if result.returncode:
        lines = log_path.read_text(errors='replace').splitlines()
        print('\n'.join(lines[-40:]), file=sys.stderr)
        raise SystemExit(f'构建失败，完整日志: {log_path}')


def unsigned_apk(signer):
    output = ROOT / 'app/build/outputs/apk/release'
    exact = output / 'app-release-unsigned.apk'
    if exact.exists():
        return exact
    candidates = sorted(output.glob('*.apk'), key=lambda path: path.stat().st_mtime, reverse=True)
    for candidate in candidates:
        if subprocess.run([str(signer), 'verify', str(candidate)],
                          stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode:
            return candidate
    raise SystemExit('未找到未签名的 release APK，请检查 release signingConfig')


def main():
    parser = argparse.ArgumentParser(
        description='一键构建、签名并归档优化后的 release APK（主程序 com.mitv）。')
    parser.add_argument('--build-number', type=int,
                        help='递增构建号；省略时自动取本地归档最大号 + 1')
    parser.add_argument('--summary', default='', help='本次构建摘要，写入归档 JSON')
    parser.add_argument('--ks', type=Path, default=DEFAULT_KEY, help='固定签名密钥库')
    parser.add_argument('--ks-key-alias', default=DEFAULT_ALIAS, help='签名密钥别名')
    parser.add_argument('--ks-pass-file', type=Path, default=DEFAULT_PASSWORD,
                        help='签名密码文件')
    args = parser.parse_args()

    used = used_build_numbers()
    build_number = args.build_number or next_build_number()
    highest = max(used, default=0)
    if build_number <= highest:
        raise SystemExit(f'构建号必须大于本地已用最大号 {highest}，当前为 {build_number}')
    if not args.ks.exists():
        raise SystemExit(f'找不到签名密钥库: {args.ks}')
    if not args.ks_pass_file.exists():
        raise SystemExit(f'找不到签名密码文件: {args.ks_pass_file}')

    sdk = sdk_dir()
    java = java_home()
    signer = apksigner(sdk)
    os.environ['JAVA_HOME'] = str(java)
    os.environ['ANDROID_HOME'] = str(sdk)
    os.environ['ANDROID_SDK_ROOT'] = str(sdk)
    os.environ['PATH'] = str(java / 'bin') + os.pathsep + os.environ.get('PATH', '')
    env = os.environ.copy()
    gradle = gradle_home()
    if gradle is not None:
        env['GRADLE_USER_HOME'] = str(gradle)

    ARCHIVE.mkdir(parents=True, exist_ok=True)
    log_path = ARCHIVE / f'release-{build_number}.log'
    before = build_apk.source_digest()
    print(f'构建号: {build_number}')
    print('构建 release...')
    run(['./gradlew', ':app:assembleRelease', f'-PquietBuildNumber={build_number}',
         '-PquietApplicationId=com.mitv',
         '--no-daemon', '--console=plain'], log_path, env)
    if before != build_apk.source_digest():
        raise SystemExit('构建期间源码发生变化，已停止归档')

    source = unsigned_apk(signer)
    print('签名...')
    temporary = ARCHIVE / f'.release-{build_number}.apk.part'
    if temporary.exists():
        temporary.unlink()
    try:
        subprocess.run([str(signer), 'sign',
                        '--ks', str(args.ks),
                        '--ks-key-alias', args.ks_key_alias,
                        '--ks-pass', f'file:{args.ks_pass_file}',
                        '--min-sdk-version', '21',
                        '--out', str(temporary), str(source)],
                       cwd=ROOT, env=env, check=True)
        info = build_apk.manifest_info(temporary)
        if info['application_id'] != 'com.mitv':
            raise SystemExit(f"release 包名异常: {info['application_id']}")
        if info['version_code'] != build_number:
            raise SystemExit(f"versionCode 异常: {info['version_code']}")
        if info['min_sdk'] != 21:
            raise SystemExit(f"minSdk 异常: {info['min_sdk']}")
        if not re.fullmatch(r'\d+\.\d+\.\d+', info['version_name']):
            raise SystemExit(f"正式版 versionName 不是三段: {info['version_name']}")
        name = f"QuietTV_{info['version_name']}-{build_number}_安卓5及以上_正式版.apk"
        destination = ARCHIVE / name
        if destination.exists():
            raise SystemExit(f'归档已存在，拒绝覆盖: {destination}')
        temporary.replace(destination)
    except BaseException:
        if temporary.exists():
            temporary.unlink()
        raise

    print('校验签名...')
    signers = build_apk.signer_digest(destination, 21)
    if not signers:
        raise SystemExit('签名校验失败')
    digest = hashlib.sha256(destination.read_bytes()).hexdigest()
    destination.with_name(destination.name + '.sha256').write_text(
        f'{digest}  {destination.name}\n')
    metadata = {
        **info,
        'compatibility': 'standard',
        'build_type': 'release',
        'home_mode': 'standard',
        'local_test': False,
        'summary': args.summary,
        'bytes': destination.stat().st_size,
        'sha256': digest,
        'signer_sha256': signers,
        'built_at': datetime.now().astimezone().isoformat(timespec='seconds'),
        'source_digest': before,
        'source_commit': subprocess.check_output(
            ['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(),
        'tracked_source_dirty': bool(subprocess.check_output(
            ['git', 'diff', 'HEAD', '--name-only'], cwd=ROOT, text=True).strip()),
        'apk': str(destination),
        'public_apk': f"QuietTV_{info['version_name']}-{build_number}_Android5.0AndAbove_Release.apk",
        'purpose': 'local release build; publication requires review',
    }
    mapping = ROOT / 'app/build/outputs/mapping/release/mapping.txt'
    if mapping.is_file():
        mapping_copy = destination.with_suffix('.mapping.txt')
        if mapping_copy.exists():
            raise SystemExit(f'映射归档已存在，拒绝覆盖: {mapping_copy}')
        mapping_copy.write_bytes(mapping.read_bytes())
        metadata['mapping_sha256'] = hashlib.sha256(mapping_copy.read_bytes()).hexdigest()
    destination.with_suffix('.json').write_text(json.dumps(metadata, ensure_ascii=False, indent=2))
    print(f'APK: {destination}')
    print(f'SHA-256: {digest}')
    print(f'日志: {log_path}')


if __name__ == '__main__':
    main()
