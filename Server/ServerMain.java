package Server;

import javax.swing.SwingUtilities;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class ServerMain {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            ParkingDashboard dashboard = new ParkingDashboard();
            dashboard.setVisible(true);

            try {
                Registry registry = LocateRegistry.createRegistry(1099);
                ParkingServiceImpl service = new ParkingServiceImpl(dashboard);
                registry.rebind("ParkingService", service);

                dashboard.setResetAction(service::resetCards);
                dashboard.addLog("[OK] RMI Server da khoi dong tai cong 1099.");
                dashboard.addLog("[OK] Dang cho TCPGateway va ESP32 ket noi...");
            } catch (Exception e) {
                dashboard.addLog("[LOI] Khong the khoi dong RMI Server: " + e.getMessage());
                e.printStackTrace();
            }
        });
    }
}