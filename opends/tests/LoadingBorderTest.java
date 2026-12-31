// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class LoadingBorderTest {
    private static final String ASSET = "assets/bin/Data/sharedassets1.assets";

    public static void main(String[] args) throws Exception {
        byte[] blocks = new byte[4096];
        for (int i = 0; i < blocks.length; i++) blocks[i] = (byte)(i ^ (i >> 6));
        byte[] file = new byte[192 + 4220];
        ByteBuffer b = ByteBuffer.wrap(file);
        b.putInt(8, 22).putInt(20, 128).putLong(24, file.length).putLong(32, 192);
        b.position(48); b.order(ByteOrder.LITTLE_ENDIAN);
        b.put("2023.2.22f1".getBytes(StandardCharsets.US_ASCII)).put((byte)0);
        b.putInt(13).put((byte)0).putInt(1).putInt(28);
        b.position(b.position() + 19);
        b.putInt(1);
        b.position((b.position() + 3) & ~3);
        b.putLong(17).putLong(0).putInt(4220).putInt(0);
        b.position(192);
        b.putInt(10).put("BorderOnly".getBytes(StandardCharsets.US_ASCII));
        b.putInt(192 + 20,64).putInt(192 + 24,64).putInt(192 + 28,4096);
        b.putInt(192 + 36,47).putInt(192 + 40,1).putInt(192 + 104,4096);
        b.position(192 + 108); b.put(blocks);
        if (!Arrays.equals(blocks, load(file,0)) || !Arrays.equals(blocks,load(file,257)))
            throw new AssertionError("Split and unsplit texture reads must preserve all ETC2 blocks");
        b.putInt(192 + 36,4);
        if (load(file,257) != null) throw new AssertionError("Unexpected format accepted");
        b.putInt(192 + 36,47); b.put(192 + 4,(byte)'X');
        if (load(file,0) != null) throw new AssertionError("Unrelated texture accepted");
        b.order(ByteOrder.BIG_ENDIAN).putInt(20,Integer.MAX_VALUE);
        if (load(file,0) != null) throw new AssertionError("Invalid metadata length accepted");
        checkPanelSet();
        System.out.println("Panel borders, buttons and split minimap texture tests passed");
    }

    private static void checkPanelSet() throws Exception {
        String[] names={"Unrelated", "BorderOnly", "MyButton", "MyButtonNew", "BorderWindow", "MyButtonOverlay", "MinimapBorder"};
        int[] sides={64,64,64,32,64,64,256};
        int data=512,end=data;
        for(int i=0;i<names.length;i++)end+=((names[i].length()+7)&~3)+108+sides[i]*sides[i];
        byte[] file=new byte[end];
        ByteBuffer b=ByteBuffer.wrap(file);
        b.putInt(8,22).putInt(20,data-48).putLong(24,end).putLong(32,data);
        b.position(48);b.order(ByteOrder.LITTLE_ENDIAN);
        b.put("2023.2.22f1".getBytes(StandardCharsets.US_ASCII)).put((byte)0);
        b.putInt(13).put((byte)0).putInt(1).putInt(28);
        b.position(b.position()+19);b.putInt(names.length);
        int record=(b.position()+3)&~3,offset=0;
        for(int i=0;i<names.length;i++) {
            int fields=(names[i].length()+7)&~3,bytes=sides[i]*sides[i],size=fields+108+bytes;
            b.position(record+i*24);
            b.putLong(i+1).putLong(offset).putInt(size).putInt(0);
            int start=data+offset;
            b.position(start);b.putInt(names[i].length()).put(names[i].getBytes(StandardCharsets.US_ASCII));
            int base=start+fields;
            b.putInt(base+4,sides[i]).putInt(base+8,sides[i]).putInt(base+12,bytes);
            b.putInt(base+20,47).putInt(base+24,1).putInt(base+88,bytes);
            Arrays.fill(file,base+92,base+92+bytes,(byte)(10+i));
            offset+=size;
        }
        String[] wanted=Arrays.copyOfRange(names,1,names.length);
        for(int chunk:new int[]{0,4001}) {
            Map<String,byte[]> blocks=read(file,chunk,wanted);
            if(blocks.size()!=wanted.length)throw new AssertionError("Incomplete panel texture set");
            for(int i=1;i<names.length;i++) {
                byte[] image=blocks.get(names[i]);
                byte[] expected=new byte[sides[i]*sides[i]];Arrays.fill(expected,(byte)(10+i));
                if(!Arrays.equals(image,expected))throw new AssertionError(names[i]);
            }
        }
    }

    private static byte[] load(byte[] data,int chunk) throws Exception {
        return read(data,chunk,"BorderOnly").get("BorderOnly");
    }
    private static Map<String,byte[]> read(byte[] data,int chunk,String... names) throws Exception {
        Path path=Files.createTempFile("opends-border-", ".zip");
        try {
            try (ZipOutputStream out=new ZipOutputStream(Files.newOutputStream(path))) {
                int stride = chunk == 0 ? data.length : chunk;
                for (int offset=0; offset<data.length; offset+=stride) {
                    out.putNextEntry(new ZipEntry(chunk == 0 ? ASSET : ASSET+".split"+offset/stride));
                    out.write(data,offset,Math.min(stride,data.length-offset));
                    out.closeEntry();
                }
            }
            try (ZipFile zip=new ZipFile(path.toFile())) { return OpenDsPanelTextures.read(zip,ASSET,names); }
        } finally { Files.deleteIfExists(path); }
    }
}
