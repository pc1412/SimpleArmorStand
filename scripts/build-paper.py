#!/usr/bin/env python3
"""Compile against an already prepared Paper installation; no API stubs or downloads."""
from pathlib import Path
import os
import shutil
import subprocess
import sys

if len(sys.argv) != 5:
    sys.exit("Usage: build-paper.py PAPER_SERVER_DIRECTORY JETBRAINS_ANNOTATIONS_JAR WORLDGUARD_JAR WORLDEDIT_JAR")
root = Path(__file__).resolve().parent.parent
server = Path(sys.argv[1]).resolve()
annotations = Path(sys.argv[2]).resolve()
extras = [Path(p).resolve() for p in sys.argv[3:]]
if not all(p.is_file() for p in extras):
    sys.exit("WorldGuard and WorldEdit JARs are required for compilation only.")
libraries = sorted((server / "libraries").rglob("*.jar"))
api = [p for p in libraries if p.name == "paper-api-26.4.1.build.94-beta.jar"]
if len(api) != 1 or not annotations.is_file():
    sys.exit("Exact Paper API build 94 and annotations JAR are required.")
home = os.environ.get("JAVA_HOME")
exe_suffix = ".exe" if os.name == "nt" else ""
javac = str(Path(home) / "bin" / ("javac" + exe_suffix)) if home else "javac"
jar = str(Path(home) / "bin" / ("jar" + exe_suffix)) if home else "jar"
build = root / "build"
classes = build / "classes"
if classes.exists():
    shutil.rmtree(classes)
classes.mkdir(parents=True)
source = sorted((root / "src" / "main" / "java").rglob("*.java"))
# Argument file avoids operating-system command length limits.
def quote(p):
    return '"' + str(p).replace("\\", "\\\\").replace('"','\\"') + '"'
classpath = os.pathsep.join(map(str,[*libraries,annotations,*extras]))
args = build / "javac.args"
args.write_text("\n".join(["--release","25","-encoding","UTF-8","-cp",quote(classpath),"-d",quote(classes),*[quote(f) for f in source]]),encoding="utf-8")
subprocess.run([javac,"@"+str(args)],check=True)
shutil.copytree(root / "src" / "main" / "resources",classes,dirs_exist_ok=True)
out = build / "SimpleArmorStand-1.1.0.jar"
subprocess.run([jar,"--create","--file",str(out),"-C",str(classes),"."],check=True)
print(out)
