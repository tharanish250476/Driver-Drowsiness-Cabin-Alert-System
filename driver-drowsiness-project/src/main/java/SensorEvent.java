public class SensorEvent {
    private String status;
    private long duration;
    public SensorEvent(String status, long duration) {
        this.status = status;
        this.duration = duration;
    }
    public String getStatus() {
        return status;
    }
    public long getDuration() {
        return duration;
    }
}
