
import java.util.*;

public class AlertManager extends BaseManager {

    private DatabaseManager db;

    private ArrayList<SensorEvent> events =
        new ArrayList<>();

    private ArrayDeque<SensorEvent> alerts =
        new ArrayDeque<>();

    private HashMap<String, Integer> counts =
        new HashMap<>();

    public AlertManager(DatabaseManager db) {
        this.db = db;
    }

    @Override
    public void processEvent(SensorEvent event) {

        events.add(event);

        String status = event.getStatus();

        counts.put(
            status,
            counts.getOrDefault(status, 0) + 1
        );

        if (status.equals("DROWSY")) {

            alerts.addLast(event);

            if (alerts.size() > 10) {
                alerts.removeFirst();
            }

            System.out.println(
                "DROWSINESS ALERT!"
            );

        } else {
            System.out.println(
                "Status: " + status
            );
        }

        db.save(status, event.getDuration());
    }
}
