# -*- coding: utf-8 -*-
"""
사용자가 준 리소스 zip 들 (assets/<네임스페이스>/...) 을 리소스팩에 그대로 합침 (2026-12-04, 97 워커 · 98 대나무)
같은 네임스페이스 폴더가 이미 있으면 통째로 바꿈. 각 zip 의 pack.mcmeta 는 쓰지 않음.

사용 : python -I add_assets_rp.py <기존 팩.zip> <새 팩.zip> <푼 폴더1> [<푼 폴더2> ...]
"""
import os
import sys
import zipfile


def main():
    src, dst, *dirs = sys.argv[1:]
    files = {}
    spaces = set()
    for d in dirs:
        base = os.path.join(d, 'assets')
        for ns in os.listdir(base):
            spaces.add(ns)
        for root, _, fs in os.walk(base):
            for fn in fs:
                p = os.path.join(root, fn)
                files[os.path.relpath(p, d).replace(os.sep, '/')] = open(p, 'rb').read()
    with zipfile.ZipFile(src) as zi, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as zo:
        for it in zi.infolist():
            parts = it.filename.split('/')
            if len(parts) > 2 and parts[0] == 'assets' and parts[1] in spaces:
                continue
            zo.writestr(it, zi.read(it.filename))
        for name, data in sorted(files.items()):
            zo.writestr(name, data)
    print('namespaces', sorted(spaces), 'files', len(files))


if __name__ == '__main__':
    main()
