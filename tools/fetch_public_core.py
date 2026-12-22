#!/usr/bin/env python3
"""Prepare or verify the pinned, unmodified public Android Mihomo release."""

import argparse
import gzip
import hashlib
import os
from pathlib import Path
import stat
import sys
import tarfile
import tempfile
from urllib.error import URLError
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener
import zlib


TAG = "v1.19.35"
SOURCE_COMMIT = "af0c8cd6fe314e01cad8bb6bfbe3df717262a1a0"
UPSTREAM = "https://github.com/MetaCubeX/mihomo"
RELEASE_URL = f"{UPSTREAM}/releases/tag/{TAG}"
ASSET_URL = f"{UPSTREAM}/releases/download/{TAG}/mihomo-android-arm64-v8-{TAG}.gz"
SOURCE_URL = f"https://codeload.github.com/MetaCubeX/mihomo/tar.gz/{SOURCE_COMMIT}"
LICENSE_URL = f"https://raw.githubusercontent.com/MetaCubeX/mihomo/{SOURCE_COMMIT}/LICENSE"
BUILD_URL = f"{UPSTREAM}/blob/{SOURCE_COMMIT}/.github/workflows/build.yml"

ASSET_SIZE = 21_771_566
ASSET_SHA256 = "e4392f29e9f9858772570c5bac5e5e21d64e8cd7794759c2fdffad17a3201824"
CORE_SIZE = 64_060_568
CORE_SHA256 = "e46bfa99847ccfd88e68cd5b3afc522d90b132fd7b699ea92f4527ef13f86a79"
SOURCE_SIZE = 1_308_120
SOURCE_SHA256 = "d30a404516000f336457e2e06af3b810b9296795e8ec5ff108da38fbb18b5715"
SOURCE_TAR_SIZE = 6_051_840
LICENSE_SIZE = 35_149
LICENSE_SHA256 = "3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986"
CA_BUNDLE_OFFSET = 57_570_624
CA_BUNDLE_SIZE = 167_431
CA_BUNDLE_SHA256 = "27d413297de224e5934b43bc8232649295c8987ba71679f0259de8c665790698"

CORE_PATH = Path("androidApp/src/main/jniLibs/arm64-v8a/libmihomo.so")
APP_LICENSES = Path("androidApp/src/main/assets/licenses")
THIRD_PARTY = Path("release-apk/third-party")
LICENSE_NAME = "mihomo.LICENSE.txt"
NOTICE_NAME = "mihomo.NOTICE.txt"
SOURCE_NAME = f"mihomo-{TAG}-source.tar.gz"
CA_BUNDLE_NAME = f"mihomo-{TAG}-ca-certificates.crt"

NOTICE_BYTES = f"""Mihomo ({TAG}) by MetaCubeX and contributors
License: GNU General Public License, version 3; see {LICENSE_NAME}.

Upstream release: {RELEASE_URL}
Upstream gzip: {ASSET_URL}
Upstream gzip SHA-256: {ASSET_SHA256}
Unmodified Android ARM64 executable SHA-256: {CORE_SHA256}
The executable was only decompressed and named libmihomo.so for APK packaging.

Exact upstream source commit: {SOURCE_COMMIT}
Source archive distributed alongside the APK: {SOURCE_NAME}
Upstream source archive: {SOURCE_URL}
Source archive SHA-256: {SOURCE_SHA256}
Upstream GPLv3 license: {LICENSE_URL}
License SHA-256: {LICENSE_SHA256}

Official build workflow: {BUILD_URL}
Android matrix: GOOS=android, GOARCH=arm64, CGO_ENABLED=1, NDK r29-beta1,
aarch64-linux-android34-clang; uses MetaCubeX Go 1.26 (go1.26.12 in
the official ELF) and with_gvisor.
See the pinned workflow, go.mod and go.sum for build steps and dependencies.
The upstream workflow generates component/ca/ca-certificates.crt from system
roots. To restore the exact embedded input, place the companion file
{CA_BUNDLE_NAME} at that source path after unpacking the archive.
Public CA bundle SHA-256: {CA_BUNDLE_SHA256}
""".encode("ascii")
NOTICE_SHA256 = hashlib.sha256(NOTICE_BYTES).hexdigest()

OUTPUTS = (
    (CORE_PATH, "core", CORE_SIZE, CORE_SHA256),
    (APP_LICENSES / LICENSE_NAME, "license", LICENSE_SIZE, LICENSE_SHA256),
    (APP_LICENSES / NOTICE_NAME, "notice", len(NOTICE_BYTES), NOTICE_SHA256),
    (THIRD_PARTY / SOURCE_NAME, "source", SOURCE_SIZE, SOURCE_SHA256),
    (THIRD_PARTY / LICENSE_NAME, "license", LICENSE_SIZE, LICENSE_SHA256),
    (THIRD_PARTY / NOTICE_NAME, "notice", len(NOTICE_BYTES), NOTICE_SHA256),
    (THIRD_PARTY / CA_BUNDLE_NAME, "ca", CA_BUNDLE_SIZE, CA_BUNDLE_SHA256),
)

