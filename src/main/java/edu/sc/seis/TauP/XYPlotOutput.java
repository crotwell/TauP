package edu.sc.seis.TauP;

import edu.sc.seis.TauP.cmdline.args.*;
import edu.sc.seis.TauP.gson.GsonUtil;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * Represents an XY plot, with data and axis.
 */
public class XYPlotOutput {

    public XYPlotOutput(List<XYPlottingData> xyPlots) {
        this.xyPlots = xyPlots;
    }

    public static void checkEqualMinMax(double[] minmax, double xpercent, double ypercent) {
        if (minmax[0] == minmax[1]) {
            // x axis min=max
            if (minmax[0] == 0.0) {
                // min = max = zero, so go +-1
                minmax[0] = -1;
                minmax[1] = 1;
            } else {
                // 10%
                double shift = Math.abs(minmax[0]) * xpercent;
                minmax[0] = minmax[0] - shift;
                minmax[1] = minmax[1] + shift;
            }
        }
        if (minmax[2] == minmax[3]) {
            // y axis min=max
            if (minmax[2] == 0.0) {
                // min = max = zero, so go +-1
                minmax[2] = -1;
                minmax[3] = 1;
            } else {
                // 10%
                double shift = Math.abs(minmax[2]) * ypercent;
                minmax[2] = minmax[2] - shift;
                minmax[3] = minmax[3] + shift;
            }
        }
    }

    public static List<XYPlottingData> recalcForAbs(List<XYPlottingData> xy, boolean xAxisAbs, boolean yAxisAbs) {
        List<XYPlottingData> out = new ArrayList<>();
        for(XYPlottingData xyp : xy) {
            out.add( xyp.recalcForAbs(xAxisAbs, yAxisAbs));
        }
        return out;
    }


    public static List<XYPlottingData> recalcForLog(List<XYPlottingData> xy, boolean xAxisLog, boolean yAxisLog) {
        List<XYPlottingData> out = new ArrayList<>();
        for(XYPlottingData xyp : xy) {
            out.add( xyp.recalcForLog(xAxisLog, yAxisLog));
        }
        return out;
    }

    public void setPhaseNames(List<PhaseName> phaseNames) {
        this.phaseNames = phaseNames;
    }

    public void setxAxisMinMax(double[] minMax) {
        this.xAxisMinMax = minMax;
    }
    public void setyAxisMinMax(double[] minMax) {
        this.yAxisMinMax = minMax;
    }

    public void printAsJSON(PrintWriter writer, int indentFactor) {
        writer.println(GsonUtil.toJson(this));
    }

    public void printAsGmtScript(PrintWriter writer,
                                 String toolname, List<String> cmdLineArgs,
                                 GraphicOutputTypeArgs outputTypeArgs,
                                 LegendArgs legendArgs) {
        printGmtScriptBeginning(writer, toolname, cmdLineArgs, outputTypeArgs);
        int idx = 0;
        for (XYPlottingData xyplotItem : xyPlots) {
            String lineColor = "";
            if (coloringArgs.getColoring() == ColorType.auto || coloringArgs.getColoring() == ColorType.phase) {
                lineColor = "-W,"+ColoringArgs.gmtColor(coloringArgs.colorForIndex(idx));
            } else if (coloringArgs.getColoring() == ColorType.wavetype) {
                HashMap<String, String> colorMap = coloringArgs.getWavetypeColors();
                for (String colorval : colorMap.keySet()) {
                    if (xyplotItem.cssClasses.contains(colorval)) {
                        lineColor= "-W,"+ColoringArgs.gmtColor(colorMap.get(colorval));
                        break;
                    }
                }
            } else if (coloringArgs.getColoring() == ColorType.none) {
                lineColor= "-W,black";
            }

            writer.println("# "+xyplotItem.label);
            // +" -lxxx"+xyplotItem.label
            String legendEntry = "";
            if (legendArgs.isLegend()) {
                legendEntry = " -l'"+xyplotItem.label+"' ";
            }
            writer.println("gmt plot "+legendEntry+lineColor+" <<END");
            xyplotItem.asGMT(writer);
            writer.println("END");
            writer.println("# end of "+xyplotItem.label);
            idx++;
        }
        if (legendArgs.isLegend()) {
            printGmtScriptLegend(writer, legendArgs);
        }
        writer.println("gmt end ");
    }

