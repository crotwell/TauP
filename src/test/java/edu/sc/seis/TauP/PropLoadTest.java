package edu.sc.seis.TauP;


import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.Properties;

public class PropLoadTest {

    @Test
    public void load() throws IOException {
        TauPConfiguration props = TauPConfiguration.loadDefaults();
        assertTrue(props.containsKey("taup.model.name"));
        assertEquals("iasp91", props.getProperty("taup.model.name"));
        assertTrue(props.containsKey("taup.maxKmpsLaps"));
    }
}