CHUNK_SIZE = 256 * 1024
GZIP_TYPES = {"application/octet-stream", "application/gzip", "application/x-gzip"}


class ReleaseError(Exception):
    pass


def require_https(url, allowed_hosts):
    parsed = urlsplit(url)
    if (parsed.scheme != "https" or parsed.netloc not in allowed_hosts
            or parsed.username is not None or parsed.password is not None):
        raise ReleaseError(f"refusing non-upstream HTTPS URL: {url}")


class UpstreamRedirects(HTTPRedirectHandler):
    def __init__(self, allowed_hosts):
        self.allowed_hosts = allowed_hosts

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        require_https(newurl, self.allowed_hosts)
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def stream_verified(reader, size, sha256, label, writer=None):
    digest = hashlib.sha256() if sha256 is not None else None
    total = 0
    while True:
        chunk = reader.read(min(CHUNK_SIZE, size - total + 1))
        if not chunk:
            break
        total += len(chunk)
        if total > size:
            raise ReleaseError(f"{label}: exceeds {size} bytes")
        if digest is not None:
            digest.update(chunk)
        if writer is not None:
            writer.write(chunk)
    if total != size:
        raise ReleaseError(f"{label}: expected {size} bytes, got {total}")
    if digest is not None and digest.hexdigest() != sha256:
        raise ReleaseError(f"{label}: SHA-256 mismatch (got {digest.hexdigest()})")


def download(url, hosts, content_types, destination, size, sha256):
    require_https(url, hosts)
    opener = build_opener(UpstreamRedirects(hosts))
    request = Request(url, headers={"User-Agent": "Mihomo-public-release-preparer/1",
                                    "Accept-Encoding": "identity"})
    with opener.open(request, timeout=60) as response:
        require_https(response.geturl(), hosts)
        if response.status != 200:
            raise ReleaseError(f"{url}: expected HTTP 200, got {response.status}")
        if response.headers.get("Content-Encoding", "identity").lower() != "identity":
            raise ReleaseError(f"{url}: unexpected HTTP content encoding")
        if not response.headers.get("Content-Type") or response.headers.get_content_type() not in content_types:
            raise ReleaseError(f"{url}: unexpected HTTP Content-Type: {response.headers.get('Content-Type')}")
        sizes = response.headers.get_all("Content-Length", [])
        if sizes and sizes != [str(size)]:
            raise ReleaseError(f"{url}: unexpected HTTP Content-Length: {sizes}")
        with destination.open("xb") as output:
            stream_verified(response, size, sha256, url, output)


def unpack_gzip(source, destination, size, sha256=None):
    # Consume through EOF so gzip checks CRC32 and ISIZE as well.
    with gzip.open(source, "rb") as reader, destination.open("xb") as output:
        stream_verified(reader, size, sha256, source.name, output)


def validate_core(core):
    with core.open("rb") as handle:
        header = handle.read(20)
    # ELF64, little-endian, ET_DYN (PIE), EM_AARCH64.
    if header[:7] != b"\x7fELF\x02\x01\x01" or header[16:20] != b"\x03\x00\xb7\x00":
        raise ReleaseError("official asset is not the expected Android ARM64 ELF executable")


def extract_ca_bundle(core, destination):
    # The upstream workflow replaces this empty source placeholder with the
    # runner's CA bundle. Recover those exact public bytes from the verified ELF.
    with core.open("rb") as handle:
        handle.seek(CA_BUNDLE_OFFSET)
        bundle = handle.read(CA_BUNDLE_SIZE)
    begin = b"-----BEGIN CERTIFICATE-----\n"
    end = b"-----END CERTIFICATE-----\n"
    if (len(bundle) != CA_BUNDLE_SIZE or not bundle.startswith(begin)
            or not bundle.endswith(end) or bundle.count(begin) != 112
            or bundle.count(end) != 112 or hashlib.sha256(bundle).hexdigest() != CA_BUNDLE_SHA256):
        raise ReleaseError("official ELF does not contain the expected upstream public CA bundle")
    with destination.open("xb") as output:
        output.write(bundle)


def validate_source(source_tar, license_path):
    prefix = f"mihomo-{SOURCE_COMMIT}"
    needed = {"LICENSE", "go.mod", "go.sum", ".github/workflows/build.yml"}
    root_seen = False
    with tarfile.open(source_tar, "r:") as archive:
        for member in archive:
            if member.name == prefix:
                root_seen = member.isdir()
                continue
            if not member.name.startswith(prefix + "/"):
                raise ReleaseError("source archive was not made from the pinned commit")
            name = member.name[len(prefix) + 1:]
            if name not in needed:
                continue
            if not member.isfile():
                raise ReleaseError(f"source archive: {name} is not a regular file")
            if name == "LICENSE":
                with archive.extractfile(member) as embedded:
                    if embedded.read(LICENSE_SIZE + 1) != license_path.read_bytes():
                        raise ReleaseError("the source archive and upstream LICENSE differ")
            needed.remove(name)
    if not root_seen or needed:
        raise ReleaseError(f"source archive misses its pinned root or required metadata: {sorted(needed)}")


