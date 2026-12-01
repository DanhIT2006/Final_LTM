#include <WiFi.h>
#include <SPI.h>
#include <MFRC522.h>
#include <ESP32Servo.h>

// --- CẤU HÌNH MẠNG ---
const char* ssid = "VKU_Student"; 
const char* password = "Vku@2025"; 
const char* serverIP = "172.26.24.206";
const int serverPort = 8080;
WiFiClient client;

// --- CẤU HÌNH RFID RC522 ---
#define SS_IN_PIN   5   // SDA Cổng VÀO
#define RST_IN_PIN  22  // RST Cổng VÀO

#define SS_OUT_PIN  4   // SDA Cổng RA
#define RST_OUT_PIN 27  // RST Cổng RA (Đã tách độc lập)

MFRC522 mfrc522_IN(SS_IN_PIN, RST_IN_PIN);
MFRC522 mfrc522_OUT(SS_OUT_PIN, RST_OUT_PIN);

// --- CẤU HÌNH SERVO ---
#define SERVO_IN_PIN  25 
#define SERVO_OUT_PIN 26 
Servo servoIn;
Servo servoOut;


// Cấu hình 3 cảm biến siêu âm
const int trigPins[3] = {32, 33, 13};
const int echoPins[3] = {35, 34, 14};
const int DISTANCE_THRESHOLD = 10; // ngưỡng khoảng cách để xác định chỗ đậu xe (cm)

bool lastSlotStatus[3] = {false, false, false}; // lưu trạng thái chỗ đậu xe trước đó
unsigned long lastUpdateTime = 0; // thời gian cập nhật trạng thái chỗ đậu xe lần cuối

// hàm đo khoảng cách
long getDistance(int trigPin, int echoPin) {
  digitalWrite(trigPin, LOW);
  delayMicroseconds(2);
  digitalWrite(trigPin, HIGH);
  delayMicroseconds(10);
  digitalWrite(trigPin, LOW);

  long duration = pulseIn(echoPin, HIGH, 20000); // thời gian phản hồi (micro giây)
  if (duration == 0) return 999;
  return duration * 0.034 / 2; // tính khoảng cách (cm)
}


void setup() {
  Serial.begin(115200);
  delay(1000);

  // khởi tạo SPI và RFID
  SPI.begin();
  mfrc522_IN.PCD_Init(SS_IN_PIN, RST_IN_PIN);
  delay(50);
  mfrc522_OUT.PCD_Init(SS_OUT_PIN, RST_OUT_PIN);
  delay(50);

  // khởi tạo servo
  servoIn.attach(SERVO_IN_PIN);
  servoOut.attach(SERVO_OUT_PIN);
  servoIn.write(0);
  servoOut.write(0);

  // khởi tạo cảm biến siêu âm
  for (int i = 0; i < 3; i++) {
    pinMode(trigPins[i], OUTPUT);
    pinMode(echoPins[i], INPUT);
}
  // kết nối WiFi
  Serial.print("[*] Dang ket noi vao WiFi: ");
  WiFi.begin(ssid, password);
  while (WiFi.status() != WL_CONNECTED) {
    delay(500);
    Serial.print(".");
  }
  Serial.println("\n[+] Da ket noi vao WiFi!");
}

void loop() {

  if (!client.connected()) {
    if (client.connect(serverIP, serverPort)) {
      Serial.println("[+] Da ket noi TCP Gateway!");
      String initStatus = "STATUS|" + String(lastSlotStatus[0]) + "|" + String(lastSlotStatus[1]) + "|" + String(lastSlotStatus[2]) + "\n";
      client.print(initStatus);
    } else {
      delay(2000);
      return;
    }
  }

  if (millis() - lastUpdateTime > 5000) {
    lastUpdateTime = millis();
    bool changed = false;

    for (int i = 0; i < 3; i++) {
      long dist = getDistance(trigPins[i], echoPins[i]);
      bool occupied = dist < DISTANCE_THRESHOLD;
      if (occupied != lastSlotStatus[i]) {
        lastSlotStatus[i] = occupied;
        changed = true;
      }
      delay(50);
    }

    if (changed) {
      String statusPacket = "STATUS|" + String(lastSlotStatus[0]) + "|" + String(lastSlotStatus[1]) + "|" + String(lastSlotStatus[2]) + "\n";
      client.print(statusPacket);
      Serial.println("[*] Da cap nhat trang thai cho server: " + statusPacket);
    }
  }

  String cardID = "";
  String action = "";

  // LUỒNG 1: QUÉT CỔNG VÀO
  if (mfrc522_IN.PICC_IsNewCardPresent() && mfrc522_IN.PICC_ReadCardSerial()) {
    action = "IN";
    for (byte i = 0; i < mfrc522_IN.uid.size; i++) {
      cardID += String(mfrc522_IN.uid.uidByte[i] < 0x10 ? "0" : "");
      cardID += String(mfrc522_IN.uid.uidByte[i], HEX);
    }
    mfrc522_IN.PICC_HaltA(); // Dừng đọc thẻ hiện tại
    mfrc522_IN.PCD_StopCrypto1(); // Dừng mã hóa
  } 
  // LUỒNG 2: QUÉT CỔNG RA
  else if (mfrc522_OUT.PICC_IsNewCardPresent() && mfrc522_OUT.PICC_ReadCardSerial()) {
    action = "OUT";
    for (byte i = 0; i < mfrc522_OUT.uid.size; i++) {
      cardID += String(mfrc522_OUT.uid.uidByte[i] < 0x10 ? "0" : "");
      cardID += String(mfrc522_OUT.uid.uidByte[i], HEX);
    }
    mfrc522_OUT.PICC_HaltA(); // Dừng đọc thẻ hiện tại
    mfrc522_OUT.PCD_StopCrypto1(); // Dừng mã hóa
  }

  // Nếu không có thẻ nào quẹt thì lặp lại vòng lặp
  if (cardID == "") {
    delay(50);
    return;
  }

  cardID.toUpperCase(); 
  String packet = action + "|" + cardID + "\n";
  client.print(packet);
  Serial.println("[*] Da gui yeu cau: " + packet);
  
  unsigned long timeout = millis();
  while (client.available() == 0) {
    if (millis() - timeout > 3000) {
      Serial.println("[!] Khong nhan duoc phan hoi tu server!");
      return;
    }
  }

  String response = client.readStringUntil('\n');
  response.trim();
  Serial.println("[*] Phan hoi tu server: " + response);

  if (response == "OPEN_IN") {
    Serial.println("-> MO BARIE VAO...");
    servoIn.write(90); delay(3000); servoIn.write(0);
  } else if (response == "OPEN_OUT") {
    Serial.println("-> MO BARIE RA...");
    servoOut.write(90); delay(3000); servoOut.write(0);
  }
  Serial.println("-------------------------");
}