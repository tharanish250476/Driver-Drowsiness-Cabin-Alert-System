
import com.fazecast.jSerialComm.SerialPort;
import java.io.BufferedReader;
import java.io.InputStreamReader;

public class SerialReader {

    public static void main(String[] args) {
    	

        SerialPort port =
            SerialPort.getCommPort("COM4");

        port.setBaudRate(115200);
        port.setNumDataBits(8);
        port.setNumStopBits(SerialPort.ONE_STOP_BIT);
        port.setParity(SerialPort.NO_PARITY);

        if (!port.openPort()) {
            System.out.println("Port Error!");
            return;
        }

        System.out.println("ESP32 Connected Successfully!");

        DatabaseManager db = new DatabaseManager();
        AlertManager manager = new AlertManager(db);

        try {

            BufferedReader reader =
                new BufferedReader(
                    new InputStreamReader(port.getInputStream())
                );

            System.out.println("Waiting for ESP32 data...");

            while (port.isOpen()) {

                if (reader.ready()) {

                    String line = reader.readLine().trim();

                    if (line.isEmpty()) {
                        continue;
                    }

                    System.out.println("Received: " + line);

                    if (line.equals("READY")) {
                        System.out.println("ESP32 Ready!");
                        continue;
                    }

                    String[] data = line.split(",");

                    if (data.length == 3 &&
                        data[0].equals("EVENT")) {

                        try {

                            String status = data[1];
                            long duration =
                                Long.parseLong(data[2]);

                            SensorEvent event =
                                new SensorEvent(status, duration);

                            manager.processEvent(event);

                        } catch (NumberFormatException e) {
                            System.out.println("Invalid duration!");
                        }
                    }
                }

                Thread.sleep(10);
            }

        } catch (Exception e) {

            System.out.println("Serial Error: " +
                               e.getMessage());

        } finally {

            port.closePort();
            db.showRecords();
            db.close();

            System.out.println("Connection Closed.");
        }
    }
}
