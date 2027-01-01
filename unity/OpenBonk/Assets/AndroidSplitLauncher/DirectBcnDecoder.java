// SPDX-License-Identifier: GPL-3.0-or-later
package com.megabonk.launcher;

/** Clean-room pure-Java BC1 (DXT1), BC3 (DXT5), and BC7 to RGBA32 block decoder. */
final class DirectBcnDecoder {

    static byte[] decode(byte[] src, int width, int height, int unityFormat) {
        if (unityFormat == 10) return decodeBc1(src, width, height);
        if (unityFormat == 12) return decodeBc3(src, width, height);
        if (unityFormat == 25) return decodeBc7(src, width, height);
        throw new IllegalArgumentException("Unsupported BCn format: " + unityFormat);
    }

    static int blockSize(int unityFormat) {
        if (unityFormat == 10) return 8;
        if (unityFormat == 12 || unityFormat == 25) return 16;
        throw new IllegalArgumentException("Unsupported BCn format: " + unityFormat);
    }

    private static int u16le(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static int u32le(byte[] b, int off) {
        return (b[off] & 0xFF)
                | ((b[off + 1] & 0xFF) << 8)
                | ((b[off + 2] & 0xFF) << 16)
                | ((b[off + 3] & 0xFF) << 24);
    }

    private static byte[] decodeBc1(byte[] src, int width, int height) {
        byte[] dst = new byte[width * height * 4];
        int bxCount = (width + 3) >> 2;
        int byCount = (height + 3) >> 2;
        int[] r = new int[4], g = new int[4], bl = new int[4], a = new int[4];
        int pos = 0;
        for (int by = 0; by < byCount; by++) {
            for (int bx = 0; bx < bxCount; bx++) {
                if (pos + 8 > src.length) return dst;
                int c0 = u16le(src, pos);
                int c1 = u16le(src, pos + 2);
                int bits = u32le(src, pos + 4);
                pos += 8;

                r[0] = ((c0 >> 11) & 31) * 255 / 31;
                g[0] = ((c0 >> 5) & 63) * 255 / 63;
                bl[0] = (c0 & 31) * 255 / 31;
                a[0] = 255;

                r[1] = ((c1 >> 11) & 31) * 255 / 31;
                g[1] = ((c1 >> 5) & 63) * 255 / 63;
                bl[1] = (c1 & 31) * 255 / 31;
                a[1] = 255;

                if (c0 > c1) {
                    r[2] = (2 * r[0] + r[1] + 1) / 3;
                    g[2] = (2 * g[0] + g[1] + 1) / 3;
                    bl[2] = (2 * bl[0] + bl[1] + 1) / 3;
                    a[2] = 255;
                    r[3] = (r[0] + 2 * r[1] + 1) / 3;
                    g[3] = (g[0] + 2 * g[1] + 1) / 3;
                    bl[3] = (bl[0] + 2 * bl[1] + 1) / 3;
                    a[3] = 255;
                } else {
                    r[2] = (r[0] + r[1]) >> 1;
                    g[2] = (g[0] + g[1]) >> 1;
                    bl[2] = (bl[0] + bl[1]) >> 1;
                    a[2] = 255;
                    r[3] = 0; g[3] = 0; bl[3] = 0; a[3] = 0;
                }

                for (int py = 0; py < 4; py++) {
                    int y = (by << 2) + py;
                    if (y >= height) continue;
                    int rowBase = y * width;
                    for (int px = 0; px < 4; px++) {
                        int x = (bx << 2) + px;
                        int idx = (bits >>> (((py << 2) + px) << 1)) & 3;
                        if (x < width) {
                            int out = (rowBase + x) << 2;
                            dst[out] = (byte) r[idx];
                            dst[out + 1] = (byte) g[idx];
                            dst[out + 2] = (byte) bl[idx];
                            dst[out + 3] = (byte) a[idx];
                        }
                    }
                }
            }
        }
        return dst;
    }

    private static byte[] decodeBc3(byte[] src, int width, int height) {
        byte[] dst = new byte[width * height * 4];
        int bxCount = (width + 3) >> 2;
        int byCount = (height + 3) >> 2;
        int[] r = new int[4], g = new int[4], bl = new int[4], al = new int[8];
        int pos = 0;
        for (int by = 0; by < byCount; by++) {
            for (int bx = 0; bx < bxCount; bx++) {
                if (pos + 16 > src.length) return dst;
                int a0 = src[pos] & 0xFF;
                int a1 = src[pos + 1] & 0xFF;
                long abits = 0L;
                for (int k = 0; k < 6; k++) abits |= ((long) (src[pos + 2 + k] & 0xFF)) << (k * 8);
                al[0] = a0;
                al[1] = a1;
                if (a0 > a1) {
                    al[2] = (6 * a0 + 1 * a1 + 3) / 7;
                    al[3] = (5 * a0 + 2 * a1 + 3) / 7;
                    al[4] = (4 * a0 + 3 * a1 + 3) / 7;
                    al[5] = (3 * a0 + 4 * a1 + 3) / 7;
                    al[6] = (2 * a0 + 5 * a1 + 3) / 7;
                    al[7] = (1 * a0 + 6 * a1 + 3) / 7;
                } else {
                    al[2] = (4 * a0 + 1 * a1 + 2) / 5;
                    al[3] = (3 * a0 + 2 * a1 + 2) / 5;
                    al[4] = (2 * a0 + 3 * a1 + 2) / 5;
                    al[5] = (1 * a0 + 4 * a1 + 2) / 5;
                    al[6] = 0;
                    al[7] = 255;
                }

                int c0 = u16le(src, pos + 8);
                int c1 = u16le(src, pos + 10);
                int cbits = u32le(src, pos + 12);
                pos += 16;

                r[0] = ((c0 >> 11) & 31) * 255 / 31;
                g[0] = ((c0 >> 5) & 63) * 255 / 63;
                bl[0] = (c0 & 31) * 255 / 31;
                r[1] = ((c1 >> 11) & 31) * 255 / 31;
                g[1] = ((c1 >> 5) & 63) * 255 / 63;
                bl[1] = (c1 & 31) * 255 / 31;
                r[2] = (2 * r[0] + r[1] + 1) / 3;
                g[2] = (2 * g[0] + g[1] + 1) / 3;
                bl[2] = (2 * bl[0] + bl[1] + 1) / 3;
                r[3] = (r[0] + 2 * r[1] + 1) / 3;
                g[3] = (g[0] + 2 * g[1] + 1) / 3;
                bl[3] = (bl[0] + 2 * bl[1] + 1) / 3;

                for (int py = 0; py < 4; py++) {
                    int y = (by << 2) + py;
                    if (y >= height) continue;
                    int rowBase = y * width;
                    for (int px = 0; px < 4; px++) {
                        int x = (bx << 2) + px;
                        int pIdx = (py << 2) + px;
                        int ci = (cbits >>> (pIdx << 1)) & 3;
                        int ai = (int) ((abits >>> (pIdx * 3)) & 7L);
                        if (x < width) {
                            int out = (rowBase + x) << 2;
                            dst[out] = (byte) r[ci];
                            dst[out + 1] = (byte) g[ci];
                            dst[out + 2] = (byte) bl[ci];
                            dst[out + 3] = (byte) al[ai];
                        }
                    }
                }
            }
        }
        return dst;
    }

    // --- Clean-room BC7 decoder (Khronos Data Format Specification v1.3, modes 0..7) ---

    private static final int[] BC7_NS = {3, 2, 3, 2, 1, 1, 1, 2};
    private static final int[] BC7_PB = {4, 6, 6, 6, 0, 0, 0, 6};
    private static final int[] BC7_RB = {0, 0, 0, 0, 2, 2, 0, 0};
    private static final int[] BC7_ISB = {0, 0, 0, 0, 1, 0, 0, 0};
    private static final int[] BC7_CB = {4, 6, 5, 7, 5, 7, 7, 5};
    private static final int[] BC7_AB = {0, 0, 0, 0, 6, 8, 7, 5};
    private static final int[] BC7_EPB = {1, 0, 0, 1, 0, 0, 1, 1};
    private static final int[] BC7_SPB = {0, 1, 0, 0, 0, 0, 0, 0};
    private static final int[] BC7_IB = {3, 3, 2, 2, 2, 2, 4, 2};
    private static final int[] BC7_IB2 = {0, 0, 0, 0, 3, 2, 0, 0};

    private static final int[] W2 = {0, 21, 43, 64};
    private static final int[] W3 = {0, 9, 18, 27, 37, 46, 55, 64};
    private static final int[] W4 = {0, 4, 9, 13, 17, 21, 26, 30, 34, 38, 43, 47, 51, 55, 60, 64};

    // 64 2-subset partitions (2 bits per texel, 16 texels -> 32-bit int)
    private static final int[] PART2 = {
        0x50505050, 0x40404040, 0x54545454, 0x54505040, 0x50404000, 0x55545450, 0x55545040, 0x54504000,
        0x50400000, 0x55555450, 0x55544000, 0x54400000, 0x55555440, 0x55550000, 0x55555500, 0x55000000,
        0x55150100, 0x00004054, 0x15010000, 0x00405054, 0x00004050, 0x15050100, 0x05010000, 0x40505054,
        0x00404050, 0x05010100, 0x14141414, 0x05155054, 0x00141555, 0x15155454, 0x15000054, 0x55151500,
        0x15151515, 0x01155555, 0x00011555, 0x01010515, 0x54500000, 0x00005054, 0x50505454, 0x01011515,
        0x15150100, 0x00001515, 0x00000115, 0x55540000, 0x00005554, 0x15141415, 0x15151500, 0x00151515,
        0x01151500, 0x00011505, 0x01050501, 0x00010505, 0x05050100, 0x01050500, 0x05050101, 0x05010105,
        0x01010505, 0x50500505, 0x05055050, 0x14144141, 0x41411414, 0x11111111, 0x44444444, 0x50055005
    };
    private static final int[] ANCHOR2 = {
        15,15,15,15,15,15,15,15,15,15,15,15,15,15,15,15,
        15, 2, 8, 2, 2, 8, 8,15, 2, 8, 2, 2, 8, 8, 2, 2,
        15,15, 6, 8, 2, 8,15,15, 2, 8, 2, 2, 2,15,15, 6,
         6, 2, 6, 8,15,15, 2, 2,15,15,15,15,15, 2, 2,15
    };
    // 64 3-subset partitions (2 bits per texel, 16 texels -> 32-bit int)
    private static final int[] PART3 = {
        0xaa685050, 0x6a5a5040, 0x5a5a4200, 0x5450a0a8, 0xa5a50000, 0xa0a05050, 0x5555a0a0, 0x5a5a5050,
        0xaa550000, 0xaa555500, 0xaaaa5500, 0x90909090, 0x94949494, 0xa4a4a4a4, 0xa9a59450, 0x2a0a4250,
        0xa5945040, 0x0a425054, 0xa5a5a500, 0x55a0a0a0, 0xa8a85454, 0x6a6a4040, 0xa4a45000, 0x1a1a0500,
        0x0050a4a4, 0xaaa59090, 0x14696914, 0x69691400, 0xa08585a0, 0xaa821414, 0x50a4a450, 0x6a5a0200,
        0xa9a58000, 0x5090a0a8, 0xa8a09050, 0x24242424, 0x00aa5500, 0x24924924, 0x24499224, 0x50a50a50,
        0x500aa550, 0xaaaa4444, 0x66660000, 0xa5a0a5a0, 0x50a050a0, 0x69286928, 0x44aaaa44, 0x66666600,
        0xaa444444, 0x54a854a8, 0x95809580, 0x96969600, 0xa85454a8, 0x80959580, 0xaa141414, 0x96960000,
        0xaaaa1414, 0xa05050a0, 0xa0a5a5a0, 0x96000000, 0x40804080, 0xa9a8a9a8, 0xaaaaaa44, 0x2a4a5254
    };
    private static final int[] ANCHOR3A = {
        3, 3,15,15, 8, 3,15,15, 8, 8, 6, 6, 6, 5, 3, 3,
        3, 3, 8,15, 3, 3, 6,10, 5, 8, 8, 6, 8, 5,15,15,
        8,15, 3, 5, 6,10, 8,15,15, 3,15, 5,15,15,15,15,
        3,15, 5, 5, 5, 8, 5,10, 5,10, 8,13,15,12, 3, 3
    };
    private static final int[] ANCHOR3B = {
        15, 8, 8, 3,15,15, 3, 8,15,15,15,15,15,15,15, 8,
        15, 8,15, 3,15, 8,15, 8, 3,15, 6,10,15,15,10, 8,
        15, 3,15,10,10, 8, 9,10, 6,15, 8,15, 3, 6, 6, 8,
        15, 3,15,15,15,15,15,15,15,15,15,15, 3,15,15, 8
    };

    private static int readBits(byte[] b, int off, int[] bitPos, int count) {
        int val = 0;
        int bp = bitPos[0];
        for (int i = 0; i < count; i++) {
            int byteIdx = off + (bp >> 3);
            int bitIdx = bp & 7;
            val |= ((b[byteIdx] >>> bitIdx) & 1) << i;
            bp++;
        }
        bitPos[0] = bp;
        return val;
    }

    private static int unquant(int v, int bits) {
        v <<= (8 - bits);
        return v | (v >>> bits);
    }

    private static int interp(int e0, int e1, int idx, int ibits) {
        int w = ibits == 2 ? W2[idx] : (ibits == 3 ? W3[idx] : W4[idx]);
        return ((64 - w) * e0 + w * e1 + 32) >>> 6;
    }

    private static byte[] decodeBc7(byte[] src, int width, int height) {
        byte[] dst = new byte[width * height * 4];
        int bxCount = (width + 3) >> 2;
        int byCount = (height + 3) >> 2;
        int[] bp = new int[1];
        int[][] ep = new int[6][4];
        int[] pbits = new int[6];
        int pos = 0;
        for (int by = 0; by < byCount; by++) {
            for (int bx = 0; bx < bxCount; bx++) {
                if (pos + 16 > src.length) return dst;
                int b0 = src[pos] & 0xFF;
                int mode = 0;
                while (mode < 8 && ((b0 >>> mode) & 1) == 0) mode++;
                if (mode >= 8) { pos += 16; continue; }

                bp[0] = mode + 1;
                int ns = BC7_NS[mode];
                int part = BC7_PB[mode] > 0 ? readBits(src, pos, bp, BC7_PB[mode]) : 0;
                int rot = BC7_RB[mode] > 0 ? readBits(src, pos, bp, BC7_RB[mode]) : 0;
                int isel = BC7_ISB[mode] > 0 ? readBits(src, pos, bp, BC7_ISB[mode]) : 0;
                int cb = BC7_CB[mode], ab = BC7_AB[mode];
                int numEp = ns * 2;
                for (int c = 0; c < 3; c++)
                    for (int i = 0; i < numEp; i++) ep[i][c] = readBits(src, pos, bp, cb);
                for (int i = 0; i < numEp; i++)
                    ep[i][3] = ab > 0 ? readBits(src, pos, bp, ab) : 255;

                int cbTotal = cb;
                int abTotal = ab;
                if (BC7_EPB[mode] > 0) {
                    for (int i = 0; i < numEp; i++) pbits[i] = readBits(src, pos, bp, 1);
                    cbTotal++; if (ab > 0) abTotal++;
                    for (int i = 0; i < numEp; i++) {
                        for (int c = 0; c < 3; c++) ep[i][c] = (ep[i][c] << 1) | pbits[i];
                        if (ab > 0) ep[i][3] = (ep[i][3] << 1) | pbits[i];
                    }
                } else if (BC7_SPB[mode] > 0) {
                    for (int s = 0; s < ns; s++) {
                        int p = readBits(src, pos, bp, 1);
                        pbits[s * 2] = p; pbits[s * 2 + 1] = p;
                    }
                    cbTotal++;
                    for (int i = 0; i < numEp; i++)
                        for (int c = 0; c < 3; c++) ep[i][c] = (ep[i][c] << 1) | pbits[i];
                }
                for (int i = 0; i < numEp; i++) {
                    for (int c = 0; c < 3; c++) ep[i][c] = unquant(ep[i][c], cbTotal);
                    if (ab > 0) ep[i][3] = unquant(ep[i][3], abTotal);
                }

                int ib = BC7_IB[mode], ib2 = BC7_IB2[mode];
                int[] idx1 = new int[16];
                int[] idx2 = new int[16];
                for (int p = 0; p < 16; p++) {
                    boolean anchor = (p == 0)
                            || (ns == 2 && p == ANCHOR2[part])
                            || (ns == 3 && (p == ANCHOR3A[part] || p == ANCHOR3B[part]));
                    idx1[p] = readBits(src, pos, bp, anchor ? ib - 1 : ib);
                }
                if (ib2 > 0) {
                    for (int p = 0; p < 16; p++)
                        idx2[p] = readBits(src, pos, bp, p == 0 ? ib2 - 1 : ib2);
                }

                for (int py = 0; py < 4; py++) {
                    int y = (by << 2) + py;
                    if (y >= height) continue;
                    int rowBase = y * width;
                    for (int px = 0; px < 4; px++) {
                        int x = (bx << 2) + px;
                        if (x >= width) continue;
                        int p = (py << 2) + px;
                        int s = 0;
                        if (ns == 2) s = (PART2[part] >>> (p * 2)) & 3;
                        else if (ns == 3) s = (PART3[part] >>> (p * 2)) & 3;
                        int e0 = s * 2, e1 = s * 2 + 1;
                        int cIdx = (ib2 > 0 && isel == 1) ? idx2[p] : idx1[p];
                        int cBits = (ib2 > 0 && isel == 1) ? ib2 : ib;
                        int aIdx = ib2 > 0 ? (isel == 1 ? idx1[p] : idx2[p]) : idx1[p];
                        int aBits = ib2 > 0 ? (isel == 1 ? ib : ib2) : ib;

                        int rv = interp(ep[e0][0], ep[e1][0], cIdx, cBits);
                        int gv = interp(ep[e0][1], ep[e1][1], cIdx, cBits);
                        int bv = interp(ep[e0][2], ep[e1][2], cIdx, cBits);
                        int av = ab > 0 ? interp(ep[e0][3], ep[e1][3], aIdx, aBits) : 255;
                        if (rot == 1) { int t = av; av = rv; rv = t; }
                        else if (rot == 2) { int t = av; av = gv; gv = t; }
                        else if (rot == 3) { int t = av; av = bv; bv = t; }

                        int out = (rowBase + x) << 2;
                        dst[out] = (byte) rv;
                        dst[out + 1] = (byte) gv;
                        dst[out + 2] = (byte) bv;
                        dst[out + 3] = (byte) av;
                    }
                }
                pos += 16;
            }
        }
        return dst;
    }

    private DirectBcnDecoder() {}
}
