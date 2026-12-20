"""Check the files produced by Gradle before uploading them to GitHub."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import zipfile


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def verify_report(path, suite):
    report = json.loads(path.read_text(encoding="utf-8"))
    expected = f"minefantasy2:{suite}" if suite else "minefantasy2"
    require(report["configuration"]["tests"] == expected, f"Expected a report for {expected}")
    counts = report["counts"]
    require(report["status"] == "passed" and report["exitCode"] == 0, "Horizon-QA run failed")
    require(counts["passed"] > 0, "No passing tests")
    for key in ("failed", "timedOut", "incomplete", "diagnosticErrors"):
        require(counts[key] == 0, f"{key} = {counts[key]}")
    if suite:
        selected = [test for test in report["tests"] if test["classname"] == expected]
        require(selected and all(test["status"] == "passed" for test in selected),
                f"{suite} missing, skipped or failed")
    print(f'{counts["passed"]} passed, {counts["skipped"]} skipped')


def verify_mod(jar, version):
    with zipfile.ZipFile(jar) as archive:
        info, = json.loads(archive.read("mcmod.info"))
        require(info["modid"] == "minefantasy2" and info["mcversion"] == "1.7.10", "Wrong mod or game")
        require(info["version"] == version, "mcmod.info version mismatch")
        require("unimixins" in info["requiredMods"], "Missing UniMixins requirement")
        manifest = archive.read("META-INF/MANIFEST.MF")
        require(b"FMLCorePlugin: minefantasy.mf2.coremod.MineFantasyCore" in manifest, "Missing coremod")
        config = json.loads(archive.read("mixins.minefantasy2.json"))
        require(json.loads(archive.read(config["refmap"]))["mappings"], "Empty Mixin refmap")
        for entry in archive.namelist():
            if not entry.endswith(".class"):
                continue
            require(entry.startswith("minefantasy/") and "/gametest/" not in entry and not entry.endswith("Test.class"),
                    f"Unexpected class in release: {entry}")
            data = archive.read(entry)
            require(data[:4] == b"\xca\xfe\xba\xbe" and int.from_bytes(data[6:8], "big") <= 52,
                    f"Not compatible with Java 8: {entry}")
        for name in ("MineFantasyII", "integration/nei/NEIConfig"):
            data = archive.read(f"minefantasy/mf2/{name}.class")
            require(b"@VERSION@" not in data and version.encode() in data, f"Wrong version in {name}")


def package(tag, destination):
    script = Path("build.gradle.kts").read_text(encoding="utf-8")
    match = re.search(r'^version = "([0-9]+(?:\.[0-9]+)+[a-z]?)"$', script, re.MULTILINE)
    require(match, "Expected a numeric project version, optionally followed by a letter")
    version = match[1]
    require(tag is None or tag == version, f"Tag {tag} does not match project version {version}")
    base = Path("build/libs") / f"MineFantasyII-{version}"
    jars = [Path(f"{base}{suffix}.jar") for suffix in ("", "-dev", "-sources", "-javadoc")]
    verify_mod(jars[0], version)
    with zipfile.ZipFile(jars[2]) as sources:
        tags = sources.read("minefantasy/mf2/minefantasy2/Tags.java")
        require(f'VERSION = "{version}"'.encode() in tags, "Missing generated source version")
    destination.mkdir(parents=True, exist_ok=True)
    require(not any(destination.iterdir()), f"Choose an empty staging directory: {destination}")
    hashes = []
    for jar in jars:
        with zipfile.ZipFile(jar) as archive:
            require(archive.testzip() is None, f"Corrupt archive: {jar}")
        shutil.copyfile(jar, destination / jar.name)
        hashes.append(f"{hashlib.sha256(jar.read_bytes()).hexdigest()}  {jar.name}\n")
    (destination / "SHA256SUMS").write_bytes("".join(hashes).encode("ascii"))
    print(f"Verified MineFantasyII {version} and staged {len(jars)} archives")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    report = commands.add_parser("report")
    report.add_argument("path", type=Path)
    report.add_argument("--suite")
    jars = commands.add_parser("package")
    jars.add_argument("--tag")
    jars.add_argument("--destination", type=Path, default=Path("build/release"))
    args = parser.parse_args()
    if args.command == "report":
        verify_report(args.path, args.suite)
    else:
        package(args.tag, args.destination)
