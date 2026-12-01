package Server;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class TCPGateway {
    public static void main(String[] args) {
        try {
            // Tạo và đăng ký dịch vụ RMI
            Registry registry = LocateRegistry.getRegistry(1099);
            ParkingService parkingService = (ParkingService) registry.lookup("ParkingService");
            System.out.println("---Server RMI đã sẵn sàng---");

            // Tạo socket TCP để lắng nghe các kết nối từ cổng
            ServerSocket serverSocket = new ServerSocket(8080);
            System.out.println("---TCP Gateway đã sẵn sàng---");

            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("Kết nối từ cổng: " + clientSocket.getInetAddress());
                // tạo thread riêng cho mỗi kết nối từ cổng để xử lý yêu cầu
                new ClientHandler(clientSocket, parkingService).start();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

class ClientHandler extends Thread {
    private Socket socket;
    private ParkingService parkingService;

    public ClientHandler(Socket socket, ParkingService parkingService) {
        this.socket = socket;
        this.parkingService = parkingService;
    }

    @Override
    public void run() {
        try (
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true)
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                String[] parts = line.split("\\|");
                if (parts.length == 2) {
                    String type = parts[0];
                    String payload = parts[1];

                    if (type.equals("STATUS")) {
                        String[] s = payload.split(",");
                        if (s.length == 3) {
                            parkingService.updateSlotStatus(
                                s[0].equals("1"), s[1].equals("1"), s[2].equals("1")
                            );
                    }
                } else if (type.equals("IN") || type.equals("OUT")) {
                    String result = parkingService.processRequest(type, payload);
                    out.println(result);
                }
        }
    }
} catch (Exception e) {
    System.out .println("[Gateway] ESP32 đã ngắt kết nối.");
}
    }
}
