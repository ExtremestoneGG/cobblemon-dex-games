package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Bounded line protocol for the pinned, local Gen3Recomp build. No arbitrary user commands. */
final class Gen3Protocol {
    private static final String IMAGE = "{\"ok\":true,\"w\":240,\"h\":160,\"data\":\"";
    private static final Pattern AUDIO = Pattern.compile(
            "\\{\"ok\":true,\"rate\":(32768|65536),\"count\":(\\d{1,4}),\"samples_generated\":\\d+,\"data\":\"");
    private static final Pattern FRAME = Pattern.compile("\"frame\":(\\d+)");
    private final InputStream in;
    private final OutputStream out;
    private final byte[] packet = new byte[240 * 160 * 6 + 256];
    private final byte[] buffer = new byte[32768];
    private int head, tail;

    Gen3Protocol(InputStream in, OutputStream out) {
        this.in = in;
        this.out = out;
    }

    private int readLine(int limit) throws IOException {
        int size = 0;
        for (;;) {
            if (head == tail) {
                tail = in.read(buffer);
                head = 0;
                if (tail < 0) throw new EOFException("Gen3Recomp desconectado");
            }
            int start = head;
            while (head < tail && buffer[head] != '\n') head++;
            int len = head - start;
            if (len > limit - size) throw new IOException("Resposta grande demais");
            System.arraycopy(buffer, start, packet, size, len);
            size += len;
            if (head < tail) {
                head++;
                return size;
            }
        }
    }

    private void send(String commands) throws IOException {
        out.write((commands + "\n").getBytes(StandardCharsets.US_ASCII));
    }

    private String reply() throws IOException {
        String response = new String(packet, 0, readLine(1024), StandardCharsets.US_ASCII);
        if (!response.startsWith("{\"ok\":true,") || !response.endsWith("}"))
            throw new IOException("Resposta inválida do motor: " + response);
        return response;
    }

    void hello() throws IOException {
        send("{\"cmd\":\"ping\"}");
        if (!reply().equals("{\"ok\":true,\"who\":\"gbarecomp_native\"}"))
            throw new IOException("Motor desconhecido");
    }

    long advance(int count, int buttons, boolean video) throws IOException {
        if (count < 1 || count > 600 || (buttons & ~1023) != 0) throw new IllegalArgumentException();
        // Keep all three requests in one packet. The motor advances only on request.
        send("{\"cmd\":\"run_frames\",\"n\":" + count + ",\"keyinput\":" + (buttons ^ 1023)
                + "}\n" + (video ? "{\"cmd\":\"screenshot\"}\n" : "")
                + "{\"cmd\":\"audio_samples\",\"count\":4096}");
        String response = reply();
        if (!response.contains("\"frames\":" + count + ",")) throw new IOException("Avanço incompleto");
        return frameNumber(response);
    }

    private static long frameNumber(String response) throws IOException {
        var match = FRAME.matcher(response);
        if (!match.find()) throw new IOException("Sem contador de quadros");
        return Long.parseLong(match.group(1));
    }

    void video(byte[] rgb) throws IOException {
        int length = readLine(packet.length);
        if (length != IMAGE.length() + 240 * 160 * 6 + 2) throw new IOException("Quadro incompleto");
        for (int i = 0; i < IMAGE.length(); ++i)
            if (packet[i] != IMAGE.charAt(i)) throw new IOException("Formato de vídeo incorreto");
        unpack(IMAGE.length(), length, rgb, 240 * 160 * 3);
    }

    int audio(byte[] pcm) throws IOException {
        int length = readLine(16800);
        var match = AUDIO.matcher(new String(packet, 0, Math.min(length, 160), StandardCharsets.US_ASCII));
        if (!match.lookingAt()) throw new IOException("Formato de áudio incorreto");
        int bytes = Integer.parseInt(match.group(2)) * 2;
        boolean bootRate = match.group(1).equals("32768");
        if (bytes > 8192 || (bootRate && bytes * 2 > pcm.length))
            throw new IOException("Bloco PCM grande demais");
        unpack(match.end(), length, pcm, bytes);
        // The BIOS starts at 32 kHz, then the game switches to 64 kHz.
        // Normalize the boot samples in place before the output low-pass filter.
        if (bootRate) {
            for (int i = bytes - 2; i >= 0; i -= 2) {
                byte lo = pcm[i], hi = pcm[i + 1];
                pcm[i * 2] = pcm[i * 2 + 2] = lo;
                pcm[i * 2 + 1] = pcm[i * 2 + 3] = hi;
            }
            bytes *= 2;
        }
        return bytes;
    }

    private void unpack(int start, int length, byte[] target, int bytes) throws IOException {
        if (bytes > target.length || start + bytes * 2 + 2 != length ||
                packet[length-2] != '"' || packet[length-1] != '}') throw new IOException("Tamanho incorreto");
        for (int i = 0, k = start; i < bytes; i++)
            target[i] = (byte)((nibble(packet[k++]) << 4) | nibble(packet[k++]));
    }

    private static int nibble(int c) throws IOException {
        if (c >= '0' && c <= '9') return c - '0';
        int value = (c | 32) - 'a';
        if (value < 0 || value > 5) throw new IOException("Amostra inválida");
        return value + 10;
    }

    void save() throws IOException {
        send("{\"cmd\":\"savestate_save\",\"path\":\"pending.state\"}");
        if (!reply().contains("\"saved\":\"pending.state\"")) throw new IOException("Gravação não confirmada");
    }

    byte[] readRam(int address,int size) throws IOException {
        boolean internal=address>>>24==3;
        if ((!internal && address>>>24!=2) || size<1 || size>65536) throw new IllegalArgumentException();
        send("{\"cmd\":\"read_"+(internal?"iwram":"ewram")+"\",\"addr\":"+address+",\"len\":"+size+"}");
        String prefix="{\"ok\":true,\"base\":"+address+",\"len\":"+size+",\"data\":\"";
        int n=readLine(packet.length);
        if(n<prefix.length() || !new String(packet,0,prefix.length(),StandardCharsets.US_ASCII).equals(prefix))
            throw new IOException("Leitura de dados não confirmada");
        byte[] bytes=new byte[size];
        unpack(prefix.length(),n,bytes,size);
        return bytes;
    }

    long restore() throws IOException {
        send("{\"cmd\":\"savestate_load\",\"path\":\"resume.state\"}");
        return frameNumber(reply());
    }

    void quit() throws IOException {
        send("{\"cmd\":\"quit\"}");
        reply();
    }
}
