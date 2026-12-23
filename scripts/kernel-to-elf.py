#!/usr/bin/env python3
"""把 boot.img 里解压出的 arm64 内核 Image + kallsyms 包装成带符号的 ELF，
方便 llvm-objdump / Hopper / REA 按符号名反汇编。
用法: kernel-to-elf.py Image kallsyms.txt Image.elf
  kallsyms.txt 格式: 每行 "<addr-hex> <type> <name>"（root 后 cat /proc/kallsyms，kptr_restrict=0）
"""
import struct, sys
img_path, kallsyms_path, out_path = sys.argv[1:4]
img = open(img_path, 'rb').read()
syms = []; rt = None
for l in open(kallsyms_path):
    p = l.split()
    if len(p) >= 3:
        a = int(p[0], 16)
        if p[2] == '_text': rt = a
        syms.append((a, p[1], p[2]))
BASE = 0xffffffc010000000          # 链接基址（相对即可）
shstr = b'\0.text\0.symtab\0.strtab\0.shstrtab\0'
strtab = bytearray(b'\0'); symtab = bytearray(24)
for a, t, n in syms:
    info = (1 << 4) | (2 if t in 'tT' else 1 if t in 'dDrRbB' else 0)
    off = len(strtab); strtab += n.encode() + b'\0'
    symtab += struct.pack('<IBBHQQ', off, info, 0, 1, BASE + (a - rt), 0)
img_off = 0x1000
sym_off = img_off + len(img); str_off = sym_off + len(symtab)
shstr_off = str_off + len(strtab); shdrs_off = (shstr_off + len(shstr) + 7) & ~7
eh = struct.pack('<16sHHIQQQIHHHHHH', b'\x7fELF\x02\x01\x01' + b'\0' * 9, 2, 183, 1,
                 BASE + 0x1000, 64, shdrs_off, 0, 64, 56, 1, 64, 5, 4)
ph = struct.pack('<IIQQQQQQ', 1, 7, img_off, BASE, BASE, len(img), len(img), 0x1000)
sh = lambda n, t, fl, ad, o, sz, lk, inf, al, es: struct.pack('<IIQQQQIIQQ', n, t, fl, ad, o, sz, lk, inf, al, es)
shdrs = (sh(0,0,0,0,0,0,0,0,0,0) + sh(1,1,7,BASE,img_off,len(img),0,0,0x1000,0)
       + sh(7,2,0,0,sym_off,len(symtab),3,1,8,24) + sh(15,3,0,0,str_off,len(strtab),0,0,1,0)
       + sh(23,3,0,0,shstr_off,len(shstr),0,0,1,0))
with open(out_path, 'wb') as f:
    f.write(eh); f.write(ph); f.write(b'\0' * (img_off - 120)); f.write(img)
    f.write(symtab); f.write(strtab); f.write(shstr)
    f.write(b'\0' * (shdrs_off - (shstr_off + len(shstr)))); f.write(shdrs)
print(f'wrote {out_path}: {len(syms)} symbols')
