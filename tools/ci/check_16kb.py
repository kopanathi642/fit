"""Google Play needs every native library to load on phones with 16 KB memory pages. Checks all .so files in an APK or AAB."""
import struct, sys, zipfile
bad = 0; seen = 0
for f in sys.argv[1:]:
    for i in zipfile.ZipFile(f).infolist():
        if not i.filename.endswith('.so') or not any(a in i.filename for a in ('arm64-v8a', 'x86_64')): continue
        d = zipfile.ZipFile(f).read(i); seen += 1; off, = struct.unpack_from('<Q', d, 32); size, num = struct.unpack_from('<HH', d, 54)
        al = [struct.unpack_from('<Q', d, off + k * size + 48)[0] for k in range(num) if struct.unpack_from('<I', d, off + k * size)[0] == 1]
        ok = min(al) >= 16384; bad += not ok; print('ok ' if ok else 'BAD', i.filename, min(al), f'{i.file_size >> 10} KB')
print(f'{seen} libraries checked, {bad} not ready for 16 KB pages'); sys.exit(1 if bad or not seen else 0)