    public void printGmtScriptBeginning(PrintWriter writer,
                                        String toolname, List<String> cmdLineArgs,
                                        GraphicOutputTypeArgs outputTypeArgs) {
        String psFile = outputTypeArgs.getGmtOutFileBase(toolname);
        psFile = psFile.replaceAll(" ", "_");
        writer.println("#!/usr/bin/env bash");
        SvgUtil.taupMetadataGMT(writer, toolname, cmdLineArgs, null);
        writer.println("gmt begin " + psFile + "\n");
        double[] minmax = calcMinMax();
        ArrayList<Double> xTicks = PlotTicks.getTicks(minmax[0], minmax[1], numXTicks, false);
        double xTickStep = xTicks.size()>1 ? xTicks.get(1) - xTicks.get(0) : 1;
        ArrayList<Double> yTicks = PlotTicks.getTicks(minmax[2], minmax[3], numYTicks, false);
        double yTickStep = yTicks.size()>1 ? yTicks.get(1) - yTicks.get(0) : 1;
        String xLabelParam = " -Bxa"+xTickStep;
        if (!getXLabel().isEmpty()) {
            xLabelParam+="+l'"+getXLabel()+"'";
        }
        String yLabelParam = " -Bya"+yTickStep;
        if (!getYLabel().isEmpty()) {
            yLabelParam += "+l'"+getYLabel()+"'";
        }
        String xScale = outputTypeArgs.mapWidthGMT();
        if (isxAxisInvert()) {
            xScale = "-"+xScale;
        }
        String yScale = outputTypeArgs.mapWidthGMT();
        if (isyAxisInvert()) {
            yScale = "-"+yScale;
        }
        String dataRange = " -R"+minmax[0]+"/"+minmax[1]+"/" + minmax[2] + "/" + minmax[3];
        writer.println("gmt basemap -JX" + xScale+"/"+yScale + dataRange
                + xLabelParam+yLabelParam+" -BWSne+t'" + getTitle() + "' " );

    }

    public void printGmtScriptLegend(PrintWriter writer, LegendArgs legendArgs) {
        String legendLocCode = switch (legendArgs.getLegendLocation()) {
            case TOP_LEFT -> "TL";
            case TOP_RIGHT -> "TR";
            case BOT_LEFT -> "BL";
            case BOT_RIGHT -> "BR";
        };
        writer.println("gmt legend -Dj"+legendLocCode+"+o0.25i -Mh -F ");
    }

    public void printAsGmtText(PrintWriter writer) {
        for (XYPlottingData xyplotItem : xyPlots) {
            xyplotItem.asGMT(writer);
        }
    }

    /**
     * Calculates min and max for x and y.
     *
     * @return [xmin, xmax, ymin, ymax]
     */
    public double[] calcMinMax() {
        double[] minmax = XYPlottingData.initMinMax();
        for (XYPlottingData xyplot : xyPlots) {
            if (xAxisMinMax.length == 2 && yAxisMinMax.length == 0) {
                // given x range, find y range
                minmax = xyplot.minMaxInXRange(minmax, xAxisMinMax);
            } else if (xAxisMinMax.length == 0 && yAxisMinMax.length == 2) {
                // given x range, find y range
                minmax = xyplot.minMaxInYRange(minmax, yAxisMinMax);
            } else {
                minmax = xyplot.minMax(minmax);
            }
        }
        // override minmax with user supplied if
        if (xAxisMinMax.length == 2) {
            minmax[0] = xAxisMinMax[0];
            minmax[1] = xAxisMinMax[1];
        }
        if (yAxisMinMax.length == 2) {
            minmax[2] = yAxisMinMax[0];
            minmax[3] = yAxisMinMax[1];
        }
        // but make sure not equal, widen by 10% if values are same?
        checkEqualMinMax(minmax, 0.05, 0.05);
        return minmax;
    }


