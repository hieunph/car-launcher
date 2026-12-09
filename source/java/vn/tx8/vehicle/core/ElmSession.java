package vn.tx8.vehicle.core;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Prompt-delimited, bounded ELM327 transaction engine shared by RFCOMM and test streams. */
public final class ElmSession {
    public interface Port extends Closeable {InputStream input() throws IOException;OutputStream output() throws IOException;}
    private static final Set<String> INIT=new HashSet<>(Arrays.asList("ATI","ATE0","ATL0","ATS0","ATH0","ATSP0","ATST64","ATAT1","ATRV"));
    private final Port port; private final long timeoutMs;
    public ElmSession(Port port,long timeoutMs){this.port=port;this.timeoutMs=timeoutMs;}
    public synchronized String command(String command) throws IOException,InterruptedException {
        return exchange(command,timeoutMs);
    }
    private synchronized String exchange(String command,long timeout) throws IOException,InterruptedException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
        if(!INIT.contains(command)){if(!command.matches("01[0-9A-F]{2}"))throw new IllegalArgumentException("Only read requests allowed");ElmProtocol.request(Integer.parseInt(command.substring(2),16));}
        InputStream in=port.input();OutputStream out=port.output();
        int discarded=0;while(in.available()>0){in.read();if(++discarded>8192)throw new IOException("Unbounded stale response");}
        out.write((command+"\r").getBytes(StandardCharsets.US_ASCII));out.flush();
        StringBuilder response=new StringBuilder();long deadline=System.nanoTime()+timeout*1000000L;
        while(System.nanoTime()<deadline){if(Thread.currentThread().isInterrupted())throw new InterruptedException();if(in.available()>0){int b=in.read();if(b<0)throw new EOFException();if(b=='>')return response.toString();if(b>=9&&b<127)response.append((char)b);if(response.length()>8192)throw new IOException("ELM response too large");}else Thread.sleep(10);}
        throw new InterruptedIOException("ELM response timed out");
    }
    public Set<Integer> initialize() throws IOException,InterruptedException {
        String identity=command("ATI");if(identity.trim().isEmpty()||identity.contains("UNABLE"))throw new IOException("No adapter response");
        for(String c:new String[]{"ATE0","ATL0","ATS0","ATH0","ATST64","ATAT1","ATSP0"})command(c);
        String first=exchange("0100",Math.max(12000,timeoutMs));if(ElmProtocol.payload(first,0,4)==null)throw new IOException("ECU chưa phản hồi; kiểm tra khóa điện và adapter");
        Set<Integer> supported=ElmProtocol.supported(first,0);
        if(supported.contains(0x20)){supported.addAll(ElmProtocol.supported(command("0120"),0x20));if(supported.contains(0x40))supported.addAll(ElmProtocol.supported(command("0140"),0x40));}
        supported.retainAll(ElmProtocol.PIDS.keySet());return supported;
    }
}
