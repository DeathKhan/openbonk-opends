// SPDX-License-Identifier: GPL-3.0-or-later
package com.megabonk.launcher;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Clean-room Unity 2023.2 SerializedFile (v22) reader/writer and UnityFS bundle platform patcher. */
final class DirectUnitySerializedFile {

    static final int CLASS_SHADER = 48;
    static final int CLASS_TEXTURE2D = 28;
    static final int CLASS_COMPUTE_SHADER = 72;
    static final int CLASS_AUDIO_CLIP = 83;
    static final int CLASS_CUBEMAP = 89;
    static final int CLASS_MONO_BEHAVIOUR = 114;
    static final int CLASS_MONO_SCRIPT = 115;

    static final class SerializedType {
        int classId;
        boolean isStripped;
        short scriptTypeIndex;
        byte[] scriptId; // 16 bytes if classId == 114 or scriptTypeIndex >= 0
        byte[] oldTypeHash; // 16 bytes
        int[] typeDependencies; // optional when enableTypeTree is false? No, only in refTypes
    }

    static final class ObjectEntry {
        long pathId;
        long origByteStart;
        int origByteSize;
        long byteStart;
        int byteSize;
        int typeId;
        int classId;
        byte[] data; // non-null if loaded/modified in memory; null means stream from source or spill file
        long spillOffset = -1L;
        int spillSize;
    }

    static final class ScriptTypeRef {
        int fileIndex;
        long pathId;
    }

    static final class FileExternal {
        String tempEmpty;
        byte[] guid; // 16 bytes
        int type;
        String path;
    }

    int version;
    byte endian;
    String unityVersion;
    int targetPlatform;
    boolean enableTypeTree;
    final List<SerializedType> types = new ArrayList<>();
    final List<ObjectEntry> objects = new ArrayList<>();
    final List<ScriptTypeRef> scriptTypes = new ArrayList<>();
    final List<FileExternal> externals = new ArrayList<>();
    long origDataOffset;
    byte[] trailingMeta; // refTypes + userInformation verbatim

    static DirectUnitySerializedFile parse(byte[] raw) throws IOException {
        DirectUnitySerializedFile sf = parseHeaderAndMeta(raw, raw.length);
        for (ObjectEntry o : sf.objects) {
            int absStart = (int) (sf.origDataOffset + o.origByteStart);
            o.data = Arrays.copyOfRange(raw, absStart, absStart + o.origByteSize);
        }
        return sf;
    }

    /** Parses only header + metadata from disk without loading 288 MB of object payloads into RAM. */
    static DirectUnitySerializedFile parseFromFile(RandomAccessFile raf) throws IOException {
        byte[] hdr = new byte[48];
        raf.seek(0);
        raf.readFully(hdr);
        ByteBuffer be = ByteBuffer.wrap(hdr).order(ByteOrder.BIG_ENDIAN);
        int ver = be.getInt(8);
        if (ver != 22) throw new IOException("Unsupported SerializedFile version: " + ver);
        long metaSize = be.getInt(20) & 0xFFFFFFFFL;
        if (metaSize > 64L * 1024 * 1024) throw new IOException("Metadata too large: " + metaSize);
        byte[] prefix = new byte[(int) (48 + metaSize)];
        System.arraycopy(hdr, 0, prefix, 0, 48);
        raf.readFully(prefix, 48, (int) metaSize);
        return parseHeaderAndMeta(prefix, raf.length());
    }

    byte[] readObjectData(RandomAccessFile raf, ObjectEntry o) throws IOException {
        if (o.data != null) return o.data;
        byte[] b = new byte[o.origByteSize];
        raf.seek(origDataOffset + o.origByteStart);
        raf.readFully(b);
        return b;
    }

    private static DirectUnitySerializedFile parseHeaderAndMeta(byte[] raw, long totalFileLen) throws IOException {
        DirectUnitySerializedFile sf = new DirectUnitySerializedFile();
        ByteBuffer be = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);
        sf.version = be.getInt(8);
        if (sf.version != 22) {
            throw new IOException("Unsupported SerializedFile version: " + sf.version);
        }
        sf.endian = raw[16];
        long metaSize = be.getInt(20) & 0xFFFFFFFFL;
        long fileSize = be.getLong(24);
        sf.origDataOffset = be.getLong(32);
        int metaStart = 48;
        int metaEnd = (int) (metaStart + metaSize);
        if (fileSize > totalFileLen || metaEnd > raw.length) {
            throw new IOException("Truncated SerializedFile");
        }

