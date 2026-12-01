package Server;

import java.rmi.server.UnicastRemoteObject;
import java.rmi.RemoteException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import Server.db.DatabaseManager;

public class ParkingServiceImpl extends UnicastRemoteObject implements ParkingService {
    private Map<String, String> activeCards;
    private boolean[] physicalSlots = new boolean[3];
    private int totalTransactions = 0;
    private ParkingDashboard dashboard;
    private DatabaseManager db;
    private final DateTimeFormatter timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss");

    public ParkingServiceImpl(ParkingDashboard dashboard) throws Exception {
        super();
        this.dashboard = dashboard;
        this.db = new DatabaseManager();

        // Phục hồi dữ liệu từ PostgreSQL khi mở Server
        this.activeCards = db.loadActiveCards();
        this.totalTransactions = db.getTotalTransactions();

        dashboard.updateUIState(physicalSlots, activeCards.size(), totalTransactions, new LinkedHashMap<>(activeCards));
        dashboard.addLog("[OK] Da ket noi PostgreSQL (smart_parking). Phuc hoi " + activeCards.size() + " the dang trong bai.");
    }

    public synchronized void resetCards() {
        activeCards.clear();
        db.clearActiveCards();
        dashboard.updateUIState(physicalSlots, activeCards.size(), totalTransactions, new LinkedHashMap<>(activeCards));
        dashboard.addLog("[HE THONG] Da reset danh sach the trong bai (RAM + PostgreSQL) ve 0.");
    }

    @Override
    public synchronized void updateSlotStatus(boolean s1, boolean s2, boolean s3) throws RemoteException {
        physicalSlots[0] = s1;
        physicalSlots[1] = s2;
        physicalSlots[2] = s3;

        dashboard.updateUIState(physicalSlots, activeCards.size(), totalTransactions, new LinkedHashMap<>(activeCards));
        dashboard.addLog(String.format("[CAM BIEN] O 1: %s | O 2: %s | O 3: %s",
                s1 ? "CO XE" : "TRONG",
                s2 ? "CO XE" : "TRONG",
                s3 ? "CO XE" : "TRONG"));
    }

    @Override
    public synchronized String processRequest(String action, String cardID) throws RemoteException {
        totalTransactions++;
        dashboard.addLog("-> [RMI] Nhan yeu cau " + action + " tu the: " + cardID);

        if (action.equals("IN")) {
            if (activeCards.containsKey(cardID)) {
                db.saveLog(cardID, "IN", "DENY_PASSBACK");
                dashboard.updateUIState(physicalSlots, activeCards.size(), totalTransactions, new LinkedHashMap<>(activeCards));
                dashboard.addLog("[TU CHOI] The " + cardID + " dang o trong bai (Chong quay vong).");
                return "DENY_IN";
            }

            int emptyPhysical = 0;
            int suggestedSlot = -1;
            for (int i = 0; i < 3; i++) {
                if (!physicalSlots[i]) {
                    emptyPhysical++;
                    if (suggestedSlot == -1) suggestedSlot = i + 1;
                }
            }

            if (activeCards.size() >= 3 || emptyPhysical == 0) {
                db.saveLog(cardID, "IN", "DENY_FULL");
                dashboard.updateUIState(physicalSlots, activeCards.size(), totalTransactions, new LinkedHashMap<>(activeCards));
                dashboard.addLog("[TU CHOI] Bai da day! Khong the cap phat tai nguyen.");
                return "DENY_IN";
            }

            String now = LocalTime.now().format(timeFmt);
            activeCards.put(cardID, now);
            db.addActiveCard(cardID, now);
            db.saveLog(cardID, "IN", "OPEN_IN");

            dashboard.updateUIState(physicalSlots, activeCards.size(), totalTransactions, new LinkedHashMap<>(activeCards));
            dashboard.triggerGateAnimation(true);
            dashboard.addLog("[CHO PHEP] Mo cong VAO cho the " + cardID + " -> Goi y: O SO " + suggestedSlot);
            return "OPEN_IN";

        } else if (action.equals("OUT")) {
            if (!activeCards.containsKey(cardID)) {
                db.saveLog(cardID, "OUT", "DENY_NOT_IN");
                dashboard.updateUIState(physicalSlots, activeCards.size(), totalTransactions, new LinkedHashMap<>(activeCards));
                dashboard.addLog("[TU CHOI] The " + cardID + " chua tung quet vao bai.");
                return "DENY_OUT";
            }

            activeCards.remove(cardID);
            db.removeActiveCard(cardID);
            db.saveLog(cardID, "OUT", "OPEN_OUT");

            dashboard.updateUIState(physicalSlots, activeCards.size(), totalTransactions, new LinkedHashMap<>(activeCards));
            dashboard.triggerGateAnimation(false);
            dashboard.addLog("[CHO PHEP] Mo cong RA cho the " + cardID + ". Con lai: " + activeCards.size() + "/3 xe.");
            return "OPEN_OUT";
        }

        return "INVALID_FORMAT";
    }
}