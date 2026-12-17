import os, re, subprocess, sys

info = open(r"C:/Users/Admin/Desktop/Retrobit-keys/retrobit-upload-BILGI.txt", encoding="utf-8", errors="ignore").read()
env = dict(os.environ)
for line in info.splitlines():
    s = line.strip()
    if s.startswith("RETROBIT_STORE_FILE="):
        env["RETROBIT_STORE_FILE"] = s.split("=", 1)[1].strip()
    elif s.startswith("RETROBIT_KEY_ALIAS="):
        env["RETROBIT_KEY_ALIAS"] = s.split("=", 1)[1].strip()
    elif s.startswith("Parola") and ":" in s:
        pw = s.split(":", 1)[1].strip()
        env["RETROBIT_STORE_PASSWORD"] = pw
        env["RETROBIT_KEY_PASSWORD"] = pw

transcript_path = r"C:/Users/Admin/.qoder/projects/C--Users-Admin-Desktop-RetroPro/d7ecd1fc-d7d1-4125-9f16-cc8a7c823641.jsonl"
if os.path.exists(transcript_path):
    transcript = open(transcript_path, encoding="utf-8", errors="ignore").read()
    m = re.search(r"key='(MII[A-Za-z0-9+/=]{300,})'", transcript)
    if m:
        env["RETROBIT_BILLING_KEY"] = m.group(1)

missing = [k for k in ("RETROBIT_STORE_FILE", "RETROBIT_KEY_ALIAS", "RETROBIT_STORE_PASSWORD", "RETROBIT_BILLING_KEY") if not env.get(k)]
print("missing:", missing)

tasks = sys.argv[1:]
cmd = [r"C:/Users/Admin/Desktop/RetroPro/Retrobit/gradlew.bat", "-p", r"C:/Users/Admin/Desktop/RetroPro/Retrobit", *tasks, "--no-daemon", "--no-parallel", "--max-workers=1", "--console=plain"]
with open(r"C:/Users/Admin/Desktop/RetroPro/Retrobit/build-logs/signed-build.log", "wb") as log:
    p = subprocess.run(cmd, env=env, stdout=log, stderr=subprocess.STDOUT)
print("exit=", p.returncode)
sys.exit(p.returncode)