        ByteBuffer buf = ByteBuffer.wrap(raw).order(sf.endian == 0 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        buf.position(metaStart);

        sf.unityVersion = readCString(buf);
        sf.targetPlatform = buf.getInt();
        sf.enableTypeTree = buf.get() != 0;
        if (sf.enableTypeTree) {
            throw new IOException("Unexpected enableTypeTree=true in player data");
        }

        int typeCount = buf.getInt();
        for (int i = 0; i < typeCount; i++) {
            SerializedType t = new SerializedType();
            t.classId = buf.getInt();
            t.isStripped = buf.get() != 0;
            t.scriptTypeIndex = buf.getShort();
            if (t.classId == CLASS_MONO_BEHAVIOUR || t.scriptTypeIndex >= 0) {
                t.scriptId = new byte[16];
                buf.get(t.scriptId);
            }
            t.oldTypeHash = new byte[16];
            buf.get(t.oldTypeHash);
            sf.types.add(t);
        }

        int objCount = buf.getInt();
        for (int i = 0; i < objCount; i++) {
            align4(buf);
            ObjectEntry o = new ObjectEntry();
            o.pathId = buf.getLong();
            o.origByteStart = buf.getLong();
            o.origByteSize = buf.getInt();
            o.byteStart = o.origByteStart;
            o.byteSize = o.origByteSize;
            o.typeId = buf.getInt();
            o.classId = sf.types.get(o.typeId).classId;
            sf.objects.add(o);
        }

        int stCount = buf.getInt();
        for (int i = 0; i < stCount; i++) {
            ScriptTypeRef st = new ScriptTypeRef();
            st.fileIndex = buf.getInt();
            align4(buf);
            st.pathId = buf.getLong();
            sf.scriptTypes.add(st);
        }

        int extCount = buf.getInt();
        for (int i = 0; i < extCount; i++) {
            FileExternal e = new FileExternal();
            e.tempEmpty = readCString(buf);
            e.guid = new byte[16];
            buf.get(e.guid);
            e.type = buf.getInt();
            e.path = readCString(buf);
            sf.externals.add(e);
        }

        int rem = metaEnd - buf.position();
        sf.trailingMeta = rem > 0 ? Arrays.copyOfRange(raw, buf.position(), metaEnd) : new byte[0];
        return sf;
    }

    private byte[] buildHeaderAndMeta(long[] outDataOffset, long[] outTotalSize) throws IOException {
        long rel = 0;
        for (ObjectEntry o : objects) {
            rel = (rel + 7L) & ~7L;
            o.byteStart = rel;
            o.byteSize = (o.data != null) ? o.data.length : (o.spillOffset >= 0 ? o.spillSize : o.origByteSize);
            rel += o.byteSize;
        }
        long dataTotal = rel;

        ByteArrayOutputStream metaOut = new ByteArrayOutputStream(65536);
        boolean le = (endian == 0);
        writeCString(metaOut, unityVersion);
        writeInt(metaOut, targetPlatform, le);
        metaOut.write(enableTypeTree ? 1 : 0);

        writeInt(metaOut, types.size(), le);
        for (SerializedType t : types) {
            writeInt(metaOut, t.classId, le);
            metaOut.write(t.isStripped ? 1 : 0);
            writeShort(metaOut, t.scriptTypeIndex, le);
            if (t.scriptId != null) metaOut.write(t.scriptId);
            metaOut.write(t.oldTypeHash);
        }

        writeInt(metaOut, objects.size(), le);
        for (ObjectEntry o : objects) {
            align4Out(metaOut);
            writeLong(metaOut, o.pathId, le);
            writeLong(metaOut, o.byteStart, le);
            writeInt(metaOut, o.byteSize, le);
            writeInt(metaOut, o.typeId, le);
        }

        writeInt(metaOut, scriptTypes.size(), le);
        for (ScriptTypeRef st : scriptTypes) {
            writeInt(metaOut, st.fileIndex, le);
            align4Out(metaOut);
            writeLong(metaOut, st.pathId, le);
        }

        writeInt(metaOut, externals.size(), le);
        for (FileExternal e : externals) {
            writeCString(metaOut, e.tempEmpty);
            metaOut.write(e.guid);
            writeInt(metaOut, e.type, le);
            writeCString(metaOut, e.path);
        }

        metaOut.write(trailingMeta);
        byte[] metaBytes = metaOut.toByteArray();

        long dataOffset = 48L + metaBytes.length;
        if (dataOffset < 4096) dataOffset = 4096;
        dataOffset = (dataOffset + 15L) & ~15L;
        long totalSize = dataOffset + dataTotal;
        outDataOffset[0] = dataOffset;
        outTotalSize[0] = totalSize;

        byte[] prefix = new byte[(int) dataOffset];
        ByteBuffer hdr = ByteBuffer.wrap(prefix, 0, 48).order(ByteOrder.BIG_ENDIAN);
        hdr.putInt(0, 0);
        hdr.putInt(4, 0);
        hdr.putInt(8, version);
        hdr.putInt(12, 0);
        prefix[16] = endian;
        hdr.putInt(20, metaBytes.length);
        hdr.putLong(24, totalSize);
        hdr.putLong(32, dataOffset);
        hdr.putLong(40, 0L);
        System.arraycopy(metaBytes, 0, prefix, 48, metaBytes.length);
        return prefix;
    }

