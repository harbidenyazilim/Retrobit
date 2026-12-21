"""Manual Play TEST-ONLY ART arm; requires an already installed, hash-matched APK."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import zipfile


PACKAGE = "com.retrobit.testapp"
RECEIVER = "androidx.profileinstaller.ProfileInstallReceiver"
ACTION = "androidx.profileinstaller.action.INSTALL_PROFILE"
ROOT = Path(__file__).resolve().parents[1]
LOG_ROOT = ROOT / "build-logs"
SDK = ROOT.parent / ".retrobit-toolchain" / "sdk"
ABIS = {"armeabi-v7a": "arm", "arm64-v8a": "arm64", "x86_64": "x86_64"}


class GuardError(Exception):
    pass


def require(condition, message):
    if not condition:
        raise GuardError(message)


def command(argv, timeout=30):
    try:
        result = subprocess.run(argv, capture_output=True, text=True,
                                encoding="utf-8", errors="replace", timeout=timeout)
    except (OSError, subprocess.TimeoutExpired):
        raise GuardError("Command unavailable or timed out; consult the recorded stage") from None
    require(result.returncode == 0, "Command failed; exit code " + str(result.returncode))
    return result.stdout.replace("\x00", "").strip()


def apk_info(apk, expected, aapt2):
    require(apk.is_file(), "Local APK not found")
    with apk.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    require(digest == expected, "Local APK SHA-256 does not match the expected installed APK")
    badging = command([str(aapt2), "dump", "badging", str(apk)])
    match = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'",
                      badging, re.MULTILINE)
    require(match is not None and match[1] == PACKAGE, "APK is not the fixed Retrobit test package")
    native = re.search(r"^native-code: (.+)$", badging, re.MULTILINE)
    abis = re.findall(r"'([^']+)'", native[1]) if native else []
    require(len(abis) == 1 and abis[0] in ABIS, "Use a single-ABI Play test APK")
    tree = command([str(aapt2), "dump", "xmltree", str(apk), "--file", "AndroidManifest.xml"])
    receiver = re.search(r'(?m)^\s*A: [^\n]*:name[^\n]*="' + re.escape(RECEIVER) + r'"', tree)
    require(receiver is not None, "Official ProfileInstallReceiver missing from packaged APK")
    start = tree.rfind("E: receiver", 0, receiver.start())
    require(start >= 0, "ProfileInstallReceiver is not a receiver")
    indent = len(tree[tree.rfind("\n", 0, start) + 1:start])
    end = re.search(r"(?m)^ {0," + str(indent) + r"}E:", tree[receiver.end():])
    block = tree[start:receiver.end() + end.start()] if end else tree[start:]
    for name in ("enabled", "exported"):
        require(re.search(r":" + name + r"\([^\n]*\)=true", block) is not None,
                "Packaged ProfileInstallReceiver must be enabled and exported")
    require(re.search(r':permission[^\n]*="android.permission.DUMP"', block) is not None,
            "Packaged receiver must require android.permission.DUMP")
    require('="' + ACTION + '"' in block, "INSTALL_PROFILE action missing from packaged receiver")
    with zipfile.ZipFile(apk) as archive:
        for name, magic in (("baseline.prof", b"pro\x00"), ("baseline.profm", b"prm\x00")):
            path = "assets/dexopt/" + name
            require(path in archive.namelist(), "Packaged baseline profile asset missing: " + name)
            with archive.open(path) as stream:
                header = stream.read(8)
            require(len(header) == 8 and header[:4] == magic,
                    "Invalid packaged baseline profile header: " + name)
    return {"sha256": digest, "version_code": match[2], "version_name": match[3], "abi": abis[0]}


def package_state(text, path, info):
    require(re.search(r"(?m)^\s*Package \[" + re.escape(PACKAGE) + r"\]", text),
            "Scoped package identity missing from dumpsys")
    fields = {}
    for name in ("versionCode", "versionName", "primaryCpuAbi", "secondaryCpuAbi", "lastUpdateTime"):
        match = re.search(r"(?m)^\s*" + name + r"=([^\r\n]+)", text)
        require(match is not None, "Missing dumpsys identity field: " + name)
        fields[name] = match[1].strip()
    require(fields["versionCode"].split()[0] == info["version_code"] and
            fields["versionName"] == info["version_name"], "Installed APK version changed")
    require(fields["primaryCpuAbi"] == info["abi"] and fields["secondaryCpuAbi"] == "null",
            "Installed ABI does not match the single-ABI APK")
    user = re.search(r"(?m)^\s*User 0: ([^\r\n]+)", text)
    require(user is not None and re.search(r"\binstalled=true\b", user[1]) and
            re.search(r"\bhidden=false\b", user[1]) and re.search(r"\bsuspended=false\b", user[1]),
            "Test package not available for user 0")
    require(not re.search(r"\benabled=[^\s0]", user[1]), "Test package has an enabled-state override")
    require(not re.search(r"(?m)^\s*" + re.escape(RECEIVER) + r"\s*$", text),
            "Receiver override present; use a normal test installation")
    section = re.search(r"(?ms)^\s*\[" + re.escape(PACKAGE) + r"\]\s*\n(.*?)(?=^\s*\[[\w.]+\]\s*$|^\S|\Z)", text)
    require(section is not None, "No scoped ART state in dumpsys package; device unsupported")
    current_path = None
    records = []
    for line in section[1].splitlines():
        location = re.fullmatch(r"\s*path: (\S+)\s*", line)
        if location:
            current_path = location[1]
        status = re.fullmatch(r"\s*(\w+): \[status=([^\]]+)\] \[reason=([^\]]+)\](.*)", line)
        if status and current_path == path:
            records.append({"isa": status[1], "status": status[2], "reason": status[3]})
    require(len(records) == 1 and records[0]["isa"] == ABIS[info["abi"]],
            "Primary APK ART state missing, ambiguous or unsupported")
    return {"identity": fields, "apk_path": path, "art": records, "source": "dumpsys package " + PACKAGE}


class Device:
    def __init__(self, adb, serial):
        self.adb = str(adb)
        self.serial = serial

    def run(self, *args, timeout=30):
        return command([self.adb, "-s", self.serial, *args], timeout)

    def installed(self, expected):
        lines = self.run("shell", "pm", "path", "--user", "0", PACKAGE).splitlines()
        require(len(lines) == 1 and lines[0].startswith("package:"),
                "Expected one installed base APK; missing package or split installation")
        path = lines[0][8:]
        require(re.fullmatch(r"/data/app/[A-Za-z0-9_./+=@~\-]+/base\.apk", path) and
                ".." not in path and "/" + PACKAGE + "-" in path,
                "Unsupported installed test APK path")
        hashed = self.run("shell", "sha256sum", path)
        require(re.fullmatch(r"([0-9a-fA-F]{64})\s+" + re.escape(path), hashed) is not None,
                "Installed APK SHA-256 unavailable or malformed; not assumed empty")
        require(hashed.split()[0].lower() == expected, "Installed APK SHA-256 guard failed")
        return path

    def snapshot(self, info, expected, original_path=None, original_identity=None):
        require(self.run("get-state") == "device", "Explicit target is not online")
        require(self.run("shell", "am", "get-current-user") == "0", "Only current Android user 0 is supported")
        path = self.installed(expected)
        require(original_path is None or path == original_path, "Installed APK path changed during the experiment")
        state = package_state(self.run("shell", "dumpsys", "package", PACKAGE), path, info)
        require(original_identity is None or state["identity"] == original_identity,
                "Stale installation: dumpsys identity changed during the experiment")
        return path, state


def experiment(args, report):
    report["stage"] = "local-apk-guards"
    info = apk_info(args.apk.resolve(), args.expected_apk_sha256.lower(), args.aapt2)
    report["apk"] = info
    device = Device(args.adb, args.serial)
    report["stage"] = "device-guards"
    require(device.run("get-state") == "device", "Explicit target is not online")
    sdk = device.run("shell", "getprop", "ro.build.version.sdk")
    require(sdk.isdigit() and 26 <= int(sdk) <= 34, "Supported Android API range is 26-34 only")
    require(info["abi"] in device.run("shell", "getprop", "ro.product.cpu.abilist").split(","),
            "Device does not support the APK ABI")
    report["api"] = int(sdk)
    report["stage"] = "before"
    path, before = device.snapshot(info, info["sha256"])
    report["before"] = before
    require(all(row["status"] == "verify" and row["reason"] == "install" for row in before["art"]),
            "Stale ART state: this separate arm must start at verify / install")
    report["stage"] = "pre-broadcast-guards"
    _, checked = device.snapshot(info, info["sha256"], path, before["identity"])
    require(checked == before, "ART state changed before INSTALL_PROFILE")
    report["stage"] = "install-profile-broadcast"
    broadcast = device.run("shell", "am", "broadcast", "--user", "0", "-a", ACTION,
                           "-n", PACKAGE + "/" + RECEIVER, timeout=120)
    result = re.findall(r"(?m)^Broadcast completed: result=(-?\d+)(?:,.*)?$", broadcast)
    report["broadcast_results"] = result
    require(result == ["1"], "INSTALL_PROFILE did not report RESULT_INSTALL_SUCCESS (1)")
    report["stage"] = "pre-compile-guards"
    _, checked = device.snapshot(info, info["sha256"], path, before["identity"])
    report["after_broadcast"] = checked
    require(checked["art"] == before["art"], "ART state changed independently before compilation")
    report["stage"] = "compile-speed-profile"
    try:
        compiled = device.run("shell", "cmd", "package", "compile", "-m", "speed-profile", "-f",
                              PACKAGE, timeout=600)
    except GuardError as error:
        report["compile_error"] = str(error)
        compiled = None
    report["compile_reported_success"] = compiled == "Success"
    report["stage"] = "after"
    _, after = device.snapshot(info, info["sha256"], path, before["identity"])
    report["after"] = after
    require(report["compile_reported_success"], "Compile command did not report Success")
    require(all(row["status"] == "speed-profile" and row["reason"] == "cmdline" for row in after["art"]),
            "Compile unverified: dumpsys must show speed-profile / cmdline for the primary APK")
    report["stage"] = "verified-test-art-arm"
    report["verified"] = True


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, epilog=(
        "Separate A/B arm only; does not install APKs, launch/stop apps, clear data or reset ART. "
        "Start each arm from a normal adb -s TARGET install -r of its Play test APK. "
        "Requires user 0, API 26-34, single ABI, readable installed APK hash and scoped dumpsys ART. "
        "Broadcast can initialize the test app; existing runtime/JIT profiles are not cleared. "
        "Failures after broadcast may leave test ART changed; no rollback is attempted. "
        "Success proves ART status, not performance, profile provenance or production behavior. "
        "Private save hashes are not inspected; availability is unknown, never assumed empty."))
    parser.add_argument("-s", "--serial", required=True, help="Explicit adb target; never defaults")
    parser.add_argument("--apk", required=True, type=Path, help="Local single-ABI Play test APK")
    parser.add_argument("--expected-apk-sha256", required=True, help="Expected local AND installed APK SHA-256")
    parser.add_argument("--out", required=True, type=Path, help="New evidence JSON strictly under build-logs/")
    parser.add_argument("--adb", type=Path, default=SDK / "platform-tools" / "adb.exe")
    parser.add_argument("--aapt2", type=Path, default=SDK / "build-tools" / "35.0.0" / "aapt2.exe")
    args = parser.parse_args(argv)
    if not re.fullmatch(r"[A-Za-z0-9_.:\-]+", args.serial):
        parser.error("Invalid explicit target")
    if not re.fullmatch(r"[0-9a-fA-F]{64}", args.expected_apk_sha256):
        parser.error("Expected APK SHA-256 must be exactly 64 hexadecimal characters")
    out = args.out.resolve()
    if not out.is_relative_to(LOG_ROOT.resolve()) or not out.parent.is_dir() or out.suffix != ".json":
        parser.error("Evidence must be a new .json file inside an existing build-logs/ directory")
    report = {"package": PACKAGE, "arm": "manual-test-install-profile-speed-profile", "verified": False,
              "save_hashes": "not inspected; availability unknown", "serial": "explicit target; not recorded"}
    try:
        with out.open("x", encoding="utf-8") as stream:
            try:
                experiment(args, report)
            except (GuardError, OSError, zipfile.BadZipFile) as error:
                report["error"] = str(error) if isinstance(error, GuardError) else "Local evidence or APK read failed"
            except KeyboardInterrupt:
                report["error"] = "Interrupted; any completed test-only mutation is not rolled back"
            finally:
                json.dump(report, stream, indent=2)
                stream.write("\n")
    except OSError:
        print("ERROR: evidence file cannot be created; existing files are never overwritten", file=sys.stderr)
        return 1
    if not report["verified"]:
        print("ERROR: " + report.get("error", "Unverified experiment") + " (stage " + report.get("stage", "unknown") + ")",
              file=sys.stderr)
        return 1
    print("Verified TEST-ONLY ART speed-profile / cmdline; evidence: " + out.relative_to(ROOT).as_posix())
    return 0


if __name__ == "__main__":
    sys.exit(main())
