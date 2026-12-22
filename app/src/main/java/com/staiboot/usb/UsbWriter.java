package com.staiboot.usb;

import android.hardware.usb.*;
import android.content.ContentResolver;
import android.net.Uri;
import java.io.*;
import java.nio.*;
import java.security.MessageDigest;
import java.util.Arrays;

final class UsbWriter implements Closeable {
    interface Progress { void update(int percent, String phase); }
    private final UsbDeviceConnection conn;
    private final UsbInterface iface;
    private final UsbEndpoint in, out;
    private int tag = 0;
    private long blocks;
    private static final int SECTOR = 512, CHUNK = 16384, TIMEOUT = 15000;

    UsbWriter(UsbManager manager, UsbDevice device) throws IOException {
        UsbInterface found = null;
        UsbEndpoint a = null, b = null;
        for (int i=0; i<device.getInterfaceCount(); i++) {
            UsbInterface f = device.getInterface(i);
            if (f.getInterfaceClass()!=8 || f.getInterfaceSubclass()!=6 || f.getInterfaceProtocol()!=0x50) continue;
            UsbEndpoint input=null, output=null;
            for (int j=0; j<f.getEndpointCount(); j++) {
                UsbEndpoint e=f.getEndpoint(j);
                if (e.getType()!=UsbConstants.USB_ENDPOINT_XFER_BULK) continue;
                if (e.getDirection()==UsbConstants.USB_DIR_IN) input=e; else output=e;
            }
            if (input!=null && output!=null) { found=f; a=input; b=output; break; }
        }
        if (found==null) throw new IOException("USB mass storage BOT interface not found");
        iface=found; in=a; out=b;
        conn=manager.openDevice(device);
        if (conn==null) throw new IOException("Cannot open USB device");
        if (!conn.claimInterface(iface, false)) { conn.close(); throw new IOException("USB is busy. Eject it in Android and reconnect."); }
    }
    private static ByteBuffer le(int n) { return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN); }
    // USB bulk transfers are allowed to complete in more than one packet-sized call.
    // Loop until the entire BOT payload is transferred; never treat a short transfer as success.
    private void send(byte[] b) throws IOException {
        int offset = 0;
        while (offset < b.length) {
            int n = conn.bulkTransfer(out, b, offset, b.length - offset, TIMEOUT);
            if (n <= 0) throw new IOException("USB write timed out or device disconnected");
            offset += n;
        }
    }
    private void receive(byte[] b) throws IOException {
        int offset = 0;
        while (offset < b.length) {
            int n = conn.bulkTransfer(in, b, offset, b.length - offset, TIMEOUT);
            if (n <= 0) throw new IOException("USB read timed out or device disconnected");
            offset += n;
        }
    }
    private byte[] command(byte[] cdb, byte[] data, boolean read) throws IOException {
        int id=++tag, length=data==null?0:data.length;
        ByteBuffer cbw=le(31);
        cbw.putInt(0x43425355).putInt(id).putInt(length).put((byte)(read?0x80:0)).put((byte)0).put((byte)cdb.length);
        cbw.put(cdb); send(cbw.array());
        if(length>0) { if(read) receive(data); else send(data); }
        byte[] status=new byte[13]; receive(status);
        ByteBuffer csw=ByteBuffer.wrap(status).order(ByteOrder.LITTLE_ENDIAN);
        if(csw.getInt()!=0x53425355 || csw.getInt()!=id || csw.getInt()!=0 || csw.get()!=0)
            throw new IOException("USB command failed; operation stopped");
        return data;
    }
    long capacity() throws IOException {
        byte[] b=command(new byte[]{0x25,0,0,0,0,0,0,0,0,0},new byte[8],true);
        ByteBuffer r=ByteBuffer.wrap(b).order(ByteOrder.BIG_ENDIAN);
        long last=Integer.toUnsignedLong(r.getInt()); long size=Integer.toUnsignedLong(r.getInt());
        if(size!=SECTOR || last==0xffffffffL) throw new IOException("Only 512-byte sectors and capacity below 2 TiB are supported");
        blocks=last+1; return blocks*SECTOR;
    }
    private byte[] rw(boolean write,long lba,int count,byte[] data) throws IOException {
        if(count<1 || count>32 || lba+count>blocks) throw new IOException("Invalid block range");
        ByteBuffer c=ByteBuffer.allocate(10).order(ByteOrder.BIG_ENDIAN);
        c.put((byte)(write?0x2a:0x28)).put((byte)0).putInt((int)lba).put((byte)0).putShort((short)count).put((byte)0);
        return command(c.array(),data,!write);
    }
    void write(ContentResolver resolver, Uri image, long size, Progress progress) throws Exception {
        long capacity=capacity();
        if (size <= 0) throw new IOException("Image size is empty or unknown");
        if (size > capacity) throw new IOException("Image is larger than the selected USB drive");
        if ((capacity / SECTOR) == 0) throw new IOException("USB drive reported an invalid capacity");
        MessageDigest expected=MessageDigest.getInstance("SHA-256");
        long offset=0, lba=0;
        try(InputStream input=resolver.openInputStream(image)) {
            if(input==null) throw new IOException("Cannot open image");
            while(offset<size) {
                int n=(int)Math.min(CHUNK,size-offset);
                byte[] buf=new byte[((n+SECTOR-1)/SECTOR)*SECTOR];
                int pos=0;
                while (pos < n) {
                    int got = input.read(buf, pos, n - pos);
                    if (got < 0) throw new EOFException("Image ended before the reported file size");
                    if (got == 0) continue;
                    pos += got;
                }
                expected.update(buf,0,n);
                rw(true,lba,buf.length/SECTOR,buf);
                lba+=buf.length/SECTOR; offset+=n;
                progress.update((int)(offset*50/size),"Writing");
            }
        }
        command(new byte[]{0x35,0,0,0,0,0,0,0,0,0},null,false);
        byte[] hash=expected.digest();
        MessageDigest actual=MessageDigest.getInstance("SHA-256");
        offset=0; lba=0;
        while(offset<size) {
            int n=(int)Math.min(CHUNK,size-offset);
            int length=((n+SECTOR-1)/SECTOR)*SECTOR;
            byte[] buf=rw(false,lba,length/SECTOR,new byte[length]);
            actual.update(buf,0,n); offset+=n; lba+=length/SECTOR;
            progress.update(50+(int)(offset*50/size),"Verifying");
        }
        if(!Arrays.equals(hash,actual.digest())) throw new IOException("Verification failed");
        progress.update(100,"Verified");
    }
    public void close() { conn.releaseInterface(iface); conn.close(); }
}
