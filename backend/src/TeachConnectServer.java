
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.util.concurrent.Executors;

public class TeachConnectServer {

    private static HttpServer server;

    private static DeviceRegistry registry =
        new DeviceRegistry();

    public static void startServer() {

        try {

            // Listen for connections on all network interfaces
            int port =
                Integer.parseInt(System.gentev().getOrDefault("PORT","8080"));
            server = HttpServer.create(
                new InetSocketAddress("0.0.0.0", port),
                0
            );

            server.createContext(
                "/register", new RegisterHandler()
            );

            server.createContext(
                "/heartbeat", new HeartbeatHandler()
            );

            server.createContext(
                "/status", new StatusHandler()
            );

            server.createContext(
                "/devices", new DevicesHandler()
            );

            server.createContext(
                "/request", new RequestHandler()
            );

            server.createContext(
                "/pending", new PendingHandler()
            );

            server.createContext(
                "/respond", new RespondHandler()
            );

            server.createContext(
                "/request-status",
                new RequestStatusHandler()
            );

            server.setExecutor(
                Executors.newCachedThreadPool()
            );

            server.start();

            System.out.println(
                "=================================="
            );

            System.out.println(
                " TEACHCONNECT SERVER STARTED"
            );

            System.out.println(
                " Listening on port: 8080"
            );

            System.out.println(
                " Computer IP: 192.168.43.100"
            );

            System.out.println(
                " Address: http://192.168.43.100:8080"
            );

            System.out.println(
                " Connection requests ENABLED"
            );

            System.out.println(
                "=================================="
            );

        } catch (IOException e) {

            System.out.println(
                "Server error: " + e.getMessage()
            );
        }
    }

    // READ REQUEST BODY
    private static String readBody(
        HttpExchange exchange
    ) throws IOException {

        InputStream input =
            exchange.getRequestBody();

        StringBuilder body =
            new StringBuilder();

        int character;

        while ((character = input.read()) != -1) {
            body.append((char) character);
        }

        input.close();

        return body.toString();
    }

    // EXTRACT PARAMETER
    private static String getParameter(
        String data,
        String key
    ) {

        try {

            if (data == null) {
                return null;
            }

            String[] parts = data.split("&");

            for (String part : parts) {

                String[] pair = part.split("=", 2);

                if (pair.length == 2) {

                    String name =
                        URLDecoder.decode(
                            pair[0], "UTF-8"
                        );

                    if (name.equals(key)) {

                        return URLDecoder.decode(
                            pair[1], "UTF-8"
                        );
                    }
                }
            }

        } catch (Exception e) {
            return null;
        }

        return null;
    }

    // SEND RESPONSE
    private static void sendResponse(
        HttpExchange exchange,
        int code,
        String message
    ) throws IOException {

        byte[] response =
            message.getBytes("UTF-8");

        exchange.getResponseHeaders().set(
            "Content-Type",
            "text/plain; charset=UTF-8"
        );

        exchange.sendResponseHeaders(
            code,
            response.length
        );

        OutputStream output =
            exchange.getResponseBody();

        output.write(response);
        output.close();
    }

    // REGISTER DEVICE
    static class RegisterHandler implements HttpHandler {

        public void handle(HttpExchange exchange)
            throws IOException {

            if (!exchange.getRequestMethod().equals("POST")) {
                sendResponse(exchange, 405, "POST REQUIRED");
                return;
            }

            String id = getParameter(
                readBody(exchange), "id"
            );

            if (id == null || id.trim().isEmpty()) {
                sendResponse(exchange, 400, "INVALID ID");
                return;
            }

            registry.registerDevice(id);

            System.out.println(
                "DEVICE REGISTERED: " + id
            );

            sendResponse(exchange, 200, "REGISTERED");
        }
    }

    // HEARTBEAT
    static class HeartbeatHandler implements HttpHandler {

        public void handle(HttpExchange exchange)
            throws IOException {

            if (!exchange.getRequestMethod().equals("POST")) {
                sendResponse(exchange, 405, "POST REQUIRED");
                return;
            }

            String id = getParameter(
                readBody(exchange), "id"
            );

            if (id == null || !registry.deviceExists(id)) {
                sendResponse(exchange, 404, "NOT REGISTERED");
                return;
            }

            registry.heartbeat(id);

            sendResponse(exchange, 200, "HEARTBEAT OK");
        }
    }

