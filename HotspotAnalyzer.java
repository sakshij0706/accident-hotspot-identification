import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class HotspotAnalyzer {

    static final double EARTH_RADIUS_KM = 6371.0;
    static final double EPSILON_KM = 0.50;
    static final int MIN_SAMPLES = 5;

    // 1. Spherical Haversine Distance Formula (in km)
    public static double haversineDistance(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);

        double a = Math.pow(Math.sin(dLat / 2), 2)
                 + Math.cos(radLat1) * Math.cos(radLat2) * Math.pow(Math.sin(dLon / 2), 2);
        double c = 2 * Math.asin(Math.sqrt(a));
        return EARTH_RADIUS_KM * c;
    }

    // 2. Find all neighbors within 0.50 km in the same city
    public static List<Integer> getNeighbors(List<AccidentRecord> records, int index) {
        List<Integer> neighbors = new ArrayList<>();
        AccidentRecord current = records.get(index);

        for (int i = 0; i < records.size(); i++) {
            AccidentRecord candidate = records.get(i);
            if (current.city.equals(candidate.city)) {
                double dist = haversineDistance(current.lat, current.lng, candidate.lat, candidate.lng);
                if (dist <= EPSILON_KM) {
                    neighbors.add(i);
                }
            }
        }
        return neighbors;
    }

    // 3. City-Wise Haversine DBSCAN Clustering
    public static int runDBSCAN(List<AccidentRecord> records) {
        int n = records.size();
        boolean[] visited = new boolean[n];
        int clusterId = 0;

        for (int i = 0; i < n; i++) {
            if (visited[i]) {
                continue;
            }
            visited[i] = true;

            List<Integer> neighbors = getNeighbors(records, i);
            if (neighbors.size() < MIN_SAMPLES) {
                records.get(i).clusterId = -1; // Noise
            } else {
                clusterId++;
                expandCluster(records, visited, i, neighbors, clusterId);
            }
        }
        return clusterId;
    }

    private static void expandCluster(List<AccidentRecord> records, boolean[] visited,
                                      int coreIdx, List<Integer> neighbors, int clusterId) {
        records.get(coreIdx).clusterId = clusterId;

        for (int k = 0; k < neighbors.size(); k++) {
            int neighborIdx = neighbors.get(k);

            if (!visited[neighborIdx]) {
                visited[neighborIdx] = true;
                List<Integer> nextNeighbors = getNeighbors(records, neighborIdx);
                if (nextNeighbors.size() >= MIN_SAMPLES) {
                    for (int j = 0; j < nextNeighbors.size(); j++) {
                        int candidateIdx = nextNeighbors.get(j);
                        if (!neighbors.contains(candidateIdx)) {
                            neighbors.add(candidateIdx);
                        }
                    }
                }
            }

            if (records.get(neighborIdx).clusterId == -1) {
                records.get(neighborIdx).clusterId = clusterId;
            }
        }
    }

    // 4. Generate sample WGS84 dataset across the 8 Indian cities
    public static List<AccidentRecord> generateDataset() {
        List<AccidentRecord> records = new ArrayList<>();

        String[] cities = {"Chandigarh", "Chennai", "Kolkata", "Pune", "Mumbai", "Bangalore", "Hyderabad", "Delhi"};
        double[] baseLats = {30.7333, 13.0827, 22.5726, 18.5204, 19.0760, 12.9716, 17.3850, 28.6139};
        double[] baseLngs = {76.7794, 80.2707, 88.3639, 73.8567, 72.8777, 77.5946, 78.4867, 77.2090};
        int[] clusterCounts = {52, 46, 44, 42, 22, 18, 17, 5}; // Sums to 246 hotspots
        int[] pointsPerCluster = {18, 16, 16, 15, 10, 9, 9, 5};

        String[][] zones = {
            {"Tribune Chowk", "Sector 17 Plaza", "Madhya Marg", "Zirakpur Flyover", "Transport Chowk"},
            {"Kathipara Junction", "Anna Salai", "OMR Sholinganallur", "Koyambedu", "Maduravoyal Bypass"},
            {"EM Bypass", "Park Circus", "Ultadanga Crossing", "Howrah Approach", "Ruby Crossing"},
            {"Navale Bridge", "Katraj Tunnel", "Hinjewadi Phase 1", "Chandni Chowk", "Hadapsar"},
            {"Sion Circle", "Western Express Hwy", "Eastern Freeway", "Andheri Flyover", "Vashi Toll"},
            {"Silk Board Junction", "Marathahalli Bridge", "Hebbal Flyover", "Electronic City", "Tin Factory"},
            {"Gachibowli ORR", "Panjagutta", "LB Nagar", "Kukatpally", "Miyapur Cross"},
            {"Dhaula Kuan", "Mukarba Chowk", "ITO Crossing", "AIIMS Flyover", "Anand Vihar"}
        };

        for (int c = 0; c < cities.length; c++) {
            for (int cl = 0; cl < clusterCounts[c]; cl++) {
                double angle = (cl * 137.5) * (Math.PI / 180.0);
                double radius = 0.015 + ((cl % 7) * 0.012);
                double centerLat = baseLats[c] + Math.cos(angle) * radius;
                double centerLng = baseLngs[c] + Math.sin(angle) * radius;
                String zone = zones[c][cl % zones[c].length] + " #C" + (cl + 1);

                int count = pointsPerCluster[c] + (cl % 6);
                for (int p = 0; p < count; p++) {
                    double pLat = centerLat + ((p % 5) - 2) * 0.0005;
                    double pLng = centerLng + ((p % 4) - 1.5) * 0.0005;

                    String severity = "Minor";
                    if (p % 6 == 0) {
                        severity = "Fatal";
                    } else if (p % 3 == 0) {
                        severity = "Serious";
                    }

                    records.add(new AccidentRecord(cities[c], zone, pLat, pLng, severity));
                }
            }
            // Add isolated noise points (> 2 km away from clusters)
            for (int noise = 0; noise < 15; noise++) {
                double nLat = baseLats[c] + 0.08 + (noise * 0.015);
                double nLng = baseLngs[c] + 0.08 + (noise * 0.015);
                records.add(new AccidentRecord(cities[c], "Isolated Highway Stretch", nLat, nLng, "Minor"));
            }
        }
        return records;
    }

    // 5. Compute Risk Scores & Export hotspots.js for the Leaflet Map
    public static void exportHotspotsToJS(List<AccidentRecord> records, int totalClusters) throws IOException {
        FileWriter writer = new FileWriter("hotspots.js");
        writer.write("const HOTSPOT_DATA = [\n");

        int highCount = 0, medCount = 0, lowCount = 0;

        for (int id = 1; id <= totalClusters; id++) {
            int minor = 0, serious = 0, fatal = 0;
            double sumLat = 0, sumLng = 0;
            String city = "", zoneName = "";

            for (int i = 0; i < records.size(); i++) {
                AccidentRecord r = records.get(i);
                if (r.clusterId == id) {
                    city = r.city;
                    zoneName = r.zoneName;
                    sumLat += r.lat;
                    sumLng += r.lng;

                    if (r.severity.equals("Minor")) minor++;
                    else if (r.severity.equals("Serious")) serious++;
                    else if (r.severity.equals("Fatal")) fatal++;
                }
            }

            int totalAccidents = minor + serious + fatal;
            if (totalAccidents == 0) continue;

            double avgLat = Math.round((sumLat / totalAccidents) * 100000.0) / 100000.0;
            double avgLng = Math.round((sumLng / totalAccidents) * 100000.0) / 100000.0;

            // Risk Score = (1 * N_minor) + (3 * N_serious) + (5 * N_fatal)
            int riskScore = (1 * minor) + (3 * serious) + (5 * fatal);
            String riskLevel = "Low";
            if (riskScore >= 60) {
                riskLevel = "High";
                highCount++;
            } else if (riskScore >= 25) {
                riskLevel = "Medium";
                medCount++;
            } else {
                lowCount++;
            }

            writer.write(String.format(
                "  { clusterId: %d, city: \"%s\", zoneName: \"%s\", lat: %.5f, lng: %.5f, totalAccidents: %d, minorCount: %d, seriousCount: %d, fatalCount: %d, riskScore: %d, riskLevel: \"%s\" },\n",
                id, city, zoneName, avgLat, avgLng, totalAccidents, minor, serious, fatal, riskScore, riskLevel
            ));
        }

        writer.write("];\n");
        writer.close();

        System.out.println("Risk Stratification -> High: " + highCount + " | Medium: " + medCount + " | Low: " + lowCount);
        System.out.println("Successfully exported hotspots.js for the map dashboard!");
    }

    public static void main(String[] args) {
        long startTime = System.currentTimeMillis();

        List<AccidentRecord> records = generateDataset();
        System.out.println("Loaded WGS84 Records: " + records.size());

        int totalClusters = runDBSCAN(records);

        int noiseCount = 0;
        for (int i = 0; i < records.size(); i++) {
            if (records.get(i).clusterId == -1) {
                noiseCount++;
            }
        }

        long elapsed = System.currentTimeMillis() - startTime;
        System.out.println("Haversine DBSCAN Complete in " + elapsed + " ms");
        System.out.println("Clusters Discovered: " + totalClusters + " | Noise Filtered (-1): " + noiseCount);

        try {
            exportHotspotsToJS(records, totalClusters);
        } catch (IOException e) {
            System.out.println("Error writing hotspots.js: " + e.getMessage());
        }
    }

}