    public void printAsHtml(PrintWriter writer, String toolname, List<String> cmdLineArgs,
                            CharSequence extraCSS, LegendArgs legendArgs) throws TauPException {
        printAsHtml(writer, toolname, cmdLineArgs, 1000, extraCSS, legendArgs);
    }
    public void printAsHtml(PrintWriter writer, String toolname, List<String> cmdLineArgs,
                            float pixelWidth, CharSequence extraCSS, LegendArgs legendArgs) throws TauPException {
        HTMLUtil.createHtmlStart(writer, "TauP "+toolname, "", false);
        printAsSvg(writer, toolname, cmdLineArgs, pixelWidth, extraCSS, legendArgs);
        writer.println(HTMLUtil.createHtmlEnding());
    }

    public void printAsSvg(PrintWriter writer, String toolname, List<String> cmdLineArgs,
                           float pixelWidth,
                           CharSequence extraCSS, LegendArgs legendArgs) {

        int margin = 80;
        double[] minmax = calcMinMax();
        SvgUtil.xyplotScriptBeginning(writer, toolname,
            cmdLineArgs,  pixelWidth, margin, coloringArgs.getColorList(), extraCSS, minmax);

        float plotWidth = pixelWidth - 2*margin;
        double[] axisMinMax = new double[4];
        System.arraycopy(minmax, 0, axisMinMax, 0, minmax.length);
        // flipping minmax will invert axis as drawn
        if (xAxisInvert) {
            double tmp = axisMinMax[1];
            axisMinMax[1] = axisMinMax[0];
            axisMinMax[0] = tmp;
        }
        if (yAxisInvert) {
            double tmp = axisMinMax[3];
            axisMinMax[3] = axisMinMax[2];
            axisMinMax[2] = tmp;
        }

        int xflip = xAxisInvert ? -1 : 1;
        int yflip = yAxisInvert ? -1 : 1;
        float xfliptrans = xAxisInvert ? -1*(float)(minmax[1]+minmax[0]) : 0;
        float yfliptrans = yAxisInvert ? -1*(float)(minmax[3]+minmax[2]) : 0;
        float xtrans = (float)  minmax[0];
        float ytrans = (float)  minmax[2];
        float minMaxScaleX = (float)(plotWidth / (minmax[1]-minmax[0]));
        float xScaleFactor = 1;
        float MAX_NO_SCALE = 10000;
        float MIN_NO_SCALE = 0.0001f;
        if (Math.abs(minMaxScaleX) > MAX_NO_SCALE || Math.abs(minMaxScaleX) < MIN_NO_SCALE) {
            xScaleFactor = (float) Math.pow(10, Math.floor(Math.log10(minMaxScaleX)));
            minMaxScaleX = minMaxScaleX/xScaleFactor;
        }
        float minMaxScaleY = (float)( plotWidth / (minmax[3]-minmax[2]));
        float yScaleFactor = 1;
        if (Math.abs(minMaxScaleY) > MAX_NO_SCALE || Math.abs(minMaxScaleY) < MIN_NO_SCALE) {
            yScaleFactor = (float) Math.pow(10, Math.floor(Math.log10(minMaxScaleY)));
            minMaxScaleY = minMaxScaleY/yScaleFactor;
        }

        SvgUtil.createXYAxes(writer, axisMinMax[0], axisMinMax[1], numXTicks, false,
                axisMinMax[2], axisMinMax[3], numYTicks, false,
                pixelWidth, margin,
                getTitle(),
                getXLabel(), getYLabel());

        writer.println("<g clip-path=\"url(#curve_clip)\">");

        writer.println("<g transform=\"scale(1,-1) translate(0, -"+plotWidth+")\">");

        writer.println("<g transform=\"scale(" + minMaxScaleX + "," + minMaxScaleY + ")\" >");
        writer.println("<g transform=\"translate("+(-1*xtrans)+", "+(-1*ytrans)+")\">");
        if (coloringArgs.getColoring() == ColorType.auto) {
            writer.println("    <g class=\"autocolor\">");
        }
        for (XYPlottingData xyplotItem : xyPlots) {
            // need repeat flip g so autocolor works
            if (xAxisInvert || yAxisInvert) {
                writer.println("<g transform=\"scale(" + xflip + "," + yflip + ") translate("+xfliptrans+", "+yfliptrans+")\" > <!-- invert axis -->");
            }
            xyplotItem.asSVG(writer, xScaleFactor, yScaleFactor);
            if (xAxisInvert || yAxisInvert) {
                writer.println("    </g> <!-- end invert axis -->");
            }
        }

        if (coloringArgs.getColoring() == ColorType.auto) {
            writer.println("    </g> <!-- end autocolor g -->");
        }

        writer.println("    <g class=\"phasename\">  <!-- begin labels -->");

        writer.println("    </g> <!-- end labels -->");


        writer.println("  </g> <!-- end translate -->");


        writer.println("  </g> <!-- end scale -->");
        writer.println("  </g> <!-- end scaletranslate -->");
        writer.println("  </g> <!-- end clip-path -->");

        if (legendArgs.isLegend()) {
            LegendLocation legendLocation = legendArgs.getLegendLocation();
            float xtransLegend = LegendLocation.xTranslatePercent(legendLocation, pixelWidth, 100);
            float ytransLegend = LegendLocation.yTranslatePercent(legendLocation, pixelWidth, 100);
            List<String> textLines = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            List<String> labelClasses = new ArrayList<>();
            for (XYPlottingData xyp : xyPlots) {
                labels.add(xyp.label);
                labelClasses.add(xyp.cssClassesAsString());
            }

            String autocolorStr = coloringArgs.getColoring() == ColorType.auto ? "autocolor" : "";
            SvgUtil.createLegend(writer, textLines, labels, labelClasses, autocolorStr , xtransLegend, ytransLegend);
        }
        writer.println("</svg>");
    }