def inspect_target(path):
    try:
        info = path.lstat()
    except FileNotFoundError:
        return None
    if stat.S_ISLNK(info.st_mode) or (
        getattr(info, "st_file_attributes", 0) & stat.FILE_ATTRIBUTE_REPARSE_POINT
    ):
        raise ReleaseError(f"refusing symlink or reparse point: {path}")
    return info.st_mode


def destination_for(root, relative, create_dirs=False):
    parent = root
    for part in relative.parts[:-1]:
        parent = parent / part
        mode = inspect_target(parent)
        if mode is None and create_dirs:
            parent.mkdir(exist_ok=True)
            mode = inspect_target(parent)
        if mode is not None and not stat.S_ISDIR(mode):
            raise ReleaseError(f"output parent is not a directory: {parent}")
    target = parent / relative.name
    mode = inspect_target(target)
    if mode is not None and not stat.S_ISREG(mode):
        raise ReleaseError(f"output is not a regular file: {target}")
    return target, mode is not None


def verify_file(path, size, sha256):
    with path.open("rb") as handle:
        stream_verified(handle, size, sha256, str(path))


def check_outputs(root):
    missing = []
    for relative, name, size, sha256 in OUTPUTS:
        target, exists = destination_for(root, relative)
        if not exists:
            missing.append((relative, name, size, sha256))
            continue
        try:
            verify_file(target, size, sha256)
        except ReleaseError as error:
            raise ReleaseError(f"refusing to overwrite existing file: {error}") from error
    return missing


def prepare(root, missing):
    # Stage and validate all original bytes before creating any release output.
    with tempfile.TemporaryDirectory(dir=root, prefix=".mihomo-") as temp:
        staging = Path(temp)
        asset = staging / "asset.gz"
        core = staging / "core"
        source = staging / "source.tar.gz"
        source_tar = staging / "source.tar"
        license_path = staging / "license"
        notice = staging / "notice"
        ca_bundle = staging / "ca-certificates.crt"

        download(ASSET_URL, {"github.com", "release-assets.githubusercontent.com",
                             "objects.githubusercontent.com"}, GZIP_TYPES,
                 asset, ASSET_SIZE, ASSET_SHA256)
        unpack_gzip(asset, core, CORE_SIZE, CORE_SHA256)
        validate_core(core)
        extract_ca_bundle(core, ca_bundle)
        download(SOURCE_URL, {"codeload.github.com"}, GZIP_TYPES,
                 source, SOURCE_SIZE, SOURCE_SHA256)
        unpack_gzip(source, source_tar, SOURCE_TAR_SIZE)
        download(LICENSE_URL, {"raw.githubusercontent.com"}, {"text/plain", "application/octet-stream"},
                 license_path, LICENSE_SIZE, LICENSE_SHA256)
        validate_source(source_tar, license_path)
        notice.write_bytes(NOTICE_BYTES)

        # Hard-link verified staged files atomically, with no replace even if a
        # second invocation creates an output between the check and publication.
        candidates = {"core": core, "source": source, "license": license_path, "notice": notice, "ca": ca_bundle}
        published = set()
        for relative, name, size, sha256 in missing:
            target, exists = destination_for(root, relative, create_dirs=True)
            if not exists:
                # The APK and publication copies must not share writable inodes.
                candidate = candidates[name]
                if name in published:
                    candidate = staging / f"second-{name}"
                    with candidates[name].open("rb") as reader, candidate.open("xb") as writer:
                        stream_verified(reader, size, sha256, name, writer)
                try:
                    os.link(candidate, target)
                    published.add(name)
                except FileExistsError:
                    pass
            target, _ = destination_for(root, relative)
            verify_file(target, size, sha256)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify", action="store_true", help="verify existing outputs offline without writing files")
    args = parser.parse_args()
    root = Path(__file__).resolve().parent.parent
    try:
        missing = check_outputs(root)
        if args.verify and missing:
            paths = ", ".join(path.as_posix() for path, _, _, _ in missing)
            raise ReleaseError(f"missing public release outputs: {paths}")
        if missing:
            prepare(root, missing)
        print(f"Verified official Mihomo {TAG} ({SOURCE_COMMIT}).")
        return 0
    except (ReleaseError, URLError, OSError, EOFError, tarfile.TarError, zlib.error) as error:
        print(f"Mihomo release preparation failed: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
