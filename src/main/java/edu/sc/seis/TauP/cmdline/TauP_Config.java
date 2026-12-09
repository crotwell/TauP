package edu.sc.seis.TauP.cmdline;

import edu.sc.seis.TauP.*;
import edu.sc.seis.TauP.cmdline.args.*;
import io.github.wasabithumb.jtoml.JToml;
import io.github.wasabithumb.jtoml.key.TomlKey;
import io.github.wasabithumb.jtoml.option.JTomlOption;
import io.github.wasabithumb.jtoml.option.JTomlOptions;
import io.github.wasabithumb.jtoml.option.prop.IndentationPolicy;
import io.github.wasabithumb.jtoml.value.array.TomlArray;
import io.github.wasabithumb.jtoml.value.table.TomlTable;
import picocli.CommandLine;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import static edu.sc.seis.TauP.cmdline.TauP_Tool.OPTIONS_HEADING;
import static edu.sc.seis.TauP.cmdline.args.OutputTypes.TOML;


@CommandLine.Command(name = "config",
        description = "Show configuration values.",
        defaultValueProvider = TauPConfiguration.class,
        optionListHeading = OPTIONS_HEADING,
        usageHelpAutoWidth = true)
public class TauP_Config extends TauP_Tool {

    public TauP_Config() {
        super(new ConfigOutputTypeArgs(TOML, AbstractOutputTypeArgs.STDOUT_FILENAME));
        outputTypeArgs = (ConfigOutputTypeArgs)abstractOutputTypeArgs;
    }

    @Override
    public String getOutputFormat() {
        return outputTypeArgs.getOutputFormat();
    }

    @Override
    public void init() throws TauPException {

    }

