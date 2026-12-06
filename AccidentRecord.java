public class AccidentRecord {
    String city;
    String zoneName;
    double lat;
    double lng;
    String severity; // "Minor", "Serious", or "Fatal"
    int clusterId;   // -1 means Noise / unclustered

    public AccidentRecord(String city, String zoneName, double lat, double lng, String severity) {
        this.city = city;
        this.zoneName = zoneName;
        this.lat = lat;
        this.lng = lng;
        this.severity = severity;
        this.clusterId = -1;
    }
}