    public String getTitle() {
        if (title == null) {
            return "";
        } else {
            return title;
        }
    }
    public void setTitle(String title) {
        this.title = title;
    }

    public String getXLabel() {
        return xLabel;
    }
    public void setXLabel(String x) {
        this.xLabel = x;
    }

    String xLabel = "";

    public String getYLabel() {
        return yLabel;
    }
    public void setYLabel(String y) {
        this.yLabel = y;
    }
    String yLabel = "";

    public boolean isAutoColor() {
        return coloringArgs.getColoring() == ColorType.auto;
    }

    public void setAutoColor(boolean autoColor) {
        coloringArgs.setColoring(ColorType.auto);
    }

    public ColoringArgs getColoringArgs() {
        return coloringArgs;
    }

    public void setColoringArgs(ColoringArgs ca) {
        coloringArgs = ca;
    }

    public int getNumXTicks() {
        return numXTicks;
    }

    public void setNumXTicks(int numXTicks) {
        this.numXTicks = numXTicks;
    }

    public int getNumYTicks() {
        return numYTicks;
    }

    public void setNumYTicks(int numYTicks) {
        this.numYTicks = numYTicks;
    }

    public boolean isxAxisInvert() {
        return xAxisInvert;
    }

    public void setxAxisInvert(boolean xAxisInvert) {
        this.xAxisInvert = xAxisInvert;
    }

    public boolean isyAxisInvert() {
        return yAxisInvert;
    }

    public void setyAxisInvert(boolean yAxisInvert) {
        this.yAxisInvert = yAxisInvert;
    }

    List<XYPlottingData> xyPlots;
    List<PhaseName> phaseNames = new ArrayList<>();

    String title = null;

    ColoringArgs coloringArgs = new ColoringArgs();

    int numXTicks = 8;
    int numYTicks = 8;

    double[] xAxisMinMax = new double[0];
    double[] yAxisMinMax = new double[0];

    boolean xAxisInvert = false;
    boolean yAxisInvert = false;

    public List<PhaseName> getPhaseNames() {
        return phaseNames;
    }

    public List<XYPlottingData> getXYPlots() {
        return xyPlots;
    }
}
