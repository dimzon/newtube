package com.liskovsoft.smartyoutubetv2.common.vot;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Minimal loopback HTTP/1.1 server with scripted responses for {@link VotClient} tests.
 * Uses a plain {@link ServerSocket} because the JDK's com.sun.net.httpserver is not on the
 * Android unit-test compile classpath.
 */
final class VotTestServer implements AutoCloseable {
    static final class Request {
        final String method;
        final String path;
        final Map<String, String> headers;
        final byte[] body;

        Request(String method, String path, Map<String, String> headers, byte[] body) {
            this.method = method;
            this.path = path;
            this.headers = headers;
            this.body = body;
        }
    }

    static final class Response {
        final int code;
        final byte[] body;

        Response(int code, byte[] body) {
            this.code = code;
            this.body = body != null ? body : new byte[0];
        }

        static Response ok(byte[] body) {
            return new Response(200, body);
        }

        static Response status(int code, byte[] body) {
            return new Response(code, body);
        }
    }

    interface Responder {
        Response respond(Request request) throws Exception;
    }

    private final ServerSocket mServer;
    private final Responder mResponder;
    private final List<Request> mRequests = new CopyOnWriteArrayList<>();
    private final Thread mThread;
    private volatile boolean mClosed;

    VotTestServer(Responder responder) throws IOException {
        mResponder = responder;
        mServer = new ServerSocket(0, 16, InetAddress.getLoopbackAddress());
        mThread = new Thread(this::serve, "vot-test-server");
        mThread.setDaemon(true);
        mThread.start();
    }

    private void serve() {
        while (!mClosed) {
            try {
                Socket socket = mServer.accept();
                handle(socket);
            } catch (IOException e) {
                if (mClosed) {
                    return;
                }
            }
        }
    }

    private void handle(Socket socket) {
        try (Socket s = socket) {
            s.setSoTimeout(10000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) {
                return;
            }
            String[] parts = requestLine.split(" ");
            String method = parts[0];
            String path = parts.length > 1 ? parts[1] : "/";
            Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    headers.put(line.substring(0, colon).trim(), line.substring(colon + 1).trim());
                }
            }
            int contentLength = 0;
            String lengthHeader = headers.get("Content-Length");
            if (lengthHeader != null) {
                try {
                    contentLength = Integer.parseInt(lengthHeader.trim());
                } catch (NumberFormatException ignored) {
                }
            }
            byte[] body = new byte[contentLength];
            int read = 0;
            while (read < contentLength) {
                int n = in.read(body, read, contentLength - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
            Request request = new Request(method, path, headers, body);
            mRequests.add(request);
            Response response;
            try {
                response = mResponder.respond(request);
            } catch (Exception e) {
                response = Response.status(599,
                        e.toString().getBytes(StandardCharsets.UTF_8));
            }
            OutputStream out = s.getOutputStream();
            String head = "HTTP/1.1 " + response.code + " X\r\n"
                    + "Content-Type: application/x-protobuf\r\n"
                    + "Content-Length: " + response.body.length + "\r\n"
                    + "Connection: close\r\n\r\n";
            out.write(head.getBytes(StandardCharsets.US_ASCII));
            out.write(response.body);
            out.flush();
        } catch (IOException ignored) {
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1 && b != '\n') {
            if (b != '\r') {
                out.write(b);
            }
        }
        if (b == -1 && out.size() == 0) {
            return null;
        }
        return new String(out.toByteArray(), StandardCharsets.US_ASCII);
    }

    String url() {
        return "http://127.0.0.1:" + mServer.getLocalPort();
    }

    List<Request> requests() {
        return mRequests;
    }

    List<Request> requests(String method, String path) {
        List<Request> result = new ArrayList<>();
        for (Request request : mRequests) {
            if (request.method.equals(method) && request.path.equals(path)) {
                result.add(request);
            }
        }
        return result;
    }

    VotClient client() {
        return new VotClient(() -> new VotHttp(url()));
    }

    @Override
    public void close() {
        mClosed = true;
        try {
            mServer.close();
        } catch (IOException ignored) {
        }
    }
}
