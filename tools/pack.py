"""Prepare motè a: rekonprese pake python/ffmpeg yo epi fè fichye yt-dlp la."""
import glob, re, stat, sys, zipfile
from pathlib import Path

SKIP = re.compile(r'(\.a$|\.h$|/include/|/pkgconfig/|/share/(man|doc|info)/|/__pycache__/|/(test|tests|idlelib|tkinter|turtledemo|ensurepip|lib2to3)/)')

def repack(src, dst):
    links = []
    with zipfile.ZipFile(src) as z, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as o:
        for i in z.infolist():
            if i.is_dir() or SKIP.search('/' + i.filename): continue
            if stat.S_ISLNK(i.external_attr >> 16): links.append(i.filename + '\t' + z.read(i).decode())
            else: o.writestr(zipfile.ZipInfo(i.filename), z.read(i), zipfile.ZIP_DEFLATED, 9)
        o.writestr('__symlinks__', '\n'.join(links) + '\n')

def ytdlp(wheels, out, ver):
    with open(out, 'wb') as f:
        f.write(b'#!/usr/bin/env python3\n')
        with zipfile.ZipFile(f, 'a', zipfile.ZIP_DEFLATED, compresslevel=9) as o:
            o.writestr('__main__.py', 'import yt_dlp\nyt_dlp.main()\n')
            for w in glob.glob(wheels + '/*.whl'):
                with zipfile.ZipFile(w) as z:
                    for n in z.namelist():
                        if n.startswith(('yt_dlp/', 'yt_dlp_ejs/')): o.writestr(n, z.read(n))
    w = glob.glob(wheels + '/yt_dlp-*.whl')[0]
    v = Path(w).name.split('-')[1]
    Path(ver).write_text('.'.join(p.zfill(2) for p in v.split('.')))

if sys.argv[1] == 'repack': repack(*sys.argv[2:4])
else: ytdlp(*sys.argv[2:5])