    // CHECK DEVICE STATUS
    static class StatusHandler implements HttpHandler {

        public void handle(HttpExchange exchange)
            throws IOException {

            String query =
                exchange.getRequestURI().getQuery();

            String id = getParameter(query, "id");

            if (id == null) {
                sendResponse(exchange, 400, "ID REQUIRED");
                return;
            }

            if (registry.isOnline(id)) {
                sendResponse(exchange, 200, "ONLINE");
            } else {
                sendResponse(exchange, 404, "OFFLINE");
            }
        }
    }

    // COUNT DEVICES
    static class DevicesHandler implements HttpHandler {

        public void handle(HttpExchange exchange)
            throws IOException {

            sendResponse(
                exchange,
                200,
                "ONLINE DEVICES: " +
                registry.getDeviceCount()
            );
        }
    }

    // SEND CONNECTION REQUEST
    static class RequestHandler implements HttpHandler {

        public void handle(HttpExchange exchange)
            throws IOException {

            if (!exchange.getRequestMethod().equals("POST")) {
                sendResponse(exchange, 405, "POST REQUIRED");
                return;
            }

            String data = readBody(exchange);

            String senderId =
                getParameter(data, "senderId");

            String receiverId =
                getParameter(data, "receiverId");

            if (senderId == null || receiverId == null) {
                sendResponse(exchange, 400, "MISSING DEVICE ID");
                return;
            }

            String requestId =
                registry.createRequest(
                    senderId,
                    receiverId
                );

            if (requestId == null) {
                sendResponse(
                    exchange,
                    400,
                    "DEVICE OFFLINE OR INVALID REQUEST"
                );
                return;
            }

            System.out.println(
                "CONNECTION REQUEST: " +
                senderId + " -> " + receiverId
            );

            sendResponse(exchange, 200, requestId);
        }
    }

    // RECEIVE PENDING REQUEST
    static class PendingHandler implements HttpHandler {

        public void handle(HttpExchange exchange)
            throws IOException {

            String query =
                exchange.getRequestURI().getQuery();

            String receiverId =
                getParameter(query, "id");

            if (receiverId == null) {
                sendResponse(exchange, 400, "ID REQUIRED");
                return;
            }

            DeviceRegistry.ConnectionRequest request =
                registry.getPendingRequest(receiverId);

            if (request == null) {
                sendResponse(exchange, 200, "NO_REQUEST");
                return;
            }

            String result =
                request.requestId + "|" +
                request.senderId;

            sendResponse(exchange, 200, result);
        }
    }

    // ACCEPT OR REJECT
    static class RespondHandler implements HttpHandler {

        public void handle(HttpExchange exchange)
            throws IOException {

            if (!exchange.getRequestMethod().equals("POST")) {
                sendResponse(exchange, 405, "POST REQUIRED");
                return;
            }

            String data = readBody(exchange);

            String requestId =
                getParameter(data, "requestId");

            String receiverId =
                getParameter(data, "receiverId");

            String decision =
                getParameter(data, "decision");

            if (requestId == null ||
                receiverId == null ||
                decision == null) {

                sendResponse(
                    exchange, 400, "MISSING PARAMETERS"
                );

                return;
            }

            boolean success =
                registry.respondToRequest(
                    requestId,
                    receiverId,
                    decision
                );

            if (success) {

                sendResponse(
                    exchange,
                    200,
                    decision.toUpperCase() + " SUCCESS"
                );

            } else {

                sendResponse(
                    exchange,
                    400,
                    "REQUEST INVALID OR EXPIRED"
                );
            }
        }
    }

    // CHECK REQUEST RESULT
    static class RequestStatusHandler
        implements HttpHandler {

        public void handle(HttpExchange exchange)
            throws IOException {

            String query =
                exchange.getRequestURI().getQuery();

            String requestId =
                getParameter(query, "id");

            if (requestId == null) {
                sendResponse(exchange, 400, "ID REQUIRED");
                return;
            }

            String result =
                registry.getRequestStatus(requestId);

            sendResponse(exchange, 200, result);
        }
    }

    // STOP SERVER
    public static void stopServer() {

        if (server != null) {

            server.stop(0);

            server = null;

            System.out.println(
                "TEACHCONNECT SERVER STOPPED"
            );
        }
    }

    // MAIN METHOD
    public static void main(String[] args) {
        startServer();
    }
}