    @Override
    public void start() throws IOException, TauPException {
        PrintWriter writer = outputTypeArgs.createWriter(spec.commandLine().getOut());
        if (show) {
            if (outputTypeArgs.isToml()) {
                TomlTable table = toolProps.getConfig();
                JToml toml = JToml.jToml(JTomlOptions.builder()
                        .set(JTomlOption.INDENTATION, IndentationPolicy.NONE)
                        .build()
                );
                toml.write(writer, table);
            } else {
                System.err.println("Unknown output type: " + getOutputFormat());
            }
        } else if (colors) {
            File tempFile = new File("taup-colors.html");
            PrintWriter htmlWriter = new PrintWriter(tempFile);
            colorReportHtml(htmlWriter);
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(tempFile.toURI());
            }
        } else {
            System.err.println("Unknown cmd args given?");
        }
        writer.flush();
        writer.close();
    }

    public void colorReportHtml(PrintWriter writer) throws TauPException {
        TomlTable table = toolProps.getConfig();
        ColoringArgs.configure(toolProps);
        ColoringArgs coloringArgs = new ColoringArgs();
        List<String> colorList = coloringArgs.getColorList();
        StringBuilder extraCSS = new StringBuilder();
        extraCSS.append("ul li span {");
        extraCSS.append("  width: 100px;");
        extraCSS.append("  height: 10px;");
        extraCSS.append("}");
        extraCSS.append(SvgUtil.createCSSColors( ".autocolor", List.of("stroke", "background-color"), colorList)+"\n");
        extraCSS.append(SvgUtil.createCSSColors(  ".autocolor.phaselabel", List.of("fill"), colorList)+"\n");
        extraCSS.append(SvgUtil.createCSSColors(  ".autocolor.legend", List.of("fill"), colorList)+"\n");
        extraCSS.append(HTMLUtil.createTableCSS());
        extraCSS.append(SvgUtil.loadStandardCSS());
        HTMLUtil.createHtmlStart(writer, "TauP Config Color Report", extraCSS, false);
        writer.println("<p>");
        writer.println("Choosing colors is hard. The choices in TauP are meant to not be a simple red, green, blue as");
        writer.println("that feel harsh to me, but to also have colors that are not too similar. Below are some");
        writer.println("references should you wish to pick your own color list.");
        writer.println("</p>");
        writer.println("<ul>");
        writer.println("<li><a href=\"https://developer.mozilla.org/en-US/docs/Web/CSS/Reference/Values/named-color\">Mozilla CSS named colors</li>");
        writer.println("<li><a href=\"https://projects.susielu.com/viz-palette\">Viz Pallette</li>");
        writer.println("<li><a href=\"https://projects.susielu.com/viz-palette?colors=%5B%22%2387ceeb%22%2C%22%236b8e23%22%2C%22%23daa520%22%2C%22%23b22222%22%2C%22%23663399%22%2C%22%23008b8b%22%2C%22%23d2691e%22%2C%22%23778899%22%2C%22%233cb371%22%2C%22%238b4513%22%5D&mode=%22none%22\">Viz Pallette for default colors</li>");
        writer.println("<li><a href=\"https://www.fabiocrameri.ch/colourmaps/\">Scientific colour maps</li>");
        writer.println("</ul>");

        String colorKey = "taup.color.list";
        TomlKey tkey = TomlKey.parse(colorKey);
        TomlArray colorToml = toolProps.getConfig().get(tkey).asArray();
        TomlTable tempTable = TomlTable.create();
        tempTable.put(tkey, colorToml);

        writer.println("<h5>TOML:</h5>");
        writer.println("<pre><code>");
        JToml toml = JToml.jToml(JTomlOptions.builder()
                .set(JTomlOption.INDENTATION, IndentationPolicy.NONE)
                .build()
        );
        toml.write(writer, tempTable);
        writer.println("</code></pre>");

        writer.println("<ul class=\"autocolor\">");
        for (String  color : colorList) {
                writer.println("<li>" + color +"</li>");
        }
        writer.println("</ul>");
        List<XYPlottingData> xy = new ArrayList<>(colorList.size());
        int idx = 0;
        double[] xData = new double[100];
        for (int i = 0; i < xData.length; i++) {
            xData[i] = i;
        }
        for (String color : colorList) {
            XYSegment seg = new XYSegment(xData, createRandomLine(idx));
            List<String> cssClassList = new ArrayList<>();
            cssClassList.add(color);
            XYPlottingData colorXY = new XYPlottingData(List.of(seg), "x", "y", color, cssClassList);
            xy.add(colorXY);
            idx++;
        }
        XYPlotOutput xyPlotOutput = new XYPlotOutput(xy);
        xyPlotOutput.setTitle("Line Colors");
        xyPlotOutput.setColoringArgs(coloringArgs);
        LegendArgs legendArgs = new LegendArgs();
        legendArgs.setLegend(true);
        GraphicOutputTypeArgs graphicOutputTypeArgs = new GraphicOutputTypeArgs(OutputTypes.SVG, "dummy");
        xyPlotOutput.printAsSvg(writer, toolNameFromClass(this.getClass()), getCmdLineArgs(),
                graphicOutputTypeArgs.getPixelWidth(),
                "", legendArgs);

        HTMLUtil.addSortTableJS(writer);
        writer.println(HTMLUtil.createHtmlEnding());
        writer.flush();
    }

    public double[] createRandomLine(int index) {
        double[] data = new double[100];
        for (int i = 0; i < data.length; i++) {
            data[i] = (i/40.0)*10*Math.sin( Math.sqrt(i)*(i-10*index)*Math.PI/(2*data.length) );
        }
        return data;
    }

    @Override
    public void destroy() throws TauPException {

    }

    @Override
    public void validateArguments() throws TauPException {
    }

    @CommandLine.Mixin
    ConfigOutputTypeArgs outputTypeArgs;


    @CommandLine.Option(names="--show",
            description="show current configuration")
    public boolean show = false;

    @CommandLine.Option(names="--colors",
            description="html output of current colors from configuration")
    public boolean colors = false;
}
