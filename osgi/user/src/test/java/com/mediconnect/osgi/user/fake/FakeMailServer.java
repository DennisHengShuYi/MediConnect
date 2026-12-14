package com.mediconnect.osgi.user.fake;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** A mail server for one email. It keeps the email instead of sending it. */
public class FakeMailServer implements AutoCloseable {

    private final ServerSocket server;
    private final CompletableFuture<String> received;

    public FakeMailServer() throws IOException {
        server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        received = CompletableFuture.supplyAsync(this::receive);
    }

    public int port() {
        return server.getLocalPort();
    }

    /** Everything the app sent: the addresses, the subject and the text. */
    public String receivedText() throws Exception {
        return received.get(10, TimeUnit.SECONDS);
    }

    private String receive() {
        try (Socket app = server.accept();
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(app.getInputStream(), StandardCharsets.UTF_8));
                PrintWriter out = new PrintWriter(app.getOutputStream(), false, StandardCharsets.US_ASCII)) {
            StringBuilder text = new StringBuilder();
            answer(out, "220 fake");
            boolean inEmail = false;
            for (String line = in.readLine(); line != null && !line.equals("QUIT"); line = in.readLine()) {
                text.append(line).append('\n');
                if (line.equals("DATA")) {
                    inEmail = true;
                    answer(out, "354 go on");
                } else if (!inEmail || line.equals(".")) {
                    inEmail = false;
                    answer(out, "250 ok");
                }
            }
            return text.toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void answer(PrintWriter out, String line) {
        out.print(line + "\r\n");
        out.flush();
    }

    @Override
    public void close() throws IOException {
        server.close();
    }
}