    /** Streams the converted SerializedFile directly into a STORED ZipEntry without large heap allocation. */
    void writeStoredToZip(RandomAccessFile srcRaf, RandomAccessFile spillRaf, java.util.zip.ZipOutputStream zos, String entryName) throws IOException {
        long[] dataOffRef = new long[1];
        long[] totalRef = new long[1];
        byte[] prefix = buildHeaderAndMeta(dataOffRef, totalRef);
        long totalSize = totalRef[0];

        // Pass 1: CRC32
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(prefix);
        byte[] zeros = new byte[8];
        byte[] ioBuf = new byte[65536];
        long cur = 0;
        for (ObjectEntry o : objects) {
            if (o.byteStart > cur) {
                crc.update(zeros, 0, (int) (o.byteStart - cur));
                cur = o.byteStart;
            }
            if (o.data != null) {
                crc.update(o.data);
            } else {
                RandomAccessFile rf = (o.spillOffset >= 0) ? spillRaf : srcRaf;
                rf.seek((o.spillOffset >= 0) ? o.spillOffset : (origDataOffset + o.origByteStart));
                int rem = (o.spillOffset >= 0) ? o.spillSize : o.origByteSize;
                while (rem > 0) {
                    int n = rf.read(ioBuf, 0, Math.min(ioBuf.length, rem));
                    if (n < 0) throw new EOFException("Unexpected EOF streaming object");
                    crc.update(ioBuf, 0, n);
                    rem -= n;
                }
            }
            cur += o.byteSize;
        }

        // Pass 2: write STORED entry
        java.util.zip.ZipEntry ze = new java.util.zip.ZipEntry(entryName);
        ze.setMethod(java.util.zip.ZipEntry.STORED);
        ze.setSize(totalSize);
        ze.setCompressedSize(totalSize);
        ze.setCrc(crc.getValue());
        ze.setTime(0L);
        zos.putNextEntry(ze);
        zos.write(prefix);
        cur = 0;
        for (ObjectEntry o : objects) {
            if (o.byteStart > cur) {
                zos.write(zeros, 0, (int) (o.byteStart - cur));
                cur = o.byteStart;
            }
            if (o.data != null) {
                zos.write(o.data);
            } else {
                RandomAccessFile rf = (o.spillOffset >= 0) ? spillRaf : srcRaf;
                rf.seek((o.spillOffset >= 0) ? o.spillOffset : (origDataOffset + o.origByteStart));
                int rem = (o.spillOffset >= 0) ? o.spillSize : o.origByteSize;
                while (rem > 0) {
                    int n = rf.read(ioBuf, 0, Math.min(ioBuf.length, rem));
                    if (n < 0) throw new EOFException("Unexpected EOF streaming object");
                    zos.write(ioBuf, 0, n);
                    rem -= n;
                }
            }
            cur += o.byteSize;
        }
        zos.closeEntry();
    }

    byte[] save() throws IOException {
        long[] dataOffRef = new long[1];
        long[] totalRef = new long[1];
        byte[] prefix = buildHeaderAndMeta(dataOffRef, totalRef);
        long totalSize = totalRef[0];
        if (totalSize > Integer.MAX_VALUE) {
            throw new IOException("SerializedFile exceeds 2GB: " + totalSize);
        }
        byte[] out = new byte[(int) totalSize];
        System.arraycopy(prefix, 0, out, 0, prefix.length);
        for (ObjectEntry o : objects) {
            System.arraycopy(o.data, 0, out, (int) (dataOffRef[0] + o.byteStart), o.byteSize);
        }
        return out;
    }

    int findExternalIndex(String path) {
        for (int i = 0; i < externals.size(); i++) {
            if (path.equals(externals.get(i).path)) return i + 1;
        }
        return -1;
    }

    // --- UnityFS localization bundle platform patcher (19/24 -> 13) ---

