package edu.sc.seis.TauP.cmdline;

import edu.sc.seis.TauP.TauPException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import picocli.CommandLine;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LatLonCsvTest {

    @TempDir
    Path directory;

    private String run(String... args) {
        StringWriter output = new StringWriter();
        StringWriter errors = new StringWriter();
        CommandLine command = new CommandLine(new ToolRun());
        command.setOut(new PrintWriter(output));
        command.setErr(new PrintWriter(errors));
        assertEquals(0, command.execute(args), errors::toString);
        return output.toString();
    }

    @Test
    void csvMatchesAllExplicitPairs() throws Exception {
        Path events = Files.writeString(directory.resolve("events.csv"), "lat,lon\n0,0\n-10, 25\n");
        Path stations = Files.writeString(directory.resolve("my stations.csv"), "20,30\n\n15,-45\n");
        String explicit = run("distaz", "--evt", "0", "0", "--evt", "-10", "25",
                "--sta", "20", "30", "--sta", "15", "-45");
        assertTrue(explicit.contains("BackAz"));
        assertEquals(explicit, run("distaz", "--evtcsv", events.toString(), "--stacsv", stations.toString()));
    }

    @Test
    void mixWithExplicitLocationsAndSourceDepth() throws Exception {
        Path stations = Files.writeString(directory.resolve("sta.csv"), "\uFEFFlatitude,longitude\n0,30\n");
        String expected = run("time", "-h", "25", "-p", "P", "--evt", "0", "0",
                "--sta", "0", "30", "--sta", "0", "40", "--time");
        assertEquals(2, expected.trim().split("\\s+").length);
        assertEquals(expected, run("time", "-h", "25", "-p", "P", "--evt", "0", "0",
                "--stacsv", stations.toString(), "--sta", "0", "40", "--time"));
        assertEquals(expected, run("time", "-h", "25", "-p", "P", "--evt", "0", "0",
                "--sta", "0", "40", "--stacsv", stations.toString(), "--time"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"91,0", "0,NaN", "bad,2", "0,", "0,1,2"})
    void badRowReportsFileAndLine(String row) throws Exception {
        Path path = Files.writeString(directory.resolve("bad.csv"), "0,1\n" + row);
        CommandLine cli = new CommandLine(new ToolRun());
        CommandLine.ParameterException error = assertThrows(CommandLine.ParameterException.class,
                () -> cli.parseArgs("distaz", "--evtcsv", path.toString()));
        assertTrue(error.getMessage().contains("bad.csv:2"), error::getMessage);
    }

    @Test
    void rejectEmptyFile() throws Exception {
        Path path = Files.writeString(directory.resolve("empty.csv"), "lat,lon\n\n");
        CommandLine cli = new CommandLine(new ToolRun());
        CommandLine.ParameterException error = assertThrows(CommandLine.ParameterException.class,
                () -> cli.parseArgs("distaz", "--stacsv", path.toString()));
        assertTrue(error.getMessage().contains("no coordinates"), error::getMessage);
    }

    @ParameterizedTest
    @ValueSource(strings = {"evtcsv", "stacsv"})
    void fileOptionsAreLocalOnly(String option) {
        CommandLine cli = new CommandLine(new TauP_DistAz());
        assertThrows(TauPException.class, () -> TauP_WebServe.queryParamsToCmdLineArgs(
                cli.getCommandSpec(), Map.of(option, new ArrayDeque<>(List.of("events.csv")))));
    }
}
