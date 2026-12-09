package edu.sc.seis.TauP.cmdline.args;

import edu.sc.seis.TauP.TauPConfiguration;
import io.github.wasabithumb.jtoml.key.TomlKey;
import io.github.wasabithumb.jtoml.value.TomlValue;
import picocli.CommandLine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class ColoringArgs {

    public static void configure(TauPConfiguration toolProps) {
        if (toolProps.containsKey("taup.color.list")) {
            DEFAULT_COLORS = new ArrayList<>();
            for (TomlValue tval : toolProps.getConfig().get(TomlKey.parse("taup.color.list")).asArray()) {
                DEFAULT_COLORS.add(tval.asPrimitive().asString());
            }
        } else {
            System.err.println("Toolporps does have taup.color.list");
        }
    }

    public ColorType getColoring() {
        return color;
    }

    @CommandLine.Option(names = "--color",
            defaultValue = "auto",
            description = "style of coloring for paths and wavefronts, one of: ${COMPLETION-CANDIDATES}")
    public void setColoring(ColorType color) {
        this.color = color;
    }

    public HashMap<String, String> getWavetypeColors() {
        HashMap<String, String> colors = new HashMap<>();
        colors.put(PWAVE, PWAVE_COLOR);
        colors.put(SWAVE, SWAVE_COLOR);
        colors.put(BOTH_PSWAVE, BOTH_PSWAVE_COLOR);
        return colors;
    }

    ColorType color = ColorType.auto;

    public static final String PWAVE = "pwave";
    public static final String PWAVE_COLOR = "blue";
    public static final String SWAVE = "swave";
    public static final String SWAVE_COLOR = "red";
    public static final String BOTH_PSWAVE = "both_p_swave";
    public static final String BOTH_PSWAVE_COLOR = "green";


    public void setColorList(List<String> cList) {
        colorList =  cList;
    }

    public List<String> getColorList() {
        if (colorList == null || colorList.isEmpty()) {
            colorList = DEFAULT_COLORS;
        }
        return colorList;
    }

    public String colorForIndex(int idx) {
        List<String> cl = getColorList();
        return cl.get(idx % cl.size());
    }

    public static String gmtColor(String cssColor) {
        if (cssColor.equals("rebeccapurple")) {
            cssColor = "purple";
        }
        return cssColor;
    }

    public static List<String> DEFAULT_COLORS = List.of(
            "skyblue",
            "olivedrab",
            "goldenrod",
            "firebrick",
            "darkcyan",
            "chocolate",
            "darkmagenta",
            "mediumvioletred",
            "sienna",
            "rebeccapurple");

    public List<String> colorList = null;

}