    static byte[] patchUnityFsBundlePlatform(byte[] bundle, int newPlatform) throws IOException {
        ByteBuffer be = ByteBuffer.wrap(bundle).order(ByteOrder.BIG_ENDIAN);
        String sig = readCString(be);
        if (!"UnityFS".equals(sig)) throw new IOException("Not UnityFS: " + sig);
        int bver = be.getInt();
        String playerVer = readCString(be);
        String engineVer = readCString(be);
        int sizePos = be.position();
        long totalSize = be.getLong();
        int compInfoSize = be.getInt();
        int uncompInfoSize = be.getInt();
        int flags = be.getInt();

        int headerEnd = be.position();
        if ((flags & 0x200) != 0) headerEnd = (headerEnd + 15) & ~15;

        int compType = flags & 0x3F;
        boolean infoAtEnd = (flags & 0x80) != 0;
        int infoPos = infoAtEnd ? (int) (totalSize - compInfoSize) : headerEnd;
        byte[] infoRaw = decompressBlock(bundle, infoPos, compInfoSize, uncompInfoSize, compType);

        ByteBuffer ib = ByteBuffer.wrap(infoRaw).order(ByteOrder.BIG_ENDIAN);
        ib.position(16); // skip 16-byte hash
        int blockCount = ib.getInt();
        int[] blockUncomp = new int[blockCount];
        int[] blockComp = new int[blockCount];
        int[] blockFlags = new int[blockCount];
        int totalUncomp = 0;
        for (int i = 0; i < blockCount; i++) {
            blockUncomp[i] = ib.getInt();
            blockComp[i] = ib.getInt();
            blockFlags[i] = ib.getShort() & 0xFFFF;
            totalUncomp += blockUncomp[i];
        }
        int nodeCount = ib.getInt();
        long[] nodeOff = new long[nodeCount];
        long[] nodeSize = new long[nodeCount];
        int[] nodeFlags = new int[nodeCount];
        String[] nodePath = new String[nodeCount];
        for (int i = 0; i < nodeCount; i++) {
            nodeOff[i] = ib.getLong();
            nodeSize[i] = ib.getLong();
            nodeFlags[i] = ib.getInt();
            nodePath[i] = readCString(ib);
        }

        int dataStart = infoAtEnd ? headerEnd : ((infoPos + compInfoSize + 15) & ~15);
        byte[] allData = new byte[totalUncomp];
        int srcPos = dataStart;
        int dstPos = 0;
        for (int i = 0; i < blockCount; i++) {
            byte[] dec = decompressBlock(bundle, srcPos, blockComp[i], blockUncomp[i], blockFlags[i] & 0x3F);
            System.arraycopy(dec, 0, allData, dstPos, dec.length);
            srcPos += blockComp[i];
            dstPos += dec.length;
        }

        // Patch targetPlatform in each SerializedFile node inside the bundle
        for (int i = 0; i < nodeCount; i++) {
            if ((nodeFlags[i] & 4) == 0) continue; // not a serialized file
            int off = (int) nodeOff[i];
            int sz = (int) nodeSize[i];
            if (off + 48 >= allData.length || off + sz > allData.length) continue;
            ByteBuffer nbe = ByteBuffer.wrap(allData, off, sz).order(ByteOrder.BIG_ENDIAN);
            int ver = nbe.getInt(off + 8);
            if (ver != 22) continue;
            byte end = allData[off + 16];
            int p = off + 48;
            while (p < off + sz && allData[p] != 0) p++;
            p++; // past null terminator of unityVersion
            if (p + 4 <= off + sz) {
                ByteBuffer nb = ByteBuffer.wrap(allData).order(end == 0 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
                nb.putInt(p, newPlatform);
            }
        }

        // Repack as clean uncompressed UnityFS (bundles are only 3-35 KB each)
        ByteArrayOutputStream newInfo = new ByteArrayOutputStream(256);
        newInfo.write(new byte[16]); // zero hash
        writeInt(newInfo, 1, false); // 1 block
        writeInt(newInfo, allData.length, false);
        writeInt(newInfo, allData.length, false);
        writeShort(newInfo, (short) 0, false); // uncompressed
        writeInt(newInfo, nodeCount, false);
        for (int i = 0; i < nodeCount; i++) {
            writeLong(newInfo, nodeOff[i], false);
            writeLong(newInfo, nodeSize[i], false);
            writeInt(newInfo, nodeFlags[i], false);
            writeCString(newInfo, nodePath[i]);
        }
        byte[] newInfoBytes = newInfo.toByteArray();

        int newInfoStart = headerEnd;
        int newDataStart = (newInfoStart + newInfoBytes.length + 15) & ~15;
        int newTotal = newDataStart + allData.length;
        byte[] out = new byte[newTotal];
        System.arraycopy(bundle, 0, out, 0, newInfoStart);
        ByteBuffer ob = ByteBuffer.wrap(out).order(ByteOrder.BIG_ENDIAN);
        ob.putLong(sizePos, newTotal);
        ob.putInt(sizePos + 8, newInfoBytes.length);
        ob.putInt(sizePos + 12, newInfoBytes.length);
        ob.putInt(sizePos + 16, 0x240); // blocksInfoAtStart, uncompressed, padHeader
        System.arraycopy(newInfoBytes, 0, out, newInfoStart, newInfoBytes.length);
        System.arraycopy(allData, 0, out, newDataStart, allData.length);
        return out;
    }

    private static byte[] decompressBlock(byte[] src, int off, int compSize, int uncompSize, int compType) throws IOException {
        if (compType == 0) {
            return Arrays.copyOfRange(src, off, off + uncompSize);
        }
        if (compType == 2 || compType == 3) {
            return lz4Decompress(src, off, compSize, uncompSize);
        }
        throw new IOException("Unsupported UnityFS compression type: " + compType);
    }

    static byte[] lz4Decompress(byte[] src, int srcOff, int srcLen, int dstLen) throws IOException {
        byte[] dst = new byte[dstLen];
        int s = srcOff, sEnd = srcOff + srcLen, d = 0;
        while (s < sEnd) {
            int token = src[s++] & 0xFF;
            int litLen = token >>> 4;
            if (litLen == 15) {
                int b;
                do { b = src[s++] & 0xFF; litLen += b; } while (b == 255);
            }
            System.arraycopy(src, s, dst, d, litLen);
            s += litLen;
            d += litLen;
            if (s >= sEnd) break;
            int matchOff = (src[s] & 0xFF) | ((src[s + 1] & 0xFF) << 8);
            s += 2;
            int matchLen = (token & 0x0F) + 4;
            if (matchLen == 19) {
                int b;
                do { b = src[s++] & 0xFF; matchLen += b; } while (b == 255);
            }
            int mPos = d - matchOff;
            for (int i = 0; i < matchLen; i++) {
                dst[d++] = dst[mPos++];
            }
        }
        if (d != dstLen) throw new IOException("LZ4 size mismatch: " + d + " != " + dstLen);
        return dst;
    }

    static String readCString(ByteBuffer b) {
        int start = b.position();
        while (b.get() != 0) {}
        int len = b.position() - start - 1;
        return new String(b.array(), b.arrayOffset() + start, len, StandardCharsets.UTF_8);
    }

    static void align4(ByteBuffer b) {
        int rem = b.position() & 3;
        if (rem != 0) b.position(b.position() + (4 - rem));
    }

    static void align4Out(ByteArrayOutputStream out) {
        int rem = out.size() & 3;
        for (int i = rem; rem != 0 && i < 4; i++) out.write(0);
    }

    static void writeCString(ByteArrayOutputStream out, String s) throws IOException {
        out.write(s.getBytes(StandardCharsets.UTF_8));
        out.write(0);
    }

    static void writeShort(ByteArrayOutputStream out, short v, boolean le) {
        if (le) { out.write(v & 0xFF); out.write((v >>> 8) & 0xFF); }
        else { out.write((v >>> 8) & 0xFF); out.write(v & 0xFF); }
    }

    static void writeInt(ByteArrayOutputStream out, int v, boolean le) {
        if (le) {
            out.write(v & 0xFF); out.write((v >>> 8) & 0xFF);
            out.write((v >>> 16) & 0xFF); out.write((v >>> 24) & 0xFF);
        } else {
            out.write((v >>> 24) & 0xFF); out.write((v >>> 16) & 0xFF);
            out.write((v >>> 8) & 0xFF); out.write(v & 0xFF);
        }
    }

    static void writeLong(ByteArrayOutputStream out, long v, boolean le) {
        if (le) {
            for (int i = 0; i < 8; i++) out.write((int) ((v >>> (i * 8)) & 0xFF));
        } else {
            for (int i = 7; i >= 0; i--) out.write((int) ((v >>> (i * 8)) & 0xFF));
        }
    }

    static String readAlignedString(byte[] data, int[] posRef) {
        int p = posRef[0];
        int len = (data[p] & 0xFF) | ((data[p + 1] & 0xFF) << 8)
                | ((data[p + 2] & 0xFF) << 16) | ((data[p + 3] & 0xFF) << 24);
        String s = new String(data, p + 4, len, StandardCharsets.UTF_8);
        posRef[0] = p + 4 + ((len + 3) & ~3);
        return s;
    }
}
