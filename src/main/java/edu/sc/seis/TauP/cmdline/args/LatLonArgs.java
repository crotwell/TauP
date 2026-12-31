package edu.sc.seis.TauP.cmdline.args;

import edu.sc.seis.seisFile.LatLonLocatable;
import edu.sc.seis.seisFile.LatLonSimple;
import edu.sc.seis.seisFile.Location;
import picocli.CommandLine;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static edu.sc.seis.TauP.DescribeLatLon.describeLatLon;

public class LatLonArgs {

    // Picocli initializes each explicit coordinate list on its first use.
    // Keep file inputs separate so option order cannot discard earlier rows.
    private final List<LatLonSimple> stationCsv = new ArrayList<>();
    private final List<LatLonSimple> eventCsv = new ArrayList<>();

    void clearLocations() {
        stationLatLonList.clear();
        eventLatLonList.clear();
        stationCsv.clear();
        eventCsv.clear();
    }

    @CommandLine.Option(names = {"--sta", "--station"},
            arity = "2",
            paramLabel = "lat lon",
            hideParamSyntax = true,
            description = "station latitude and longitude. Creates a distance if event is also given."
    )
    protected List<Double> stationLatLonList = new ArrayList<>();

    public void setStationLatLon(List<Double> stationLatLon) {
        stationLatLonList = stationLatLon;
    }

    public List<LatLonSimple> getStationLocations() {
        List<LatLonSimple> out = new ArrayList<>(stationCsv);
        for (int i = 0; i < stationLatLonList.size(); i += 2) {
            LatLonSimple loc = new LatLonSimple(stationLatLonList.get(i), stationLatLonList.get(i + 1));
            out.add(loc);
        }
        return out;
    }

    public boolean hasStationLatLon() {
        return !stationLatLonList.isEmpty() || !stationCsv.isEmpty();
    }

    @CommandLine.Option(names = {"--evt", "--event"},
            arity = "2",
            paramLabel = "lat lon",
            hideParamSyntax = true,
            description = "event latitude and longitude.  Creates a distance if station is also given.")
    protected List<Double> eventLatLonList = new ArrayList<>();

    public void setEventLatLon(List<Double> eventLatLon) {
        eventLatLonList = eventLatLon;
    }

    public List<LatLonSimple> getEventLocations() {
        List<LatLonSimple> out = new ArrayList<>(eventCsv);
        for (int i = 0; i < eventLatLonList.size(); i += 2) {
            LatLonSimple loc = new LatLonSimple(eventLatLonList.get(i), eventLatLonList.get(i + 1));
            out.add(loc);
        }
        return out;
    }

    public boolean hasEventLatLon() {
        return !eventLatLonList.isEmpty() || !eventCsv.isEmpty();
    }

    @CommandLine.Option(names = "--stacsv", paramLabel = "file",
            description = "Read station latitude,longitude pairs in degrees from a CSV file.")
    public void addStationCsv(Path file) throws IOException {
        stationCsv.addAll(readCoordinates(file));
    }

    @CommandLine.Option(names = "--evtcsv", paramLabel = "file",
            description = "Read event latitude,longitude pairs in degrees from a CSV file.")
    public void addEventCsv(Path file) throws IOException {
        eventCsv.addAll(readCoordinates(file));
    }

    private static List<LatLonSimple> readCoordinates(Path file) throws IOException {
        List<LatLonSimple> coordinates = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file)) {
            int lineNumber = 0;
            boolean first = true;
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (lineNumber == 1 && line.startsWith("\uFEFF")) {
                    line = line.substring(1);
                }
                if (line.isBlank()) {
                    continue;
                }
                String[] fields = line.split(",", -1);
                if (first) {
                    first = false;
                    String header = line.replace(" ", "");
                    if (header.equalsIgnoreCase("lat,lon") || header.equalsIgnoreCase("latitude,longitude")) {
                        continue;
                    }
                }
                String where = file + ":" + lineNumber + ": ";
                if (fields.length != 2) {
                    throw new ArgumentValidationException(where + "expected latitude,longitude");
                }
                try {
                    double lat = Double.parseDouble(fields[0]);
                    double lon = Double.parseDouble(fields[1]);
                    if (!Double.isFinite(lat) || Math.abs(lat) > 90 || !Double.isFinite(lon)) {
                        throw new ArgumentValidationException(where
                                + "expected latitude in [-90,90] and finite longitude");
                    }
                    coordinates.add(new LatLonSimple(lat, lon));
                } catch (NumberFormatException e) {
                    throw new ArgumentValidationException(where + "expected numeric latitude,longitude", e);
                }
            }
        }
        if (coordinates.isEmpty()) {
            throw new ArgumentValidationException(file + ": no coordinates found");
        }
        return coordinates;
    }

    public void validateArguments() {
        for (LatLonLocatable loc : getEventLocations()) {
            if (loc.asLocation().getLatitude() < -90 || loc.asLocation().getLatitude() > 90) {
                String desc = describeLatLon(loc);
                throw new ArgumentValidationException("Latitude must be -90 <= lat <= 90, but was "
                        +loc.asLocation().getLatitude()+" for "+desc);
            }
        }
        for (LatLonLocatable staLoc : getStationLocations()) {
            Location loc = staLoc.asLocation();
            if (loc.getLatitude() < -90 || loc.getLatitude() > 90) {
                String desc = loc.getDescription();
                desc = (desc != null) ? desc : loc.getLatitude()+"/"+loc.getLongitude();
                throw new ArgumentValidationException("Latitude must be -90 <= lat <= 90, but was "
                        +loc.getLatitude()+" for "+desc);            }
        }
    }
}
